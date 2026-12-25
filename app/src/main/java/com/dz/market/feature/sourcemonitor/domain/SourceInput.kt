package com.dz.market.feature.sourcemonitor.domain

import com.dz.market.domain.extraction.ItemRules
import com.dz.market.domain.extraction.JsonItemRules
import com.dz.market.domain.extraction.SelectorItemRules
import org.jsoup.select.QueryParser
import java.net.URI

/** AUTO: صفحة عادية. JS: عبر المتصفح الخفي. JSON: واجهة عامة ينشرها الموقع. */
enum class FetchMethod { AUTO, JS, JSON }

/** كل ما يحدده المستخدم لمصدر: الرابط وطريقة الجلب وأماكن الاسم والسعر والصورة. يُحفظ في selector_rules بلا تغيير في القاعدة. */
data class SourceInput(
    val name: String = "", val url: String = "", val method: FetchMethod = FetchMethod.AUTO, val wait: String = "",
    val item: String = "", val title: String = "", val price: String = "", val image: String = "", val link: String = "",
    val intervalHours: Int = 12, val enabled: Boolean = true
) {
    private val fields get() = listOf("title" to title, "price" to price, "image" to image, "link" to link)

    val urlOk: Boolean get() = runCatching { URI(url.trim()).let { it.scheme in setOf("http", "https") && !it.host.isNullOrBlank() } }.getOrDefault(false)
    /** حقول بلا حاوية لا معنى لها. */
    val missingItem: Boolean get() = item.isBlank() && (method == FetchMethod.JSON || fields.any { it.second.isNotBlank() })
    val missingJson: Boolean get() = method == FetchMethod.JSON && (title.isBlank() || price.isBlank())
    fun badSelector(rule: String): Boolean = method != FetchMethod.JSON && rule.substringBeforeLast('@').isNotBlank() &&
        runCatching { QueryParser.parse(rule.substringBeforeLast('@').trim()) }.isFailure
    val valid: Boolean get() = name.isNotBlank() && urlOk && !missingItem && !missingJson && (fields.map { it.second } + item + (if (method == FetchMethod.JS) wait else "")).none(::badSelector)

    fun itemRules(): ItemRules? = when {
        item.isBlank() -> null
        method == FetchMethod.JSON -> JsonItemRules(item.trim(), title.trim(), price.trim(), image.trim().ifEmpty { null }, link.trim().ifEmpty { null })
        else -> SelectorItemRules(item.trim(), title, price, image, link)
    }

    fun rules(): List<SelectorRule> {
        if (item.isBlank()) return emptyList()
        if (method == FetchMethod.JSON) return listOf(SelectorRule(JSON, item.trim())) + fields.filter { it.second.isNotBlank() }.map { (k, v) -> SelectorRule("$JSON.$k", v.trim()) }
        return listOf(SelectorRule(ITEM, item.trim())) + fields.filter { it.second.isNotBlank() }.map { (k, v) ->
            SelectorRule("$ITEM.$k", v.substringBeforeLast('@').trim(), v.substringAfterLast('@', "").trim().ifEmpty { null },
                when (k) { "price" -> ValueType.PRICE; "image" -> ValueType.IMAGE; "link" -> ValueType.URL; else -> ValueType.TEXT })
        }
    }

    /** يملأ حقول المنصات المعروفة: واجهتها العامة نفسها في كل المتاجر. */
    fun shopify(): SourceInput = copy(
        method = FetchMethod.JSON, url = origin() + (Regex("/collections/[^/?#]+").find(url)?.value ?: "") + "/products.json?limit=100",
        item = "products", title = "title", price = "variants.0.price", image = "images", link = "/products/{handle}")
    fun wooCommerce(): SourceInput = copy(
        method = FetchMethod.JSON, url = origin() + "/wp-json/wc/store/v1/products?per_page=50",
        item = "$", title = "name", price = "prices.price", image = "images", link = "permalink")
    private fun origin() = URI(url.trim()).let { "${it.scheme}://${it.rawAuthority}" }

    companion object {
        private const val ITEM = "item"
        private const val JSON = "json"
        fun isJson(rules: List<SelectorRule>) = rules.any { it.name == JSON }

        fun of(name: String, url: String, renderJs: Boolean, wait: String?, intervalHours: Int, enabled: Boolean, rules: List<SelectorRule>): SourceInput {
            val json = isJson(rules); val root = if (json) JSON else ITEM
            fun v(n: String) = rules.firstOrNull { it.name == n }?.let { it.css + (it.attr?.let { a -> "@$a" } ?: "") }.orEmpty()
            return SourceInput(name, url, if (json) FetchMethod.JSON else if (renderJs) FetchMethod.JS else FetchMethod.AUTO, wait.orEmpty(),
                v(root), v("$root.title"), v("$root.price"), v("$root.image"), v("$root.link"), intervalHours, enabled)
        }
    }
}
