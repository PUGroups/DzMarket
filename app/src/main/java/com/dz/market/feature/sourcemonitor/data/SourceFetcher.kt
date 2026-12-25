package com.dz.market.feature.sourcemonitor.data

import com.dz.market.core.database.MarketplaceDao
import com.dz.market.core.database.entity.MarketplaceEntity
import com.dz.market.core.network.WebViewRenderer
import com.dz.market.data.seed.MarketplaceSeeder
import com.dz.market.domain.extraction.*
import com.dz.market.feature.sourcemonitor.domain.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.URI
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.cancellation.CancellationException

enum class PreviewProblem { TERMS, ROBOTS, BLOCKED, HTTP, LOAD }

/** نتيجة زر «جرّب»: ما سيُستخرج فعلاً لو حُفظ المصدر، دون حفظ شيء. */
data class SourcePreview(
    val problem: PreviewProblem? = null, val detail: String = "",
    val method: ExtractionMethod = ExtractionMethod.NONE, val items: List<ExtractedListing> = emptyList(),
    /** الصفحة العادية فارغة ونجح JavaScript. */
    val needsJs: Boolean = false, val imagesProtected: Boolean = false
)

/** جلب الصفحات للمراقب وللتجربة معاً: الشروط ثم robots.txt ثم الصفحة، بلا طريق آخر حولها. */
@Singleton
class SourceFetcher @Inject constructor(
    private val client: OkHttpClient, private val renderer: WebViewRenderer, private val markets: MarketplaceDao
) {
    class Page(val status: Int, val finalUrl: String, val body: String)

    fun get(url: String): Page {
        val req = Request.Builder().url(url).header("User-Agent", USER_AGENT).header("Accept-Language", "ar,fr;q=0.8,en;q=0.6").build()
        client.newBuilder().callTimeout(30, TimeUnit.SECONDS).build().newCall(req).execute().use { r ->
            return Page(r.code, r.request.url.toString(), r.body?.string().orEmpty().take(2_000_000))
        }
    }

    suspend fun load(url: String, renderJs: Boolean, wait: String?): Page =
        if (renderJs) renderer.render(url, wait).let { Page(it.status, it.finalUrl, it.html) } else get(url)

    fun robotsOf(url: String): String? =
        runCatching { get(URI(url).let { "${it.scheme}://${it.rawAuthority}/robots.txt" }) }.getOrNull()?.takeIf { it.status == 200 }?.body

    fun robotsAllow(robots: String?, url: String): Boolean = robots == null ||
        RobotsRules.allows(robots, URI(url).let { it.rawPath.orEmpty().ifBlank { "/" } + (it.rawQuery?.let { q -> "?$q" } ?: "") })

    /** الرابط يحدد الموقع قبل المعرّف المحفوظ: تعديل الرابط لا يتجاوز مراجعة الموقع الجديد. */
    suspend fun siteOf(url: String, marketplaceId: String?): MarketplaceEntity? {
        val all = markets.all()
        return all.filter { sameSite(it.baseUrl, url) }.let { l -> l.firstOrNull { it.review.blocksCollection } ?: l.firstOrNull { it.id == marketplaceId } ?: l.firstOrNull() }
            ?: all.firstOrNull { it.id == marketplaceId }
    }

    suspend fun marketIdFor(url: String): String? = markets.all().firstOrNull { sameSite(it.baseUrl, url) }?.id

    /** الاسم والسعر والرابط فقط من موقع تمنع شروطه إعادة عرض صوره. */
    fun visible(site: MarketplaceEntity?, items: List<ExtractedListing>) =
        if (site?.id in MarketplaceSeeder.FACTS_ONLY) items.map { it.copy(imageUrl = null) } else items

    suspend fun preview(i: SourceInput): SourcePreview = withContext(Dispatchers.IO) {
        val url = i.url.trim()
        try {
            val site = siteOf(url, null)
            if (site?.review?.blocksCollection == true) return@withContext SourcePreview(PreviewProblem.TERMS, site.name)
            if (!robotsAllow(robotsOf(url), url)) return@withContext SourcePreview(PreviewProblem.ROBOTS)
            suspend fun attempt(js: Boolean): SourcePreview {
                val p = load(url, js, i.wait.trim().ifEmpty { null }.takeIf { i.method == FetchMethod.JS })
                StructureFingerprinter.detectBlock(p.status, p.body)?.let { return SourcePreview(PreviewProblem.BLOCKED, it) }
                if (p.status >= 400) return SourcePreview(PreviewProblem.HTTP, p.status.toString())
                val ex = ListingExtractor.extract(p.body, p.finalUrl, i.itemRules())
                return SourcePreview(method = ex.method, items = visible(site, ex.listings), imagesProtected = site?.id in MarketplaceSeeder.FACTS_ONLY)
            }
            val first = attempt(i.method == FetchMethod.JS)
            if (i.method != FetchMethod.AUTO || first.problem != null || first.items.isNotEmpty()) return@withContext first
            val js = attempt(true)
            if (js.items.isNotEmpty()) js.copy(needsJs = true) else first
        } catch (e: Exception) {
            if (e is CancellationException && e !is TimeoutCancellationException) throw e
            SourcePreview(PreviewProblem.LOAD, e.javaClass.simpleName)
        }
    }

    companion object {
        // User-Agent صريح يعرّف التطبيق (بدون انتحال متصفح)
        const val USER_AGENT = "DZMarketIntelligence/1.0 (personal market research app)"
        private fun host(url: String) = runCatching { URI(url).host?.lowercase()?.removePrefix("www.") }.getOrNull()
        fun sameSite(a: String, b: String) = host(a) != null && host(a) == host(b)
        fun sameFamily(item: String, page: String) = sameSite(item, page) || host(page)?.let { host(item)?.endsWith(".$it") } == true
    }
}
