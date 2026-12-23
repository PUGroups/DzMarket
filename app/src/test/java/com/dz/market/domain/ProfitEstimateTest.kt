package com.dz.market.domain

import com.dz.market.domain.util.ProfitEstimate
import org.junit.Assert.*
import org.junit.Test

class ProfitEstimateTest {
    @Test fun profitAndMargin() {
        assertEquals(25_000L, ProfitEstimate.profitMinor(100_000, 70_000, 5_000))
        assertEquals(25.0, ProfitEstimate.marginPercent(100_000, 70_000, 5_000)!!, 1e-9)
    }
    @Test fun shippingOptional() = assertEquals(30_000L, ProfitEstimate.profitMinor(100_000, 70_000, null))
    @Test fun missingSupplier_isNull() = assertNull(ProfitEstimate.marginPercent(100_000, null, 0))
    @Test fun zeroSelling_isNull() = assertNull(ProfitEstimate.marginPercent(0, 10, 0))
}
