package com.dz.market.feature

import com.dz.market.core.database.entity.ProductEntity
import com.dz.market.domain.model.ProductKind
import com.dz.market.feature.products.ProductFilter
import com.dz.market.feature.products.ProductSort
import org.junit.Assert.*
import org.junit.Test

class ProductFilterTest {
    private fun p(name: String, cat: String, price: Long?, brand: String? = null, supplier: Long? = null, at: Long = 0) =
        ProductEntity(id = name, kind = ProductKind.PHYSICAL, name = name, categoryKey = cat, brand = brand,
            sellingPriceMinor = price, supplierPriceMinor = supplier, createdAt = at)

    private val items = listOf(
        p("Galaxy A15", "smartphones", 3_000_000, "Samsung", 2_500_000, at = 1),
        p("Redmi 13", "smartphones", 2_500_000, "Xiaomi", 1_500_000, at = 2),
        p("Blender", "kitchen", null, at = 3),
    )

    @Test fun queryMatchesBrandCaseInsensitive() =
        assertEquals(listOf("Galaxy A15"), ProductFilter.apply(items, "samSUNG", null, ProductSort.NAME).map { it.name })

    @Test fun categoryFilter() =
        assertEquals(2, ProductFilter.apply(items, "", "smartphones", ProductSort.NAME).size)

    @Test fun priceAscNullsLast() =
        assertEquals(listOf("Redmi 13", "Galaxy A15", "Blender"), ProductFilter.apply(items, "", null, ProductSort.PRICE_ASC).map { it.name })

    @Test fun priceDescNullsLast() =
        assertEquals(listOf("Galaxy A15", "Redmi 13", "Blender"), ProductFilter.apply(items, "", null, ProductSort.PRICE_DESC).map { it.name })

    @Test fun marginDesc() =
        assertEquals("Redmi 13", ProductFilter.apply(items, "", null, ProductSort.MARGIN_DESC).first().name)

    @Test fun newestFirst() =
        assertEquals("Blender", ProductFilter.apply(items, "", null, ProductSort.NEWEST).first().name)
}
