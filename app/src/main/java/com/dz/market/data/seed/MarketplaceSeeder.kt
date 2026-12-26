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
        Entry("proxima", "Proxima", "https://proxima.market/", ProductKind.PHYSICAL, "AUTO_PROBE"),
        Entry("electropro", "Electro Pro DZ", "https://www.electroprodz.com/", ProductKind.PHYSICAL, "AUTO_PROBE"),
        Entry("hardsoft", "Hardsoft", "https://hardsoft.dz/", ProductKind.PHYSICAL, "AUTO_PROBE"),
        Entry("ami", "AMI Informatique", "https://ami-dz.com/", ProductKind.PHYSICAL, "AUTO_PROBE"),
        Entry("tiza", "Tiza Informatique", "https://www.tiza-informatique.com/", ProductKind.PHYSICAL, "AUTO_PROBE"),
        Entry("ho_para", "H&O Parapharmacie", "https://ho-parapharmacie.com/", ProductKind.PHYSICAL, "AUTO_PROBE"),
        Entry("mcs_para", "Parapharmacie MCS", "https://parapharmaciemcs.com/", ProductKind.PHYSICAL, "AUTO_PROBE"),
        Entry("siri", "Siri Shopping", "https://siri-shopping.com/", ProductKind.PHYSICAL, "AUTO_PROBE"),
        Entry("click_dz", "Click Informatique", "https://click-dz.com/", ProductKind.PHYSICAL, "AUTO_PROBE"),
        Entry("casa_dz", "La Casa d'Algérie", "https://casadalgerie.com/", ProductKind.PHYSICAL, "AUTO_PROBE"),
        Entry("hoco_dz", "Hoco Algérie", "https://www.hoco-algerie.com/", ProductKind.PHYSICAL, "AUTO_PROBE"),
        Entry("prixalgerie", "PrixAlgerie", "https://prixalgerie.com/", ProductKind.PHYSICAL, "MANUAL_ONLY"),
        Entry("fresh_skin_aura", "Fresh Skin Aura", "https://freshskinaura.dz/", ProductKind.PHYSICAL, "MANUAL_ONLY"),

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
     * Dlaladz: إعلانات حقيقية، لكن المادة 5 من شروطه (dlaladz.com/terms) تمنع الأدوات الآلية. Websoog: متجر حقيقي؛ كتالوجه العادي فيه روابط وصور.
     * Jumia: غادرت الجزائر في فبراير 2026. Batolis: صفحة خادم فارغة. Bazaria: صفحة تعريف بلا إعلانات.
     * Alger Bazar: هواتف 2019-2021 بصورة مكيّف لكل المنتجات، ونص يقول إن المتجر في تولوز. HomeCenter: لا يستجيب.
     */
    private val reviews = listOf(
        Review("ouedkniss", "MANUAL_ONLY", SiteReview.TERMS_FORBID), Review("kloufi", "MANUAL_ONLY", SiteReview.TERMS_FORBID),
        Review("dlaladz", "MANUAL_ONLY", SiteReview.TERMS_FORBID, SECOND_REVIEW), Review("websoog", "AUTO_PROBE", SiteReview.REAL_DATA, THIRD_REVIEW),
        Review("jumia_dz", "MANUAL_ONLY", SiteReview.CLOSED), Review("batolis", "MANUAL_ONLY", SiteReview.NO_LISTINGS),
        Review("bazaria", "MANUAL_ONLY", SiteReview.NO_LISTINGS), Review("alger_bazar", "MANUAL_ONLY", SiteReview.SUSPICIOUS),
        Review("homecenter", "AUTO_PROBE", SiteReview.UNREACHABLE),
        // متاجر روجعت بأداة .github/review_sources.py: لا قاعدة ضد الجمع الآلي فيما قُرئ
        Review("proxima", "AUTO_PROBE", SiteReview.REAL_DATA, SECOND_REVIEW),
        Review("electropro", "AUTO_PROBE", SiteReview.REAL_DATA, SECOND_REVIEW),
        Review("hardsoft", "AUTO_PROBE", SiteReview.REAL_DATA, SECOND_REVIEW),
        Review("ami", "AUTO_PROBE", SiteReview.REAL_DATA, SECOND_REVIEW),
        Review("tiza", "AUTO_PROBE", SiteReview.REAL_DATA, SECOND_REVIEW),
        Review("ho_para", "AUTO_PROBE", SiteReview.REAL_DATA, SECOND_REVIEW),
        Review("mcs_para", "AUTO_PROBE", SiteReview.REAL_DATA, SECOND_REVIEW),
        Review("siri", "AUTO_PROBE", SiteReview.REAL_DATA, THIRD_REVIEW), Review("click_dz", "AUTO_PROBE", SiteReview.REAL_DATA, THIRD_REVIEW),
        Review("casa_dz", "AUTO_PROBE", SiteReview.REAL_DATA, THIRD_REVIEW), Review("hoco_dz", "AUTO_PROBE", SiteReview.REAL_DATA, THIRD_REVIEW),
        Review("prixalgerie", "MANUAL_ONLY", SiteReview.TERMS_FORBID, SECOND_REVIEW), Review("fresh_skin_aura", "MANUAL_ONLY", SiteReview.TERMS_FORBID, SECOND_REVIEW),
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
        MonitoredSourceEntity(sourceId = "proxima_phones", name = "Proxima · Smartphones", url = "https://proxima.market/product-category/smartphone-et-objets-connectes/smartphones/", marketplaceId = "proxima"),
        MonitoredSourceEntity(sourceId = "proxima_fridges", name = "Proxima · Réfrigérateurs", url = "https://proxima.market/product-category/gros-electromenager/refrigerateur/", marketplaceId = "proxima"),
        MonitoredSourceEntity(sourceId = "proxima_washers", name = "Proxima · Machines à laver", url = "https://proxima.market/product-category/gros-electromenager/machine-a-laver/", marketplaceId = "proxima"),
        MonitoredSourceEntity(sourceId = "proxima_tv", name = "Proxima · TV", url = "https://proxima.market/product-category/tv-image-et-son/tv/", marketplaceId = "proxima"),
        MonitoredSourceEntity(sourceId = "electropro_best", name = "Electro Pro DZ · Meilleures ventes", url = "https://www.electroprodz.com/collections/meilleuresventes", marketplaceId = "electropro"),
        MonitoredSourceEntity(sourceId = "electropro_coffee", name = "Electro Pro DZ · Machines à café", url = "https://www.electroprodz.com/collections/machines-a-cafe", marketplaceId = "electropro"),
        MonitoredSourceEntity(sourceId = "electropro_vacuum", name = "Electro Pro DZ · Aspirateurs", url = "https://www.electroprodz.com/collections/aspirateurs", marketplaceId = "electropro"),
        MonitoredSourceEntity(sourceId = "hardsoft_laptops", name = "Hardsoft · PC portables", url = "https://hardsoft.dz/categorie.php?id=13", marketplaceId = "hardsoft"),
        MonitoredSourceEntity(sourceId = "hardsoft_gpu", name = "Hardsoft · Cartes graphiques", url = "https://hardsoft.dz/categorie.php?id=19", marketplaceId = "hardsoft"),
        MonitoredSourceEntity(sourceId = "hardsoft_cpu", name = "Hardsoft · Processeurs", url = "https://hardsoft.dz/categorie.php?id=4", marketplaceId = "hardsoft"),
        MonitoredSourceEntity(sourceId = "ami_shop", name = "AMI Informatique · Boutique", url = "https://ami-dz.com/boutique/", marketplaceId = "ami"),
        MonitoredSourceEntity(sourceId = "ami_gpu", name = "AMI Informatique · Cartes graphiques", url = "https://ami-dz.com/categorie-produit/composants-pc/cartes-graphiques-composants-pc/", marketplaceId = "ami"),
        MonitoredSourceEntity(sourceId = "ami_cpu", name = "AMI Informatique · Processeurs", url = "https://ami-dz.com/categorie-produit/composants-pc/processeurs-cpu-composants-pc/", marketplaceId = "ami"),
        MonitoredSourceEntity(sourceId = "tiza_gpu", name = "Tiza Informatique · Cartes graphiques", url = "https://www.tiza-informatique.com/categorie-produit/composants-pc/carte-graphique/", marketplaceId = "tiza", renderJs = true),
        MonitoredSourceEntity(sourceId = "tiza_cpu", name = "Tiza Informatique · Processeurs", url = "https://www.tiza-informatique.com/categorie-produit/composants-pc/processeurs/", marketplaceId = "tiza", renderJs = true),
        MonitoredSourceEntity(sourceId = "tiza_laptops", name = "Tiza Informatique · PC portables", url = "https://www.tiza-informatique.com/categorie-produit/ordinateurs-portable/", marketplaceId = "tiza", renderJs = true),
        MonitoredSourceEntity(sourceId = "ho_para_shop", name = "H&O Parapharmacie · Boutique", url = "https://ho-parapharmacie.com/shop/", marketplaceId = "ho_para"),
        MonitoredSourceEntity(sourceId = "mcs_para_face", name = "Parapharmacie MCS · Visage", url = "https://parapharmaciemcs.com/collections/soins-visage", marketplaceId = "mcs_para"),
        MonitoredSourceEntity(sourceId = "mcs_para_cerave", name = "Parapharmacie MCS · CeraVe", url = "https://parapharmaciemcs.com/collections/cerave", marketplaceId = "mcs_para"),
        MonitoredSourceEntity(sourceId = "websoog_catalog", name = "Websoog · Catalogue", url = "https://www.websoog.com/fr/2-accueil", marketplaceId = "websoog"),
        MonitoredSourceEntity(sourceId = "siri_home", name = "Siri Shopping · Électroménager", url = "https://siri-shopping.com/4-electromenager", marketplaceId = "siri"),
        MonitoredSourceEntity(sourceId = "siri_fridges", name = "Siri Shopping · Réfrigérateurs", url = "https://siri-shopping.com/13-refrigerateurs", marketplaceId = "siri"),
        MonitoredSourceEntity(sourceId = "siri_tv", name = "Siri Shopping · Smart TV", url = "https://siri-shopping.com/109-smart-tv", marketplaceId = "siri"),
        MonitoredSourceEntity(sourceId = "siri_washers", name = "Siri Shopping · Machines à laver", url = "https://siri-shopping.com/112-machine-a-laver-hublot", marketplaceId = "siri"),
        MonitoredSourceEntity(sourceId = "click_cpu", name = "Click Informatique · Processeurs", url = "https://click-dz.com/categorie-produit/composants/processeur/", marketplaceId = "click_dz"),
        MonitoredSourceEntity(sourceId = "click_gpu", name = "Click Informatique · Cartes graphiques", url = "https://click-dz.com/categorie-produit/composants/carte-graphique/", marketplaceId = "click_dz"),
        MonitoredSourceEntity(sourceId = "click_laptops", name = "Click Informatique · PC portables", url = "https://click-dz.com/categorie-produit/ordinateurs/pc-portable/", marketplaceId = "click_dz"),
        MonitoredSourceEntity(sourceId = "casa_coffee", name = "La Casa d'Algérie · Machines à café", url = "https://casadalgerie.com/categorie-produit/electromenager/cafetiere/", marketplaceId = "casa_dz"),
        MonitoredSourceEntity(sourceId = "casa_vacuum", name = "La Casa d'Algérie · Aspirateurs", url = "https://casadalgerie.com/categorie-produit/electromenager/aspirateur/", marketplaceId = "casa_dz"),
        MonitoredSourceEntity(sourceId = "casa_fryers", name = "La Casa d'Algérie · Air fryers", url = "https://casadalgerie.com/categorie-produit/electromenager/friteuse/", marketplaceId = "casa_dz"),
        MonitoredSourceEntity(sourceId = "hoco_chargers", name = "Hoco Algérie · Chargeurs", url = "https://www.hoco-algerie.com/categorie-produit/chargeurs/", marketplaceId = "hoco_dz"),
        MonitoredSourceEntity(sourceId = "hoco_cables", name = "Hoco Algérie · Câbles", url = "https://www.hoco-algerie.com/categorie-produit/cables/", marketplaceId = "hoco_dz"),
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
            if (r.id == "websoog") monitor.disable("websoog_offers") // صفحة تطبيقه بلا روابط؛ الكتالوج العادي حلّ محلها
            listingPages.filter { it.marketplaceId == r.id }.forEach { monitor.insertSourceIfAbsent(it) }
        }
        return added
    }

    companion object {
        /** المادة 12 من شروط Proxima تمنع إعادة عرض عناصر الموقع، وHoco تنص على حماية نصوصه وصوره: الاسم والسعر والرابط فقط. بقية المتاجر: الصورة تُعرض من رابطها عند المتجر. */
        val FACTS_ONLY = setOf("proxima", "hoco_dz")
        private const val REVIEW_DATE = 1_798_070_400_000L // 2026-12-24 UTC
        private const val SECOND_REVIEW = 1_798_156_800_000L // 2026-12-25 UTC
        private const val THIRD_REVIEW = 1_798_243_200_000L // 2026-12-26 UTC
    }
}
