package com.dz.market.domain.calculator

import com.dz.market.domain.model.AppCurrency
import com.dz.market.domain.util.Digits
import java.math.BigDecimal
import java.math.RoundingMode

/**
 * أسعار الصرف: عدد الدنانير مقابل وحدة واحدة من العملة، مضروباً في 10000 (عدد صحيح، بلا فاصلة عائمة).
 * لا توجد أسعار افتراضية: عند غياب السعر تعيد convert القيمة null بدل التخمين.
 */
class RateTable(private val dzdPerUnitE4: Map<AppCurrency, Long>) {

    fun rateE4(c: AppCurrency): Long? =
        if (c == AppCurrency.DZD) SCALE else dzdPerUnitE4[c]?.takeIf { it > 0 }

    fun convert(amountMinor: Long, from: AppCurrency, to: AppCurrency): Long? {
        if (from == to) return amountMinor
        val f = rateE4(from) ?: return null
        val t = rateE4(to) ?: return null
        return runCatching {
            BigDecimal(amountMinor).multiply(BigDecimal(f)).divide(BigDecimal(t), 0, RoundingMode.HALF_UP).longValueExact()
        }.getOrNull()
    }

    /** العملات التي ينقص سعرها لإجراء هذا التحويل. */
    fun missing(from: AppCurrency, to: AppCurrency): Set<AppCurrency> =
        if (from == to) emptySet() else setOf(from, to).filterTo(mutableSetOf()) { rateE4(it) == null }

    companion object { const val SCALE = 10_000L }
}

object RateGap {
    /** كم يزيد السكوار على البنك بالمئة. */
    fun percent(parallelE4: Long?, officialE4: Long?): Double? =
        if (parallelE4 == null || officialE4 == null || officialE4 <= 0) null else (parallelE4 - officialE4) * 100.0 / officialE4
}

object DecimalInput {
    /** "151,25" → 1512500 (×10000). النقطة والفاصلة كلتاهما عشريتان هنا، بلا فواصل آلاف. */
    fun rateE4(text: String): Long? = scaled(text, 4)?.takeIf { it in 1..100_000_000_000L }

    /** نسبة مئوية بين 0 و100 → نقاط أساس: "2,5" → 250. */
    fun percentBp(text: String): Int? = scaled(text, 2)?.takeIf { it in 0..10_000 }?.toInt()

    /** عدد صحيح غير سالب. */
    fun count(text: String): Int? =
        Digits.normalize(text).filterNot { it.isWhitespace() }.takeIf { Regex("""\d{1,6}""").matches(it) }?.toInt()

    fun formatRate(e4: Long): String = BigDecimal(e4).movePointLeft(4).stripTrailingZeros().toPlainString()

    private fun scaled(text: String, digits: Int): Long? {
        val t = Digits.normalize(text).filterNot { it.isWhitespace() || it == '%' }.replace(',', '.')
        if (!Regex("""\d{1,9}(\.\d{1,$digits})?""").matches(t)) return null
        return BigDecimal(t).movePointRight(digits).longValueExact()
    }
}
