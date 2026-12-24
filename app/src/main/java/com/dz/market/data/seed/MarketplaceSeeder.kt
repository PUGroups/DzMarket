package com.dz.market.data.seed

import com.dz.market.core.database.MarketplaceDao
import com.dz.market.core.database.entity.MarketplaceEntity
import com.dz.market.domain.model.ProductKind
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

    /** يضيف المواقع الناقصة فقط ولا يلمس حالة موقع موجود. يعيد true إن أُضيف جديد. */
    suspend fun seed(): Boolean {
        var added = false
        for (e in catalog) {
            if (markets.insertIgnore(MarketplaceEntity(e.id, e.name, e.url, e.kind, e.policy)) != -1L) added = true
            if (e.policy == "AUTO_PROBE")
                monitor.insertSourceIfAbsent(
                    MonitoredSourceEntity(sourceId = "${e.id}_home", name = e.name, url = e.url, marketplaceId = e.id, renderJs = e.renderJs)
                )
        }
        return added
    }
}
