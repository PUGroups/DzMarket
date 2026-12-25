package com.dz.market.domain.extraction

import com.dz.market.domain.model.Availability
import com.dz.market.domain.util.PriceText
import kotlinx.serialization.json.*
import org.jsoup.Jsoup
import java.net.URI

/**
 * قائمة منتجات من واجهة JSON عامة ينشرها الموقع نفسه. المسارات بنقاط: "variants.0.price".
 * list = مسار المصفوفة ("$" إن كانت هي الجذر). link رابط أو مسار، أو قالب مثل "/products/{handle}".
 */
data class JsonItemRules(val list: String, val title: String, val price: String, val image: String? = null, val link: String? = null) : ItemRules

object JsonListingExtractor {
    fun extract(body: String, pageUrl: String, r: JsonItemRules): List<ExtractedListing> {
        val root = Json.parseToJsonElement(body)
        val items = at(root, r.list) as? JsonArray ?: return emptyList()
        return items.mapNotNull { e ->
            // الأسماء قد تصل بترميز HTML (&#8211;)
            val title = text(at(e, r.title))?.let { Jsoup.parse(it).text().trim() }?.ifBlank { null } ?: return@mapNotNull null
            val holder = at(e, r.price.substringBeforeLast('.', "$")) as? JsonObject
            val raw = text(at(e, r.price))
            // واجهة WooCommerce ترسل السعر بأصغر وحدة مع عدد خاناتها
            val unit = text(holder?.get("currency_minor_unit"))?.toIntOrNull()?.takeIf { it in 0..4 }
            val minor = if (unit != null) raw?.toLongOrNull()?.let { v -> scale(v, unit) } else raw?.let(PriceText::parseMachine)
            ExtractedListing(
                title = title.take(300), url = link(e, r.link)?.let { abs(pageUrl, it) } ?: pageUrl,
                priceMinor = minor, currency = text(holder?.get("currency_code"))?.uppercase()?.takeIf { it.length == 3 } ?: "DZD",
                imageUrl = r.image?.let { imageOf(at(e, it)) }?.let { abs(pageUrl, it) },
                brand = null, seller = null, availability = Availability.UNKNOWN
            )
        }.distinctBy { it.url + "|" + it.title }
    }

    private fun scale(v: Long, unit: Int): Long { var x = v; var u = unit; while (u < 2) { x *= 10; u++ }; while (u > 2) { x /= 10; u-- }; return x }

    private fun at(e: JsonElement, path: String): JsonElement? {
        var x: JsonElement? = e
        for (p in path.trim().removePrefix("$").split('.').filter { it.isNotEmpty() }) x = when (x) {
            is JsonObject -> x[p]
            is JsonArray -> p.toIntOrNull()?.let { x.let { a -> (a as JsonArray).getOrNull(it) } }
            else -> null
        }
        return x
    }

    private fun text(e: JsonElement?): String? = (e as? JsonPrimitive)?.contentOrNull

    private fun imageOf(e: JsonElement?): String? = when (e) {
        is JsonPrimitive -> e.contentOrNull?.ifBlank { null }
        is JsonArray -> e.firstNotNullOfOrNull { imageOf(it) }
        is JsonObject -> imageOf(e["src"] ?: e["url"])
        else -> null
    }

    private val hole = Regex("\\{([^}]+)\\}")
    private fun link(e: JsonElement, rule: String?): String? {
        if (rule.isNullOrBlank()) return null
        if ('{' !in rule) return text(at(e, rule))?.ifBlank { null }
        var ok = true
        val s = hole.replace(rule) { m -> text(at(e, m.groupValues[1])) ?: "".also { ok = false } }
        return s.takeIf { ok }
    }

    private fun abs(base: String, u: String): String = runCatching { URI(base).resolve(u).toString() }.getOrDefault(u)
}
