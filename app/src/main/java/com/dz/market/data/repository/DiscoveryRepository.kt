package com.dz.market.data.repository

import com.dz.market.core.database.DiscoveryDao
import com.dz.market.core.database.entity.DiscoveredListingEntity
import com.dz.market.core.database.entity.DiscoveredPriceEntity
import com.dz.market.domain.extraction.ExtractedListing
import com.dz.market.domain.util.PriceMath
import com.dz.market.feature.sourcemonitor.domain.StructureFingerprinter
import javax.inject.Inject

class DiscoveryRepository @Inject constructor(private val dao: DiscoveryDao) {

    /** يحفظ المنتجات المكتشفة. السعر الجديد يُضاف لجدول الأسعار (إضافة فقط) ولا يُحذف القديم. */
    suspend fun record(sourceId: String, marketplaceId: String?, items: List<ExtractedListing>, now: Long = System.currentTimeMillis()): Int {
        for (item in items) {
            val key = StructureFingerprinter.sha("$sourceId|${item.url}|${item.title.lowercase()}")
            val old = dao.findByKey(key)
            if (old == null) {
                val id = dao.insert(
                    DiscoveredListingEntity(
                        dedupKey = key, sourceId = sourceId, marketplaceId = marketplaceId, title = item.title, url = item.url,
                        priceMinor = item.priceMinor, currency = item.currency, imageUrl = item.imageUrl, brand = item.brand,
                        seller = item.seller, availability = item.availability, firstSeenAt = now, lastSeenAt = now,
                        previousPriceMinor = null, changePercent = null
                    )
                )
                item.priceMinor?.let { dao.insertPrice(DiscoveredPriceEntity(listingId = id, priceMinor = it, currency = item.currency, observedAt = now)) }
            } else {
                val newPrice = item.priceMinor
                val sameCurrency = item.currency == old.currency
                val changed = newPrice != null && (newPrice != old.priceMinor || !sameCurrency)
                dao.update(
                    old.copy(
                        title = item.title, imageUrl = item.imageUrl ?: old.imageUrl, lastSeenAt = now,
                        priceMinor = newPrice ?: old.priceMinor, currency = if (newPrice != null) item.currency else old.currency,
                        availability = item.availability,
                        previousPriceMinor = if (changed) old.priceMinor.takeIf { sameCurrency } else old.previousPriceMinor,
                        changePercent = if (changed) PriceMath.percentChange(old.priceMinor.takeIf { sameCurrency }, newPrice!!) else old.changePercent
                    )
                )
                if (changed) dao.insertPrice(DiscoveredPriceEntity(listingId = old.id, priceMinor = newPrice!!, currency = item.currency, observedAt = now))
            }
        }
        return items.size
    }
}
