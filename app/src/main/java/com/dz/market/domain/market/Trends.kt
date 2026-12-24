package com.dz.market.domain.market

import com.dz.market.domain.quality.GoodsClassifier

data class SeenListing(val id: Long, val title: String, val firstSeenAt: Long, val changePercent: Double?, val lastSeenAt: Long)
data class CategoryTrend(val categoryKey: String, val recent: Int, val before: Int)
data class TrendReport(val enoughHistory: Boolean, val categories: List<CategoryTrend>, val drops: List<SeenListing>)

/** الرائج = فئات تظهر فيها إعلانات جديدة أسرع من الأسبوع السابق، من بيانات التطبيق نفسه. لا يقيس المبيعات. */
object TrendCalculator {
    private const val WEEK = 7L * 24 * 3600 * 1000

    fun compute(items: List<SeenListing>, now: Long): TrendReport {
        val oldest = items.minOfOrNull { it.firstSeenAt }
        // أول استيراد يجعل كل شيء "جديداً": نحتاج أسبوعاً سابقاً كاملاً للمقارنة
        val enough = oldest != null && now - oldest >= 2 * WEEK
        val byCat = items.filter { it.firstSeenAt > now - 2 * WEEK }.groupBy { GoodsClassifier.classify(it.title) } - GoodsClassifier.UNKNOWN
        val cats = if (!enough) emptyList() else byCat.map { (k, v) ->
            val recent = v.count { it.firstSeenAt > now - WEEK }
            CategoryTrend(k, recent, v.size - recent)
        }.filter { it.recent >= 3 && it.recent > it.before }.sortedByDescending { it.recent - it.before }
        val drops = items.filter { (it.changePercent ?: 0.0) <= -5 && it.lastSeenAt > now - 2 * WEEK }.sortedBy { it.changePercent }.take(20)
        return TrendReport(enough, cats, drops)
    }
}

enum class PriceAlert { TARGET_REACHED, PRICE_DOWN, PRICE_UP }

object AlertRules {
    fun evaluate(previousMinor: Long?, newMinor: Long, targetMinor: Long?, thresholdPercent: Int): PriceAlert? {
        if (targetMinor != null && newMinor <= targetMinor && (previousMinor == null || previousMinor > targetMinor)) return PriceAlert.TARGET_REACHED
        if (previousMinor == null || previousMinor <= 0) return null
        val change = (newMinor - previousMinor) * 100.0 / previousMinor
        return when { change <= -thresholdPercent -> PriceAlert.PRICE_DOWN; change >= thresholdPercent -> PriceAlert.PRICE_UP; else -> null }
    }
}
