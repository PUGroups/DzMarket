package com.dz.market.data.repository

import com.dz.market.core.database.DiscoveryDao
import com.dz.market.core.database.entity.DiscoveredListingEntity
import com.dz.market.core.database.entity.DiscoveredPriceEntity
import com.dz.market.domain.extraction.ExtractedListing
import com.dz.market.domain.quality.ListingQuality
import com.dz.market.domain.quality.PriceSanity
import com.dz.market.domain.util.PriceMath
import com.dz.market.feature.sourcemonitor.domain.StructureFingerprinter
import javax.inject.Inject

class DiscoveryRepository @Inject constructor(private val dao: DiscoveryDao) {

    fun keyOf(sourceId: String, item: ExtractedListing): String =
        StructureFingerprinter.sha("$sourceId|${item.url}|${item.title.lowercase()}")

    /**
     * يحفظ المنتجات المكتشفة ويعيد حكم الجودة لكل منها. السعر غير الموثوق (وهمي، غامض، قفزة مفاجئة)
     * لا يدخل جدول الأسعار أبداً؛ يُحفظ الإعلان بلا سعر جديد مع سبب ذلك.
     */
    suspend fun record(
        sourceId: String, marketplaceId: String?, items: List<ExtractedListing>, now: Long = System.currentTimeMillis(),
        onNew: (DiscoveredListingEntity) -> Unit = {},
        /** سعر جديد موثوق لإعلان مربوط بمنتج المستخدم: (الإعلان قبل التحديث، السعر الجديد، العملة). */
        onLinkedPrice: suspend (DiscoveredListingEntity, Long, String) -> Unit = { _, _, _ -> }
    ): Map<ExtractedListing, ListingQuality> {
        val result = LinkedHashMap<ExtractedListing, ListingQuality>()
        for (item in items) {
            val key = keyOf(sourceId, item)
            val old = dao.findByKey(key)
            val sameCurrency = old == null || old.currency == item.currency
            var quality = PriceSanity.check(item.priceMinor, item.currency, old?.priceMinor.takeIf { sameCurrency })
            // القفزة الكبيرة تُقبل فقط إذا تكررت في فحص ثانٍ
            if (quality == ListingQuality.SUSPICIOUS_CHANGE && old?.quality == ListingQuality.SUSPICIOUS_CHANGE) quality = ListingQuality.PLAUSIBLE
            result[item] = quality
            val price = item.priceMinor?.takeIf { quality.trusted }
            if (old == null) {
                val row = DiscoveredListingEntity(
                        dedupKey = key, sourceId = sourceId, marketplaceId = marketplaceId, title = item.title, url = item.url,
                        priceMinor = price, currency = item.currency, imageUrl = item.imageUrl, brand = item.brand,
                        seller = item.seller, availability = item.availability, firstSeenAt = now, lastSeenAt = now,
                        previousPriceMinor = null, changePercent = null, quality = quality
                    )
                val id = dao.insert(row)
                onNew(row)
                price?.let { dao.insertPrice(DiscoveredPriceEntity(listingId = id, priceMinor = it, currency = item.currency, observedAt = now)) }
            } else {
                val changed = price != null && (price != old.priceMinor || !sameCurrency)
                dao.update(
                    old.copy(
                        title = item.title, imageUrl = item.imageUrl ?: old.imageUrl, lastSeenAt = now,
                        priceMinor = price ?: old.priceMinor, currency = if (price != null) item.currency else old.currency,
                        availability = item.availability,
                        previousPriceMinor = if (changed) old.priceMinor.takeIf { sameCurrency } else old.previousPriceMinor,
                        changePercent = if (changed) PriceMath.percentChange(old.priceMinor.takeIf { sameCurrency }, price!!) else old.changePercent,
                        // السعر نفسه الذي تأكد سابقاً يبقى مؤكداً
                        quality = if (!changed && quality == ListingQuality.PLAUSIBLE && old.quality == ListingQuality.CONFIRMED) ListingQuality.CONFIRMED else quality
                    )
                )
                if (changed) dao.insertPrice(DiscoveredPriceEntity(listingId = old.id, priceMinor = price!!, currency = item.currency, observedAt = now))
                if (changed && old.productId != null) onLinkedPrice(old, price!!, item.currency)
            }
        }
        return result
    }

    suspend fun setQuality(sourceId: String, item: ExtractedListing, quality: ListingQuality) = dao.setQuality(keyOf(sourceId, item), quality)
}
