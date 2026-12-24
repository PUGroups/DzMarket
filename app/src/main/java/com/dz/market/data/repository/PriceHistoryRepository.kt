package com.dz.market.data.repository

import com.dz.market.core.database.PriceHistoryDao
import com.dz.market.core.database.entity.PriceHistoryEntity
import com.dz.market.domain.model.*
import com.dz.market.domain.util.PriceMath
import javax.inject.Inject

class PriceHistoryRepository @Inject constructor(private val dao: PriceHistoryDao) {
    /**
     * يضيف سجلاً جديداً دائماً، ولا يعدّل أو يحذف أي سجل سابق.
     * "السعر السابق" هو آخر سعر مسجّل لنفس المصدر وبنفس العملة قبل تاريخ هذا السجل (يدعم الاستيراد بتواريخ قديمة).
     */
    suspend fun record(
        productId: String, priceMinor: Long, currency: String = "DZD", sourceId: String? = null,
        seller: String? = null, availability: Availability = Availability.UNKNOWN,
        originalUrl: String? = null, origin: DataOrigin = DataOrigin.MANUAL,
        at: Long = System.currentTimeMillis()
    ): PriceHistoryEntity {
        val previous = dao.latestAtOrBefore(productId, currency, sourceId, at)?.priceMinor
        val row = PriceHistoryEntity(
            productId = productId, sourceId = sourceId, priceMinor = priceMinor, currency = currency,
            recordedAt = at, seller = seller, availability = availability, originalUrl = originalUrl,
            previousPriceMinor = previous, changePercent = PriceMath.percentChange(previous, priceMinor),
            verification = origin
        )
        return row.copy(id = dao.insert(row))
    }
}
