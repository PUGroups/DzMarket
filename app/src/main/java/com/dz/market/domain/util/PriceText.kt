package com.dz.market.domain.util

import java.math.BigDecimal
import java.math.RoundingMode

object PriceText {
    private val number = Regex("""\d[\d\s.,\u00A0\u202F]*""")

    private const val AMOUNT = """(?<![\p{L}\d.,])(\d{1,3}(?:[ \u00A0\u202F.,]\d{3})+(?:[.,]\d{1,2})?|\d+(?:[.,]\d{1,2})?)"""
    /** المبلغ قبل العملة ("45 000 DA") أو بعدها ("$12.99"، "DA 5.200,00"، "د.ج 4.900,00"). */
    private val withCurrency = Regex(
        AMOUNT + """[\s\u00A0\u202F]*(DZD|DA|د\.ج|دج|EUR|€|USD|\$|GBP|£)(?!\p{L})""" + "|(\\$|£|€|(?<![\\p{L}\\d])(?:DZD|DA|د\\.ج|دج))[\\s\\u00A0\\u202F]?" + AMOUNT,
        RegexOption.IGNORE_CASE
    )
    /** "2.80 مليار" أو "3 millions": لا نعرف إن كانت بالدينار أم بالسنتيم، فلا نخمّن. */
    private val unit = Regex("""^[\s\u00A0\u202F]*(millions?|milliards?|مليون|ملايين|مليار|ملايير)""", RegexOption.IGNORE_CASE)

    data class Priced(val minor: Long, val currency: String, val start: Int, val length: Int)

    /** "-1 100 DA" شارة تخفيض وليست سعراً؛ أما "990-1200 DA" و"اسم - 900 DA" فأسعار. */
    private fun isDiscount(t: String, start: Int): Boolean =
        start > 0 && t[start - 1] in "-−" && (start == 1 || !t[start - 2].isLetterOrDigit())

    /** كل المبالغ المكتوبة مع عملتها في النص. */
    fun findPriced(text: String): List<Priced> {
        val t = Digits.normalize(text)
        return withCurrency.findAll(t).filterNot { isDiscount(t, it.range.first) }.mapNotNull { m ->
            val g = m.groupValues
            MoneyParser.toMinor(g[1].ifEmpty { g[4] })?.let { Priced(it, currencyOrDefault(g[2].ifEmpty { g[3] }), m.range.first, m.value.length) }
        }.toList()
    }

    /** "45 000 DA" / "12.500 DZD" / "٤٥٠٠٠ دج" → الوحدة الصغرى. المبلغ المقترن بعملة أولاً، وإلا أول رقم في النص. */
    fun parse(text: String): Long? {
        findPriced(text).firstOrNull()?.let { return it.minor }
        val t = Digits.normalize(text)
        val m = number.find(t) ?: return null
        if (unit.containsMatchIn(t.substring(m.range.last + 1))) return null
        return MoneyParser.toMinor(m.value.trim().trimEnd('.', ','))
    }

    /**
     * سعر من بيانات schema.org: النقطة فيها فاصل عشري دائماً ("45000.000" = 45000 وليس 45 مليوناً).
     * إن لم يكن رقماً آلياً صِرفاً نقرأه كنص معروض للمستخدم.
     */
    fun parseMachine(raw: String): Long? {
        val t = Digits.normalize(raw).trim()
        if (t.startsWith("-")) return null
        if (!Regex("""\d+(\.\d+)?([eE][+-]?\d{1,2})?""").matches(t)) return parse(t)
        return runCatching { BigDecimal(t).movePointRight(2).setScale(0, RoundingMode.HALF_UP).longValueExact() }.getOrNull()
    }

    /** العملة المذكورة في النص، والافتراضي DZD. */
    fun currencyOrDefault(text: String): String {
        val u = text.uppercase()
        return when {
            "EUR" in u || "€" in text -> "EUR"
            "USD" in u || "$" in text -> "USD"
            "GBP" in u || "£" in text -> "GBP"
            else -> "DZD"
        }
    }
}
