package com.dz.market.domain.market

import com.dz.market.domain.model.Availability
import com.dz.market.domain.model.CompetitionLevel
import com.dz.market.domain.quality.TextNorm

/** إعلان منافس بعد توحيد العملة. priceMinor = null: بلا سعر أو بلا سعر صرف. */
data class CompetitorItem(
    val title: String, val priceMinor: Long?, val seller: String?, val site: String?,
    val availability: Availability = Availability.UNKNOWN, val seenAt: Long = 0
)

object TitleMatch {
    fun words(s: String): List<String> = TextNorm.normalize(s).split(' ').filter { it.length >= 2 || it.any(Char::isDigit) }.distinct()

    /** 60% من الكلمات على الأقل، وكل كلمة فيها رقم يجب أن تطابق (A15 ليس A25، و128 ليس 256). */
    fun matches(query: String, title: String): Boolean {
        val q = words(query); if (q.isEmpty()) return false
        val t = words(title).toSet()
        return q.filter { w -> w.any(Char::isDigit) }.all { it in t } && q.count { it in t } * 10 >= q.size * 6
    }
}

data class PriceBucket(val fromMinor: Long, val toMinor: Long, val count: Int)
data class CompetitionResult(
    val listings: Int, val sellers: Int, val priced: Int,
    val minMinor: Long?, val medianMinor: Long?, val avgMinor: Long?, val maxMinor: Long?,
    val buckets: List<PriceBucket>, val inStock: Int, val newLast30Days: Int,
    /** null = لا إعلانات مرصودة: غياب البيانات ليس منافسة منخفضة. */
    val level: CompetitionLevel?,
    /** نسبة الإعلانات الأرخص من سعر المستخدم. */
    val cheaperPercent: Int?
)

object CompetitionAnalyzer {
    private const val MONTH = 30L * 24 * 3600 * 1000

    fun analyze(items: List<CompetitorItem>, myPriceMinor: Long?, now: Long): CompetitionResult {
        val p = items.mapNotNull { it.priceMinor }.filter { it > 0 }.sorted()
        return CompetitionResult(
            listings = items.size,
            sellers = items.mapNotNull { i -> i.seller?.let { TextNorm.normalize(it) }?.ifEmpty { null } }.distinct().size,
            priced = p.size, minMinor = p.firstOrNull(), maxMinor = p.lastOrNull(), medianMinor = median(p),
            avgMinor = if (p.isEmpty()) null else p.sum() / p.size, buckets = buckets(p),
            inStock = items.count { it.availability == Availability.IN_STOCK || it.availability == Availability.LIMITED },
            newLast30Days = items.count { it.seenAt > now - MONTH }, level = level(items.size),
            cheaperPercent = if (myPriceMinor == null || p.isEmpty()) null else p.count { it < myPriceMinor } * 100 / p.size
        )
    }

    /** حسب عدد الإعلانات المتطابقة المرصودة فقط، وليس المبيعات. */
    fun level(listings: Int): CompetitionLevel? = when {
        listings == 0 -> null
        listings <= 2 -> CompetitionLevel.VERY_LOW
        listings <= 5 -> CompetitionLevel.LOW
        listings <= 15 -> CompetitionLevel.MEDIUM
        listings <= 40 -> CompetitionLevel.HIGH
        else -> CompetitionLevel.VERY_HIGH
    }

    private fun median(p: List<Long>): Long? = when {
        p.isEmpty() -> null
        p.size % 2 == 1 -> p[p.size / 2]
        else -> (p[p.size / 2 - 1] + p[p.size / 2]) / 2
    }

    private fun buckets(p: List<Long>, n: Int = 5): List<PriceBucket> {
        if (p.size < 2 || p.first() == p.last()) return emptyList()
        val lo = p.first(); val span = p.last() - lo
        return (0 until n).map { i ->
            val a = lo + span * i / n; val b = lo + span * (i + 1) / n
            PriceBucket(a, b, p.count { it >= a && (it < b || (i == n - 1 && it <= b)) })
        }
    }
}
