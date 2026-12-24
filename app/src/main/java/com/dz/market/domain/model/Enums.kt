package com.dz.market.domain.model

import androidx.annotation.StringRes
import com.dz.market.R

enum class ProductKind { PHYSICAL, DIGITAL }

enum class CompetitionLevel(@StringRes val labelRes: Int) {
    VERY_LOW(R.string.comp_very_low), LOW(R.string.comp_low), MEDIUM(R.string.comp_medium),
    HIGH(R.string.comp_high), VERY_HIGH(R.string.comp_very_high)
}

enum class Availability(@StringRes val labelRes: Int) {
    IN_STOCK(R.string.avail_in_stock), LIMITED(R.string.avail_limited),
    OUT_OF_STOCK(R.string.avail_out_of_stock), UNKNOWN(R.string.label_unknown)
}

/** مصدر الموثوقية: لا نخلط المعلومة المؤكدة بالتقدير. */
enum class DataOrigin(@StringRes val labelRes: Int) {
    VERIFIED(R.string.origin_verified), IMPORTED(R.string.origin_imported),
    MANUAL(R.string.origin_manual), ESTIMATED(R.string.origin_estimated)
}

enum class LicenseType(@StringRes val labelRes: Int) {
    PERSONAL(R.string.lic_personal), COMMERCIAL(R.string.lic_commercial), EXTENDED(R.string.lic_extended),
    SUBSCRIPTION(R.string.lic_subscription), OPEN_SOURCE(R.string.lic_open_source), UNKNOWN(R.string.label_unknown)
}

/** لا نفترض أبداً السماح: الافتراضي UNKNOWN. */
enum class Permission(@StringRes val labelRes: Int) {
    ALLOWED(R.string.perm_allowed), NOT_ALLOWED(R.string.perm_not_allowed), UNKNOWN(R.string.label_unknown)
}

enum class BillingPeriod(@StringRes val labelRes: Int) {
    ONE_TIME(R.string.bill_one_time), MONTHLY(R.string.bill_monthly), YEARLY(R.string.bill_yearly), UNKNOWN(R.string.label_unknown)
}

enum class PhysicalCategory(val key: String, @StringRes val labelRes: Int) {
    SMARTPHONES("smartphones", R.string.cat_smartphones),
    COMPUTER_HARDWARE("computer_hardware", R.string.cat_computer_hardware),
    ELECTRONICS("electronics", R.string.cat_electronics),
    GAMING_ACCESSORIES("gaming_accessories", R.string.cat_gaming_accessories),
    HOME_APPLIANCES("home_appliances", R.string.cat_home_appliances),
    FURNITURE("furniture", R.string.cat_furniture),
    CLOTHING("clothing", R.string.cat_clothing),
    AUTOMOTIVE_ACCESSORIES("automotive_accessories", R.string.cat_automotive_accessories),
    SPARE_PARTS("spare_parts", R.string.cat_spare_parts),
    TOOLS("tools", R.string.cat_tools),
    BABY("baby", R.string.cat_baby),
    KITCHEN("kitchen", R.string.cat_kitchen),
    BEAUTY("beauty", R.string.cat_beauty),
    SPORTS("sports", R.string.cat_sports),
    INDUSTRIAL("industrial", R.string.cat_industrial),
    AGRICULTURAL("agricultural", R.string.cat_agricultural),
    OTHER("other_physical", R.string.cat_other_physical)
}

enum class DigitalCategory(val key: String, @StringRes val labelRes: Int) {
    SOFTWARE("software", R.string.cat_software),
    MOBILE_APPS("mobile_apps", R.string.cat_mobile_apps),
    SAAS("saas", R.string.cat_saas),
    WORDPRESS("wordpress", R.string.cat_wordpress),
    SHOPIFY_THEMES("shopify_themes", R.string.cat_shopify_themes),
    WEBSITE_TEMPLATES("website_templates", R.string.cat_website_templates),
    HTML_TEMPLATES("html_templates", R.string.cat_html_templates),
    UI_UX_ASSETS("ui_ux_assets", R.string.cat_ui_ux_assets),
    GRAPHIC_RESOURCES("graphic_resources", R.string.cat_graphic_resources),
    FONTS_ICONS("fonts_icons", R.string.cat_fonts_icons),
    EBOOKS("ebooks", R.string.cat_ebooks),
    ONLINE_COURSES("online_courses", R.string.cat_online_courses),
    PROGRAMMING_COURSES("programming_courses", R.string.cat_programming_courses),
    MODELS_3D("models_3d", R.string.cat_models_3d),
    GAME_ASSETS("game_assets", R.string.cat_game_assets),
    UNITY_UNREAL("unity_unreal_assets", R.string.cat_unity_unreal_assets),
    AUDIO_VIDEO("audio_video_assets", R.string.cat_audio_video_assets),
    AI_TOOLS("ai_tools", R.string.cat_ai_tools),
    HOSTING_DOMAINS("hosting_domains", R.string.cat_hosting_domains),
    MARKETING_SERVICES("digital_marketing", R.string.cat_digital_marketing),
    OTHER("other_digital", R.string.cat_other_digital)
}

data class CategoryOption(val key: String, @StringRes val labelRes: Int)

object Categories {
    fun options(kind: ProductKind): List<CategoryOption> = when (kind) {
        ProductKind.PHYSICAL -> PhysicalCategory.entries.map { CategoryOption(it.key, it.labelRes) }
        ProductKind.DIGITAL -> DigitalCategory.entries.map { CategoryOption(it.key, it.labelRes) }
    }
    fun labelRes(kind: ProductKind, key: String): Int? = options(kind).firstOrNull { it.key == key }?.labelRes
}

/** نتيجة مراجعة بشرية للموقع: هل بياناته حقيقية وهل تسمح شروطه بالجمع الآلي؟ */
enum class SiteReview(@StringRes val labelRes: Int, val blocksCollection: Boolean = false) {
    REAL_DATA(R.string.review_real), REAL_UNMATCHED(R.string.review_real_unmatched),
    TERMS_FORBID(R.string.review_terms, true), CLOSED(R.string.review_closed, true),
    NO_LISTINGS(R.string.review_no_listings), SUSPICIOUS(R.string.review_suspicious),
    REPLACED(R.string.review_replaced, true), API_ONLY(R.string.review_api_only, true),
    /** أداة بحث بلا واجهة رسمية متاحة: تُفتح يدوياً فقط. */
    MANUAL_TOOL(R.string.review_manual_tool, true),
    UNREACHABLE(R.string.review_unreachable), NOT_REVIEWED(R.string.review_none)
}
