package com.dz.market.feature.sourcemonitor.domain

import java.net.URI

object ChangeDetector {

    fun jaccard(a: Set<String>, b: Set<String>): Double {
        if (a.isEmpty() && b.isEmpty()) return 1.0
        return a.intersect(b).size.toDouble() / a.union(b).size
    }

    private fun host(u: String) = runCatching { URI(u).host }.getOrNull()

    fun compare(old: PageSnapshot?, new: PageSnapshot): List<ChangeFinding> {
        val out = mutableListOf<ChangeFinding>()

        // 1) الحظر: نُبلّغ فقط ولا نحاول التحايل.
        new.blockSignal?.let {
            out += ChangeFinding(ChangeType.BLOCKED, Severity.CRITICAL,
                "الموقع يمنع الطلبات الآلية ($it). لا نتجاوز الحماية — استخدم API رسمي أو إدخال URL يدوي أو استيراد CSV.")
        }
        if (new.httpStatus >= 400 && new.blockSignal == null)
            out += ChangeFinding(ChangeType.HTTP_ERROR, Severity.MAJOR, "رمز الاستجابة ${new.httpStatus}: الصفحة أو المسار قد يكون تغيّر.")
        if (old == null) return out

        if (host(old.finalUrl) != host(new.finalUrl))
            out += ChangeFinding(ChangeType.REDIRECTED, Severity.MAJOR, "تم تحويل الموقع إلى نطاق آخر: ${host(new.finalUrl)}")

        if (old.robotsHash != null && new.robotsHash != null && old.robotsHash != new.robotsHash)
            out += ChangeFinding(ChangeType.ROBOTS_CHANGED, Severity.MINOR, "تغيّر ملف robots.txt — راجع قواعد الاستخدام والمسارات المسموحة.")

        if (new.httpStatus >= 400 || new.blockSignal != null) return out // لا معنى لمقارنة بنية صفحة خطأ

        // 2) صحة الـ selectors (أهم مؤشر على كسر الاستخراج)
        for ((name, o) in old.selectorResults) {
            val n = new.selectorResults[name] ?: continue
            when {
                o.validCount > 0 && n.validCount == 0 -> out += ChangeFinding(ChangeType.SELECTOR_BROKEN, Severity.CRITICAL,
                    "الـ selector «$name» توقف عن العمل (كان ${o.validCount} نتيجة صالحة، الآن 0). تحتاج تحديث القاعدة.")
                o.validCount >= 4 && n.validCount < o.validCount * 0.5 -> out += ChangeFinding(ChangeType.SELECTOR_DEGRADED, Severity.MAJOR,
                    "الـ selector «$name» تراجع من ${o.validCount} إلى ${n.validCount} نتيجة صالحة.")
                o.matchCount > 0 && n.matchCount > 0 && n.validCount < n.matchCount * 0.5 && o.validCount >= o.matchCount * 0.8 ->
                    out += ChangeFinding(ChangeType.SELECTOR_DEGRADED, Severity.MAJOR, "قيم «$name» لم تعد بالشكل المتوقع (تغيّر تنسيق المحتوى).")
            }
        }

        // 2.5) طريقة استخراج المنتجات نفسها (هذا ما يكشف أن الموقع غيّر طريقة عرض/سحب البيانات)
        if (old.extractedCount > 0 && new.extractedCount == 0)
            out += ChangeFinding(ChangeType.EXTRACTION_BROKEN, Severity.CRITICAL,
                "لم يعد التطبيق يستخرج أي منتج من الصفحة (كان ${old.extractedCount}). غالباً تغيّرت طريقة عرض البيانات.")
        else if (old.extractedCount >= 5 && new.extractedCount < old.extractedCount * 0.5)
            out += ChangeFinding(ChangeType.EXTRACTION_BROKEN, Severity.MAJOR,
                "تراجع عدد المنتجات المستخرجة من ${old.extractedCount} إلى ${new.extractedCount}.")
        val om = old.extractionMethod; val nm = new.extractionMethod
        if (om != null && nm != null && om != "NONE" && nm != "NONE" && om != nm)
            out += ChangeFinding(ChangeType.EXTRACTION_METHOD_CHANGED, Severity.MINOR, "تغيّرت طريقة الاستخراج من $om إلى $nm.")

        // 3) بنية الصفحة
        val pathSim = jaccard(old.pathSet, new.pathSet)
        if (pathSim < 0.7) out += ChangeFinding(ChangeType.LAYOUT_CHANGED, Severity.MAJOR, "تغيّر كبير في هيكل الصفحة (تشابه ${(pathSim * 100).toInt()}%).")
        else if (pathSim < 0.92) out += ChangeFinding(ChangeType.LAYOUT_CHANGED, Severity.MINOR, "تغيّر طفيف في هيكل الصفحة (تشابه ${(pathSim * 100).toInt()}%).")

        val clsSim = jaccard(old.classSet, new.classSet)
        if (clsSim < 0.6) out += ChangeFinding(ChangeType.CLASSES_CHANGED, Severity.MAJOR, "أسماء CSS classes تغيّرت بشكل واسع (${(clsSim * 100).toInt()}% متطابق) — غالباً إعادة تصميم.")

        // 4) تقنيات الموقع
        if (old.generator != new.generator)
            out += ChangeFinding(ChangeType.GENERATOR_CHANGED, Severity.MINOR, "تغيّر المنصة: ${old.generator} ← ${new.generator}")
        val hostsDiff = old.scriptHosts.symmetricDifference(new.scriptHosts)
        if (hostsDiff.size >= 3) out += ChangeFinding(ChangeType.SCRIPTS_CHANGED, Severity.MINOR, "تغيّرت مصادر السكربتات (${hostsDiff.size} فرق) — قد يكون تحديث إطار العمل.")

        // 5) مخطط البيانات المضمّنة (JSON-LD / __NEXT_DATA__ / API)
        for ((label, o, n) in listOf(
            Triple("JSON-LD", old.jsonLdKeys, new.jsonLdKeys),
            Triple("البيانات المضمّنة/API", old.embeddedJsonKeys, new.embeddedJsonKeys)
        )) {
            val removed = o - n
            if (removed.isNotEmpty()) out += ChangeFinding(ChangeType.DATA_SCHEMA_CHANGED, Severity.MAJOR,
                "$label: اختفت ${removed.size} حقول (مثل ${removed.take(3).joinToString()}).")
        }

        if (old.bodyLength > 5000 && new.bodyLength < old.bodyLength * 0.4)
            out += ChangeFinding(ChangeType.CONTENT_SHRUNK, Severity.MAJOR, "حجم الصفحة انخفض بأكثر من 60% — قد يكون المحتوى يُحمَّل الآن بـ JavaScript.")

        return out
    }

    private fun <T> Set<T>.symmetricDifference(o: Set<T>) = (this - o) + (o - this)
}
