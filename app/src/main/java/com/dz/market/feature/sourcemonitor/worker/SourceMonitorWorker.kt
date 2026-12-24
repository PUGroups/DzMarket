package com.dz.market.feature.sourcemonitor.worker

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.*
import com.dz.market.core.database.MarketplaceDao
import com.dz.market.core.datastore.AppSettings
import com.dz.market.core.notifications.MarketAlerts
import com.dz.market.core.network.WebViewRenderer
import com.dz.market.data.repository.DiscoveryRepository
import com.dz.market.domain.extraction.*
import com.dz.market.domain.quality.*
import com.dz.market.feature.sourcemonitor.data.*
import com.dz.market.feature.sourcemonitor.domain.*
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.delay
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.URI
import java.util.concurrent.TimeUnit
import kotlin.coroutines.cancellation.CancellationException

@HiltWorker
class SourceMonitorWorker @AssistedInject constructor(
    @Assisted ctx: Context, @Assisted params: WorkerParameters,
    private val dao: SourceMonitorDao, private val client: OkHttpClient,
    private val renderer: WebViewRenderer, private val discovery: DiscoveryRepository,
    private val markets: MarketplaceDao, private val alerts: MarketAlerts
) : CoroutineWorker(ctx, params) {

    private val json = Json { ignoreUnknownKeys = true }
    // User-Agent صريح يعرّف التطبيق (بدون انتحال متصفح)
    private val ua = "DZMarketIntelligence/1.0 (personal market research app)"

    override suspend fun doWork(): Result {
        val only = inputData.getString("sourceId")
        val manual = inputData.getBoolean("manual", false)
        val sources = dao.enabledSources().filter { only == null || it.sourceId == only }
            // المصدر الموقوف لا يُفحص تلقائياً حتى يطّلع المستخدم على التغيير الحرج؛ الفحص اليدوي متاح دائماً
            .filter { manual || dao.openCriticalCount(it.sourceId) == 0 }
            // الفترة الدنيا لكل مصدر (بهامش ساعة لأن أندرويد لا يضمن المواعيد)، ودقيقة على الأقل بين الفحوص اليدوية
            .filter { s -> (System.currentTimeMillis() - (s.lastCheckedAt ?: 0)) >= if (manual) 60_000L else (s.intervalHours - 1) * 3_600_000L }
        for ((i, s) in sources.withIndex()) {
            if (i > 0) delay(2_000) // مهلة بين الطلبات احتراماً للمواقع
            try { check(s) } catch (e: CancellationException) { throw e } catch (e: Exception) { /* مصدر واحد لا يوقف البقية */ }
        }
        return Result.success()
    }

    private suspend fun check(s: MonitoredSourceEntity) {
        val now = System.currentTimeMillis()
        val site = markets.all().firstOrNull { it.id == s.marketplaceId || sameSite(it.baseUrl, s.url) }
        if (site?.review?.blocksCollection == true) {
            save(s, now, listOf(ChangeFinding(ChangeType.TERMS_FORBIDDEN, Severity.CRITICAL,
                "${site.name}: شروط الموقع تمنع الجمع الآلي أو أنه مغلق. شارك الإعلان مع التطبيق يدوياً أو استعمل CSV.")), null)
            return
        }
        val origin = URI(s.url).let { "${it.scheme}://${it.rawAuthority}" }
        val robots = runCatching { get("$origin/robots.txt") }.getOrNull()?.takeIf { it.status == 200 }?.body

        if (!robotsAllow(robots, s.url)) {
            save(s, now, listOf(ChangeFinding(ChangeType.ROBOTS_DISALLOWED, Severity.CRITICAL,
                "robots.txt يمنع الوصول الآلي لهذا المسار. لن يتم السحب — استخدم API رسمي أو الإدخال اليدوي.")), null)
            return
        }
        val fetched = try {
            load(s, s.url).let { Triple(it.status, it.finalUrl, it.body) }
        } catch (e: Exception) {
            // الإلغاء الحقيقي للعمل يُعاد رميه؛ أما انتهاء المهلة وأخطاء الشبكة فتُسجَّل كتغيير في المصدر
            if (e is CancellationException && e !is TimeoutCancellationException) throw e
            save(s, now, listOf(ChangeFinding(ChangeType.HTTP_ERROR, Severity.MAJOR, "تعذّر تحميل الصفحة: ${e.javaClass.simpleName}")), null)
            return
        }
        val (status, finalUrl, body) = fetched

        val ruleRows = dao.rules(s.sourceId)
        val rules = ruleRows.map { SelectorRule(it.name, it.css, it.attr, it.type) }
        val base = StructureFingerprinter.build(s.sourceId, s.url, status, finalUrl, body, rules, robots, now)

        // استخراج المنتجات: فقط من صفحة سليمة (لا حجب ولا خطأ HTTP)
        val container = ruleRows.firstOrNull { it.name == "item" }?.css
        val itemRules = container?.let {
            SelectorItemRules(it, ruleRows.firstOrNull { r -> r.name == "item.title" }?.css, ruleRows.firstOrNull { r -> r.name == "item.price" }?.css)
        }
        val ex = if (base.blockSignal == null && status < 400) ListingExtractor.extract(body, finalUrl, itemRules)
        else ExtractionResult(ExtractionMethod.NONE, emptyList())
        val snap = base.copy(extractedCount = ex.listings.size, extractionMethod = ex.method.name)
        val prev = dao.lastSnapshot(s.sourceId)?.let { runCatching { json.decodeFromString<PageSnapshot>(it.json) }.getOrNull() }
        val findings = ChangeDetector.compare(prev, snap)
        // لا تُحفظ أسعار من مصدر فيه تغيير حرج (جديد أو لم يطّلع عليه المستخدم بعد)
        val trusted = findings.none { it.severity == Severity.CRITICAL } && dao.openCriticalCount(s.sourceId) == 0
        val dataFindings = if (trusted) verifyData(s, ex.listings, body, finalUrl, robots, now) else emptyList()
        save(s, now, findings + dataFindings, snap)
    }

    private fun robotsAllow(robots: String?, url: String): Boolean = robots == null ||
        RobotsRules.allows(robots, URI(url).let { it.rawPath.orEmpty().ifBlank { "/" } + (it.rawQuery?.let { q -> "?$q" } ?: "") })

    private fun host(url: String) = runCatching { URI(url).host?.removePrefix("www.") }.getOrNull()
    private fun sameSite(a: String, b: String) = host(a) != null && host(a) == host(b)

    private fun sameFamily(item: String, page: String) = sameSite(item, page) || host(page)?.let { host(item)?.endsWith(".$it") } == true

    private suspend fun load(s: MonitoredSourceEntity, url: String): Page =
        if (s.renderJs) renderer.render(url, s.waitSelector.takeIf { url == s.url }).let { Page(it.status, it.finalUrl, it.html) } else get(url)

    /** التحقق الدائم: حفظ مع فحص الأسعار، ثم فتح صفحات عيّنة ومطابقة السعر، ثم نوع السلع، ثم حكم على المصدر. */
    private suspend fun verifyData(
        s: MonitoredSourceEntity, items: List<ExtractedListing>, html: String, pageUrl: String, robots: String?, now: Long
    ): List<ChangeFinding> {
        val out = mutableListOf<ChangeFinding>()
        val firstTime = dao.observations(s.sourceId).none { it.total > 0 }
        var fresh = 0
        val quality = discovery.record(s.sourceId, s.marketplaceId, items, now, onNew = { fresh++ }) { listing, price, currency ->
            alerts.onLinkedPrice(listing, price, currency, now)
        }
        if (fresh > 0 && !firstTime) alerts.onNewListings(s.name, fresh)

        var sampled = 0; var confirmed = 0; var mismatched = 0
        val candidates = quality.filter { (i, q) -> q.trusted && i.url != pageUrl && i.url != s.url && sameFamily(i.url, pageUrl) }.keys
        for (item in candidates.shuffled().take(SAMPLES)) {
            delay(2_000)
            // متاجر itch.io الفرعية لها robots.txt خاص بكل نطاق
            val rules = if (sameSite(item.url, pageUrl)) robots
                else runCatching { get(URI(item.url).let { "${it.scheme}://${it.rawAuthority}/robots.txt" }) }.getOrNull()?.takeIf { it.status == 200 }?.body
            if (!robotsAllow(rules, item.url)) continue
            val page = try { load(s, item.url) } catch (e: Exception) {
                if (e is CancellationException && e !is TimeoutCancellationException) throw e
                continue
            }
            if (page.status >= 400 || StructureFingerprinter.detectBlock(page.status, page.body) != null) continue
            sampled++
            val v = DetailVerifier.verify(page.body, item.url, item.title, item.priceMinor!!, item.currency)
            if (v == ListingQuality.CONFIRMED) confirmed++
            if (v == ListingQuality.MISMATCH) mismatched++
            if (v != ListingQuality.PLAUSIBLE) discovery.setQuality(s.sourceId, item, v)
        }
        if (mismatched > confirmed) out += ChangeFinding(ChangeType.PRICE_MISMATCH, Severity.MAJOR,
            "سعر القائمة لا يطابق سعر صفحة الإعلان في $mismatched من $sampled عيّنات.")

        val history = dao.observations(s.sourceId)
        val hash = StructureFingerprinter.sha(SourceVerdicts.contentKey(items))
        val trusted = quality.values.count { it.trusted }
        // إعلان بلا سعر ليس كذباً؛ المشبوه هو السعر الوهمي أو الغامض
        val fake = quality.values.count { !it.trusted && it != ListingQuality.NO_PRICE }
        val verdict = SourceVerdicts.decide(items.size, items.size - fake, confirmed, mismatched, hash, now, history.map { PastCheck(it.checkedAt, it.contentHash) })
        if (verdict == SourceVerdict.SUSPECT && history.firstOrNull()?.verdict != SourceVerdict.SUSPECT) out += ChangeFinding(ChangeType.DATA_SUSPECT, Severity.MAJOR,
            "بيانات مشبوهة: $fake من ${items.size} إعلاناً بسعر وهمي أو غامض، أو أن العيّنات لا تطابق صفحاتها.")

        val goods = GoodsMonitor.observe(items.map { it.title }, dao.goodsRule(s.sourceId)?.toRule(), GoodsMonitor.headingOf(html))
        val before = history.firstOrNull { it.total > 0 }?.let {
            GoodsObservation(it.total, it.matchPercent, runCatching { json.decodeFromString<Map<String, Int>>(it.distribution) }.getOrDefault(emptyMap()), it.heading)
        }
        val drift = GoodsMonitor.drift(before, goods)
        if (GoodsDrift.SECTION_CONTENT_CHANGED in drift) out += ChangeFinding(ChangeType.GOODS_TYPE_CHANGED, Severity.MAJOR,
            "تغيّر محتوى القسم: السلع المتوقعة نزلت من ${before?.matchPercent}% إلى ${goods.matchPercent}%.")
        else if (GoodsDrift.DISTRIBUTION_CHANGED in drift) out += ChangeFinding(ChangeType.GOODS_TYPE_CHANGED, Severity.MINOR, "تغيّر توزيع أنواع السلع في الصفحة بشكل كبير.")
        if (GoodsDrift.HEADING_CHANGED in drift) out += ChangeFinding(ChangeType.SECTION_CHANGED, Severity.MINOR, "تغيّر عنوان القسم من «${before?.heading}» إلى «${goods.heading ?: "—"}».")

        dao.insertObservation(SourceObservationEntity(
            sourceId = s.sourceId, checkedAt = now, total = items.size, trusted = trusted, sampled = sampled, confirmed = confirmed,
            contentHash = hash, verdict = verdict, matchPercent = goods.matchPercent,
            distribution = json.encodeToString(goods.distribution), heading = goods.heading
        ))
        return out
    }

    private suspend fun save(s: MonitoredSourceEntity, now: Long, findings: List<ChangeFinding>, snap: PageSnapshot?) {
        snap?.let {
            dao.insertSnapshot(SnapshotEntity(sourceId = s.sourceId, takenAt = now, json = json.encodeToString(it)))
            dao.pruneSnapshots(s.sourceId)
        }
        if (findings.isNotEmpty())
            dao.insertEvents(findings.map { ChangeEventEntity(sourceId = s.sourceId, detectedAt = now, type = it.type.name, severity = it.severity.name, message = it.message) })
        val penalty = findings.sumOf { when (it.severity) { Severity.CRITICAL -> 60; Severity.MAJOR -> 30; Severity.MINOR -> 8; else -> 0 }.toInt() }
        // ما دام هناك تغيير حرج لم يُراجَع لا نعرض المصدر كأنه سليم
        val cap = if (dao.openCriticalCount(s.sourceId) > 0) 40 else 100
        dao.upsertSource(s.copy(lastCheckedAt = now, healthScore = (100 - penalty).coerceIn(0, cap)))
        s.marketplaceId?.let { markets.setStatus(it, marketStatus(findings, snap)) }
        findings.filter { it.severity >= Severity.MAJOR }.maxByOrNull { it.severity }?.let { alerts.onSourceChange(s.sourceId, s.name, it.message) }
    }

    private fun marketStatus(f: List<ChangeFinding>, snap: PageSnapshot?) = when {
        f.any { it.type == ChangeType.TERMS_FORBIDDEN } -> "UNVERIFIED"
        f.any { it.type == ChangeType.ROBOTS_DISALLOWED } -> "DISALLOWED_BY_ROBOTS"
        f.any { it.type == ChangeType.BLOCKED } -> "BLOCKED"
        f.any { it.type == ChangeType.HTTP_ERROR } -> "ERROR"
        (snap?.extractedCount ?: 0) > 0 -> "ACTIVE"
        else -> "REACHABLE"
    }

    private class Page(val status: Int, val finalUrl: String, val body: String)

    private fun get(url: String): Page {
        val req = Request.Builder().url(url).header("User-Agent", ua).header("Accept-Language", "ar,fr;q=0.8,en;q=0.6").build()
        client.newBuilder().callTimeout(30, TimeUnit.SECONDS).build().newCall(req).execute().use { r ->
            return Page(r.code, r.request.url.toString(), r.body?.string().orEmpty().take(2_000_000))
        }
    }

    companion object {
        /** صفحات إعلانات تُفتح في كل فحص لمطابقة السعر. قليلة عمداً احتراماً للمواقع. */
        private const val SAMPLES = 2
        private val online = Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()

        /** الفحص الأول يتم عبر runNow من DzApp بعد استيراد المواقع. replace عند تغيير الإعدادات. */
        fun schedule(ctx: Context, s: AppSettings, replace: Boolean = false) {
            val c = Constraints.Builder().setRequiresBatteryNotLow(true)
                .setRequiredNetworkType(if (s.wifiOnly) NetworkType.UNMETERED else NetworkType.CONNECTED).build()
            WorkManager.getInstance(ctx).enqueueUniquePeriodicWork(
                "source_monitor", if (replace) ExistingPeriodicWorkPolicy.UPDATE else ExistingPeriodicWorkPolicy.KEEP,
                PeriodicWorkRequestBuilder<SourceMonitorWorker>(s.checkHours.toLong(), TimeUnit.HOURS)
                    .setInitialDelay(s.checkHours.toLong(), TimeUnit.HOURS).setConstraints(c).build())
        }

        fun runNow(ctx: Context, sourceId: String? = null) = WorkManager.getInstance(ctx).enqueue(
            OneTimeWorkRequestBuilder<SourceMonitorWorker>().setConstraints(online)
                .setInputData(workDataOf("sourceId" to sourceId, "manual" to true)).build())
    }
}
