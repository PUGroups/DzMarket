package com.dz.market.domain.util

/** تقدير سريع فقط؛ الحاسبة الكاملة (إعلانات، مرتجعات، رسوم) في ProfitCalculator. */
object ProfitEstimate {
    fun profitMinor(selling: Long?, supplier: Long?, shipping: Long?): Long? =
        if (selling == null || supplier == null) null else selling - supplier - (shipping ?: 0L)

    fun marginPercent(selling: Long?, supplier: Long?, shipping: Long?): Double? {
        val profit = profitMinor(selling, supplier, shipping) ?: return null
        if (selling == null || selling <= 0L) return null
        return profit * 100.0 / selling
    }
}
