package com.dz.market.domain

import com.dz.market.domain.util.*
import org.junit.Assert.*
import org.junit.Test

class PriceStatsTest {
    private fun pts(vararg p: Long) = p.mapIndexed { i, v -> PricePoint(i * 1000L, v) }

    @Test fun empty_isNull() = assertNull(PriceStatsCalculator.compute(emptyList()))

    @Test fun basicStats() {
        val s = PriceStatsCalculator.compute(pts(10_000, 10_000, 10_000, 10_000, 10_000, 10_000, 10_000, 50_000))!!
        assertEquals(8, s.count)
        assertEquals(10_000L, s.min.priceMinor)
        assertEquals(50_000L, s.max.priceMinor)
        assertEquals(15_000L, s.avgMinor)
        assertEquals(400.0, s.changePercent!!, 1e-9)
    }

    @Test fun jumpDetected() {
        val s = PriceStatsCalculator.compute(pts(10_000, 10_000, 10_000, 10_000, 10_000, 10_000, 10_000, 50_000))!!
        assertEquals(1, s.anomalies.size)
        assertEquals(AnomalyReason.JUMP, s.anomalies[0].reason)
        assertEquals(7, s.anomalies[0].index)
    }

    @Test fun stableSeries_noAnomalies() =
        assertTrue(PriceStatsCalculator.compute(pts(10_000, 10_100, 10_050, 10_200, 10_150))!!.anomalies.isEmpty())

    @Test fun singlePoint() {
        val s = PriceStatsCalculator.compute(pts(5_000))!!
        assertEquals(5_000L, s.avgMinor); assertEquals(0.0, s.changePercent!!, 1e-9)
    }

    @Test fun unsortedInputIsSorted() {
        val s = PriceStatsCalculator.compute(listOf(PricePoint(2000, 20_000), PricePoint(1000, 10_000)))!!
        assertEquals(10_000L, s.first.priceMinor); assertEquals(20_000L, s.last.priceMinor)
    }
}
