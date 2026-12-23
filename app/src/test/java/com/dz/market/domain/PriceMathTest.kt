package com.dz.market.domain

import com.dz.market.domain.util.PriceMath
import org.junit.Assert.*
import org.junit.Test

class PriceMathTest {
    @Test fun increase() = assertEquals(10.0, PriceMath.percentChange(100_000, 110_000)!!, 1e-9)
    @Test fun decrease() = assertEquals(-25.0, PriceMath.percentChange(200_000, 150_000)!!, 1e-9)
    @Test fun noPrevious_isNull() = assertNull(PriceMath.percentChange(null, 5_000))
    @Test fun zeroPrevious_isNull() = assertNull(PriceMath.percentChange(0, 5_000))
}
