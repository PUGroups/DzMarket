package com.dz.market.domain.util

import kotlin.math.abs

data class PricePoint(val timeMs: Long, val priceMinor: Long)
enum class AnomalyReason { JUMP, OUTLIER }
data class Anomaly(val index: Int, val point: PricePoint, val reason: AnomalyReason, val changePercent: Double?)

data class PriceStats(
    val count: Int,
    val min: PricePoint,
    val max: PricePoint,
    val avgMinor: Long,
    val first: PricePoint,
    val last: PricePoint,
    val changePercent: Double?,
    val anomalies: List<Anomaly>
)

object PriceStatsCalculator {
    /** points مرتبة زمنياً. JUMP: تغيّر مفاجئ عن السعر السابق. OUTLIER: بعيد عن الوسيط (MAD) عند 8 نقاط فأكثر. */
    fun compute(points: List<PricePoint>, jumpThresholdPercent: Double = 20.0): PriceStats? {
        if (points.isEmpty()) return null
        val s = points.sortedBy { it.timeMs }
        val found = linkedMapOf<Int, Anomaly>()
        for (i in 1 until s.size) {
            val ch = PriceMath.percentChange(s[i - 1].priceMinor, s[i].priceMinor)
            if (ch != null && abs(ch) >= jumpThresholdPercent) found[i] = Anomaly(i, s[i], AnomalyReason.JUMP, ch)
        }
        if (s.size >= 8) {
            val prices = s.map { it.priceMinor.toDouble() }
            val med = median(prices)
            val mad = median(prices.map { abs(it - med) })
            if (mad > 0) for (i in s.indices) {
                val z = 0.6745 * (prices[i] - med) / mad
                if (abs(z) > 3.5 && i !in found)
                    found[i] = Anomaly(i, s[i], AnomalyReason.OUTLIER, PriceMath.percentChange(med.toLong(), s[i].priceMinor))
            }
        }
        return PriceStats(
            count = s.size, min = s.minBy { it.priceMinor }, max = s.maxBy { it.priceMinor },
            avgMinor = s.sumOf { it.priceMinor } / s.size, first = s.first(), last = s.last(),
            changePercent = PriceMath.percentChange(s.first().priceMinor, s.last().priceMinor),
            anomalies = found.values.sortedBy { it.index }
        )
    }

    private fun median(v: List<Double>): Double {
        val s = v.sorted(); val n = s.size
        return if (n % 2 == 1) s[n / 2] else (s[n / 2 - 1] + s[n / 2]) / 2.0
    }
}
