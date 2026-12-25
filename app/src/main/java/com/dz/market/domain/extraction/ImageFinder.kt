package com.dz.market.domain.extraction

import org.jsoup.nodes.Element

/** صورة المنتج داخل بطاقته. المتاجر تؤجل التحميل فتضع في src صورة فارغة والرابط الحقيقي في data-src أو srcset. */
object ImageFinder {
    private val lazyAttrs = listOf("data-src", "data-lazy-src", "data-lazy_src", "data-original", "data-lazy", "data-image", "data-large_image")
    private val setAttrs = listOf("data-srcset", "data-lazy-srcset", "srcset")
    // كلمات كاملة فقط: "silicone" ليست icon و"google-pixel" ليست صورة تتبّع
    private val junk = Regex("(?<![a-z])(placeholder|spinner|loader|loading|lazy|blank|spacer|logo|sprite|badge|icons?|flags?|1x1)(?![a-z])", RegexOption.IGNORE_CASE)
    private val imageUrl = Regex("^\\S+\\.(jpe?g|png|webp|avif)(\\?\\S*)?$", RegexOption.IGNORE_CASE)
    private val background = Regex("background(?:-image)?\\s*:[^;]*url\\(\\s*['\"]?([^'\")]+)", RegexOption.IGNORE_CASE)

    fun of(card: Element): String? =
        card.select("img").firstNotNullOfOrNull(::fromImg)
            ?: card.select("picture source").firstNotNullOfOrNull { s -> setAttrs.firstNotNullOfOrNull { fromSet(s, it) } }
            ?: (listOf(card) + card.select("[style*=background]")).firstNotNullOfOrNull { e -> background.find(e.attr("style"))?.let { usable(e, it.groupValues[1]) } }

    /** عنصر اختاره المستخدم بنفسه: لا نستبعد شيئاً بالاسم. */
    fun ofElement(e: Element): String? = if (e.tagName() == "img" || e.tagName() == "source") fromImg(e, strict = false) else of(e)

    fun ofAttr(e: Element, attr: String): String? = if (attr.endsWith("srcset")) fromSet(e, attr) else usable(e, e.attr(attr), strict = false)

    private fun fromImg(e: Element, strict: Boolean = true): String? =
        // نسخة متوسطة إن وُجدت: src في متاجر Shopify قد يكون بعرض 3840
        setAttrs.firstNotNullOfOrNull { fromSet(e, it, onlySized = true) }
            ?: lazyAttrs.firstNotNullOfOrNull { usable(e, e.attr(it), strict) } ?: usable(e, e.attr("src"), strict) ?: setAttrs.firstNotNullOfOrNull { fromSet(e, it) }
            // اسم صفة خاص بالموقع يحمل رابط صورة
            ?: e.attributes().firstOrNull { it.key.startsWith("data-") && imageUrl.containsMatchIn(it.value) }?.let { usable(e, it.value, strict) }

    /** أصغر نسخة عرضها 300 على الأقل: تكفي البطاقة ولا تستهلك البيانات. */
    private fun fromSet(e: Element, attr: String, onlySized: Boolean = false): String? {
        val all = e.attr(attr).split(Regex(",\\s+")).mapNotNull { p ->
            val x = p.trim().split(Regex("\\s+")); usable(e, x[0])?.let { it to (x.getOrNull(1)?.takeIf { w -> w.endsWith("w") }?.dropLast(1)?.toIntOrNull() ?: 0) }
        }
        return (all.filter { it.second >= 300 }.minByOrNull { it.second } ?: all.maxByOrNull { it.second }.takeIf { !onlySized })?.first
    }

    private fun usable(e: Element, raw: String, strict: Boolean = true): String? {
        val u = raw.trim().replace("{width}", "400")
        if (u.isEmpty() || u.startsWith("data:") || u.startsWith("blob:") || (strict && junk.containsMatchIn(u.substringBefore('?').substringAfter("://").substringAfter('/')))) return null
        val abs = org.jsoup.internal.StringUtil.resolve(e.baseUri(), u)
        // أندرويد يمنع http العادي؛ صفحة https تعرض صورها عبر https
        return (if (abs.startsWith("http://") && e.baseUri().startsWith("https://")) "https" + abs.substring(4) else abs)
            .takeIf { it.startsWith("https://") || it.startsWith("http://") }
    }
}
