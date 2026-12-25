package com.dz.market.domain

import com.dz.market.domain.calculator.RateGap
import org.junit.Assert.*
import org.junit.Test

class RateGapTest {
    @Test fun squareAgainstBank() {
        assertEquals(85.33, RateGap.percent(2_780_000, 1_500_000)!!, 0.01)
        assertNull(RateGap.percent(2_780_000, null)); assertNull(RateGap.percent(null, 1_500_000))
    }
}
