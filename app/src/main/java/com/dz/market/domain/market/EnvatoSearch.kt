package com.dz.market.domain.market

import com.dz.market.domain.extraction.ExtractedListing
import com.dz.market.domain.model.Availability
import kotlinx.serialization.json.*

/** قراءة نتيجة Envato Market API: GET /v1/discovery/search/search/item. الأسعار price_cents بالدولار. */
object EnvatoSearch {
    const val URL = "https://api.envato.com/v1/discovery/search/search/item"

    fun parse(body: String): List<ExtractedListing> {
        val root = runCatching { Json.parseToJsonElement(body) }.getOrNull() as? JsonObject ?: return emptyList()
        val list = root.values.filterIsInstance<JsonArray>().firstOrNull { a -> (a.firstOrNull() as? JsonObject)?.containsKey("url") == true } ?: return emptyList()
        return list.mapNotNull { e ->
            val o = e as? JsonObject ?: return@mapNotNull null
            fun str(k: String) = (o[k] as? JsonPrimitive)?.contentOrNull?.trim()?.ifEmpty { null }
            val url = str("url")?.takeIf { it.startsWith("https://") } ?: return@mapNotNull null
            ExtractedListing(
                title = str("name") ?: return@mapNotNull null, url = url,
                priceMinor = (o["price_cents"] as? JsonPrimitive)?.longOrNull, currency = "USD",
                imageUrl = null, brand = null, seller = str("author_username"), availability = Availability.IN_STOCK
            )
        }
    }
}
