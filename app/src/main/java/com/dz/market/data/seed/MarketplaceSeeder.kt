package com.dz.market.data.seed

import com.dz.market.core.database.MarketplaceDao
import com.dz.market.core.database.entity.MarketplaceEntity
import com.dz.market.domain.model.ProductKind
import com.dz.market.domain.model.SiteReview
import com.dz.market.feature.sourcemonitor.data.MonitoredSourceEntity
import com.dz.market.feature.sourcemonitor.data.SourceMonitorDao
import javax.inject.Inject

/**
 * كتالوج المواقع المذكورة في المشروع. policy هنا تصنيف افتراضي من معرفتي العامة وليس تحققاً من شروط كل موقع:
 *  AUTO_PROBE = يجرّب التطبيق صفحة الموقع الرئيسية ويحترم robots.txt ويُبلّغ بالحجب؛
 *  API_KEY_REQUIRED = يوجد API رسمي بمفتاح (الموصّل لم يُبنَ بعد)؛
 *  MANUAL_ONLY = إدخال يدوي أو CSV.
 * الحالة الحقيقية (يعمل/محجوب/...) تُحدَّد فقط بعد فحص فعلي من هاتفك.
 */
class MarketplaceSeeder @Inject constructor(
    private val markets: MarketplaceDao,
    private val monitor: SourceMonitorDao
) {
    private data class Entry(val id: String, val name: String, val url: String, val kind: ProductKind?, val policy: String, val renderJs: Boolean = false)

    private val catalog = listOf(
        Entry("ouedkniss", "Ouedkniss", "https://www.ouedkniss.com/", ProductKind.PHYSICAL, "AUTO_PROBE", renderJs = true),
        Entry("kloufi", "Kloufi", "https://www.kloufi.com/", ProductKind.PHYSICAL, "AUTO_PROBE"),
        Entry("dlaladz", "Dlaladz", "https://dlaladz.com/", ProductKind.PHYSICAL, "AUTO_PROBE"),
        Entry("bazaria", "Bazaria", "https://www.bazaria.co/", ProductKind.PHYSICAL, "AUTO_PROBE"),
        Entry("facebook_marketplace", "Facebook Marketplace", "https://www.facebook.com/marketplace/", ProductKind.PHYSICAL, "MANUAL_ONLY"),
        Entry("jumia_dz", "Jumia Algérie", "https://www.jumia.dz/", ProductKind.PHYSICAL, "AUTO_PROBE"),
        Entry("batolis", "Batolis", "https://batolis.com/", ProductKind.PHYSICAL, "AUTO_PROBE"),
        Entry("alger_bazar", "Alger Bazar", "https://alger-bazar.com/", ProductKind.PHYSICAL, "AUTO_PROBE"),
        Entry("websoog", "Websoog", "https://websoog.com/", ProductKind.PHYSICAL, "AUTO_PROBE"),
        Entry("homecenter", "HomeCenter", "https://www.homecenter.dz/", ProductKind.PHYSICAL, "AUTO_PROBE"),

        Entry("codecanyon", "CodeCanyon", "https://codecanyon.net/", ProductKind.DIGITAL, "API_KEY_REQUIRED"),
        Entry("themeforest", "ThemeForest", "https://themeforest.net/", ProductKind.DIGITAL, "API_KEY_REQUIRED"),
        Entry("envato_elements", "Envato Elements", "https://elements.envato.com/", ProductKind.DIGITAL, "API_KEY_REQUIRED"),
        Entry("creativefabrica", "Creative Fabrica", "https://www.creativefabrica.com/", ProductKind.DIGITAL, "AUTO_PROBE"),
        Entry("creativemarket", "Creative Market", "https://creativemarket.com/", ProductKind.DIGITAL, "AUTO_PROBE"),
        Entry("gumroad", "Gumroad", "https://gumroad.com/", ProductKind.DIGITAL, "AUTO_PROBE"),
        Entry("etsy", "Etsy", "https://www.etsy.com/", ProductKind.DIGITAL, "API_KEY_REQUIRED"),
        Entry("udemy", "Udemy", "https://www.udemy.com/", ProductKind.DIGITAL, "API_KEY_REQUIRED"),
        Entry("skillshare", "Skillshare", "https://www.skillshare.com/", ProductKind.DIGITAL, "AUTO_PROBE"),
        Entry("fiverr", "Fiverr", "https://www.fiverr.com/", ProductKind.DIGITAL, "MANUAL_ONLY"),
        Entry("producthunt", "Product Hunt", "https://www.producthunt.com/", ProductKind.DIGITAL, "API_KEY_REQUIRED"),
        Entry("appsumo", "AppSumo", "https://www.appsumo.com/", ProductKind.DIGITAL, "AUTO_PROBE"),
        Entry("itch_io", "itch.io", "https://itch.io/", ProductKind.DIGITAL, "AUTO_PROBE"),
        Entry("unity_asset_store", "Unity Asset Store", "https://assetstore.unity.com/", ProductKind.DIGITAL, "MANUAL_ONLY"),
        Entry("unreal_marketplace", "Unreal Engine Marketplace", "https://www.unrealengine.com/marketplace/", ProductKind.DIGITAL, "MANUAL_ONLY"),

        Entry("google_trends", "Google Trends (DZ)", "https://trends.google.com/trends/explore?geo=DZ", null, "MANUAL_ONLY"),
        Entry("facebook_ads_library", "Facebook Ads Library", "https://www.facebook.com/ads/library/", null, "API_KEY_REQUIRED"),
        Entry("tiktok_creative_center", "TikTok Creative Center", "https://ads.tiktok.com/business/creativecenter/", null, "MANUAL_ONLY")
    )

    private data class Review(val id: String, val policy: String, val result: SiteReview, val at: Long = REVIEW_DATE)

    /**
     * مراجعة فعلية لبيانات المواقع وشروطها (REVIEW_DATE؛ التفاصيل والمصادر في docs/SITES.md):
     * Ouedkniss: المادة 9 من الشروط تمنع أي استخراج دون إذن كتابي. Kloufi: القسمان 8 و13 يمنعان الاستخراج الآلي.
     * Dlaladz: إعلانات حقيقية، لكن المادة 5 من شروطه (dlaladz.com/terms) تمنع الأدوات الآلية. Websoog: متجر حقيقي يعمل بـ JavaScript.
     * Jumia: غادرت الجزائر في فبراير 2026. Batolis: صفحة خادم فارغة. Bazaria: صفحة تعريف بلا إعلانات.
     * Alger Bazar: هواتف 2019-2021 بصورة مكيّف لكل المنتجات، ونص يقول إن المتجر في تولوز. HomeCenter: لا يستجيب.
     */
    private val reviews = listOf(
        Review("ouedkniss", "MANUAL_ONLY", SiteReview.TERMS_FORBID), Review("kloufi", "MANUAL_ONLY", SiteReview.TERMS_FORBID),
        Review("dlaladz", "MANUAL_ONLY", SiteReview.TERMS_FORBID, SECOND_REVIEW), Review("websoog", "AUTO_PROBE", SiteReview.REAL_UNMATCHED, SECOND_REVIEW),
        Review("jumia_dz", "MANUAL_ONLY", SiteReview.CLOSED), Review("batolis", "MANUAL_ONLY", SiteReview.NO_LISTINGS),
        Review("bazaria", "MANUAL_ONLY", SiteReview.NO_LISTINGS), Review("alger_bazar", "MANUAL_ONLY", SiteReview.SUSPICIOUS),
        Review("homecenter", "AUTO_PROBE", SiteReview.UNREACHABLE),
        // المواقع الرقمية: الشروط تمنع الاستخراج الآلي في كلها ما عدا itch.io (docs/SITES.md)
        Review("codecanyon", "API_KEY_REQUIRED", SiteReview.API_ONLY), Review("themeforest", "API_KEY_REQUIRED", SiteReview.API_ONLY),
        Review("envato_elements", "MANUAL_ONLY", SiteReview.TERMS_FORBID), Review("creativefabrica", "MANUAL_ONLY", SiteReview.TERMS_FORBID),
        Review("creativemarket", "MANUAL_ONLY", SiteReview.TERMS_FORBID), Review("gumroad", "MANUAL_ONLY", SiteReview.TERMS_FORBID),
        Review("etsy", "MANUAL_ONLY", SiteReview.TERMS_FORBID), Review("udemy", "MANUAL_ONLY", SiteReview.TERMS_FORBID),
        Review("skillshare", "MANUAL_ONLY", SiteReview.TERMS_FORBID), Review("producthunt", "MANUAL_ONLY", SiteReview.TERMS_FORBID),
        Review("appsumo", "MANUAL_ONLY", SiteReview.TERMS_FORBID), Review("unity_asset_store", "MANUAL_ONLY", SiteReview.TERMS_FORBID),
        Review("unreal_marketplace", "MANUAL_ONLY", SiteReview.REPLACED), Review("itch_io", "AUTO_PROBE", SiteReview.REAL_DATA),
        Review("fiverr", "MANUAL_ONLY", SiteReview.TERMS_FORBID, SECOND_REVIEW), Review("tiktok_creative_center", "MANUAL_ONLY", SiteReview.TERMS_FORBID, SECOND_REVIEW),
        Review("google_trends", "MANUAL_ONLY", SiteReview.MANUAL_TOOL, SECOND_REVIEW), Review("facebook_ads_library", "MANUAL_ONLY", SiteReview.MANUAL_TOOL, SECOND_REVIEW)
    )

    /** صفحات إعلانات فُتحت فعلاً ووُجدت فيها منتجات بأسعار. */
    private val listingPages = listOf(
        MonitoredSourceEntity(sourceId = "websoog_offers", name = "Websoog", url = "https://www.websoog.com/websoog-app/?lang=fr#/offers", marketplaceId = "websoog", renderJs = true),
        MonitoredSourceEntity(sourceId = "itch_assets", name = "itch.io", url = "https://itch.io/game-assets", marketplaceId = "itch_io")
    )

    /** يضيف المواقع الناقصة فقط ولا يلمس حالة موقع موجود. يعيد true إن أُضيف جديد. */
    suspend fun seed(): Boolean {
        var added = false
        for (e in catalog) {
            if (markets.insertIgnore(MarketplaceEntity(e.id, e.name, e.url, e.kind, e.policy)) != -1L) added = true
            if (e.policy == "AUTO_PROBE" && reviews.none { it.id == e.id && it.result != SiteReview.UNREACHABLE })
                monitor.insertSourceIfAbsent(
                    MonitoredSourceEntity(sourceId = "${e.id}_home", name = e.name, url = e.url, marketplaceId = e.id, renderJs = e.renderJs)
                )
        }
        for (r in reviews) if (markets.applyReview(r.id, r.policy, r.result, r.at) > 0) {
            added = true
            // الصفحة الرئيسية لا تكفي حين توجد صفحة إعلانات مؤكدة، والموقع غير الصالح لا يُطرق بابه
            when (r.result) {
                SiteReview.UNREACHABLE -> {}
                SiteReview.REAL_DATA, SiteReview.REAL_UNMATCHED -> monitor.disable("${r.id}_home")
                else -> monitor.disableAllOf(r.id)
            }
            listingPages.filter { it.marketplaceId == r.id }.forEach { monitor.insertSourceIfAbsent(it) }
        }
        return added
    }

    private companion object {
        const val REVIEW_DATE = 1_798_070_400_000L // 2026-12-24 UTC
        const val SECOND_REVIEW = 1_798_156_800_000L // 2026-12-25 UTC
    }
}
