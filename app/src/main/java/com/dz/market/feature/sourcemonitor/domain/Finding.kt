package com.dz.market.feature.sourcemonitor.domain

import androidx.annotation.StringRes
import com.dz.market.R
import com.dz.market.domain.util.Bidi

/**
 * نص كل تغيير يرصده المراقب وكل تنبيه. نحفظ في القاعدة الرمز والقيم فقط، ويُترجم عند العرض بلغة التطبيق الحالية.
 * الرسائل العربية القديمة المحفوظة قبل هذا تُعرض كما هي.
 */
enum class Finding(@StringRes val res: Int) {
    BLOCKED(R.string.find_blocked),
    HTTP(R.string.find_http),
    REDIRECT(R.string.find_redirect),
    ROBOTS_CHANGED(R.string.find_robots_changed),
    SELECTOR_BROKEN(R.string.find_selector_broken),
    SELECTOR_DROP(R.string.find_selector_drop),
    SELECTOR_FORMAT(R.string.find_selector_format),
    EXTRACT_NONE(R.string.find_extract_none),
    EXTRACT_DROP(R.string.find_extract_drop),
    METHOD(R.string.find_method),
    LAYOUT_BIG(R.string.find_layout_big),
    LAYOUT_SMALL(R.string.find_layout_small),
    CLASSES(R.string.find_classes),
    PLATFORM(R.string.find_platform),
    SCRIPTS(R.string.find_scripts),
    SCHEMA(R.string.find_schema),
    SHRUNK(R.string.find_shrunk),
    TERMS(R.string.find_terms),
    ROBOTS(R.string.find_robots),
    LOAD_FAILED(R.string.find_load_failed),
    MISMATCH(R.string.find_mismatch),
    SUSPECT(R.string.find_suspect),
    GOODS(R.string.find_goods),
    GOODS_MIX(R.string.find_goods_mix),
    HEADING(R.string.find_heading),
    ALERT_TARGET(R.string.alert_target),
    ALERT_DOWN(R.string.alert_down),
    ALERT_UP(R.string.alert_up),
    ALERT_PRICE_BODY(R.string.alert_price_body),
    ALERT_NEW(R.string.alert_new),
    ALERT_NEW_BODY(R.string.alert_new_body),
    ALERT_SOURCE(R.string.alert_source);

    fun text(vararg args: Any?): String = (listOf("@$name") + args.map { (it ?: "—").toString().replace(SEP, ' ') }).joinToString(SEP.toString())

    companion object {
        private const val SEP = '\u001F'

        fun render(stored: String, string: (Int, Array<String>) -> String): String {
            val parts = stored.split(SEP)
            val f = entries.firstOrNull { "@${it.name}" == parts[0] } ?: return stored
            return string(f.res, parts.drop(1).map(Bidi::auto).toTypedArray())
        }
    }
}
