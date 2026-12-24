package com.dz.market.feature.products

import androidx.annotation.StringRes
import com.dz.market.R
import com.dz.market.core.database.entity.ProductEntity
import com.dz.market.domain.util.ProfitEstimate

enum class ProductSort(@StringRes val labelRes: Int) {
    NEWEST(R.string.sort_newest), NAME(R.string.sort_name), PRICE_ASC(R.string.sort_price_asc),
    PRICE_DESC(R.string.sort_price_desc), MARGIN_DESC(R.string.sort_margin)
}

object ProductFilter {
    /** [comparablePrice] يوحّد العملة قبل الفرز بالسعر؛ null (سعر صرف ناقص) يذهب لآخر القائمة. */
    fun apply(
        items: List<ProductEntity>, query: String, categoryKey: String?, sort: ProductSort,
        comparablePrice: (ProductEntity) -> Long? = { it.sellingPriceMinor }
    ): List<ProductEntity> {
        val q = query.trim().lowercase()
        val filtered = items.filter { p ->
            (categoryKey == null || p.categoryKey == categoryKey) &&
                (q.isEmpty() || listOfNotNull(p.name, p.brand, p.model).any { it.lowercase().contains(q) })
        }
        return when (sort) {
            ProductSort.NEWEST -> filtered.sortedByDescending { it.createdAt }
            ProductSort.NAME -> filtered.sortedBy { it.name.lowercase() }
            ProductSort.PRICE_ASC -> filtered.sortedWith(compareBy(nullsLast<Long>()) { p: ProductEntity -> comparablePrice(p) })
            ProductSort.PRICE_DESC -> filtered.sortedWith(compareByDescending<ProductEntity> { comparablePrice(it) })
            ProductSort.MARGIN_DESC -> filtered.sortedWith(compareByDescending<ProductEntity> {
                ProfitEstimate.marginPercent(it.sellingPriceMinor, it.supplierPriceMinor, it.shippingMinor)
            })
        }
    }
}
