package com.dz.market.domain.util

import java.math.BigDecimal
import java.math.RoundingMode

object PriceText {
    private val number = Regex("""\d[\d\s.,\u00A0\u202F]*""")

    /** "45 000 DA" / "12.500 DZD" / "٤٥٠٠٠ دج" → الوحدة الصغرى. أول رقم في النص. */
    fun parse(text: String): Long? {
        val t = Digits.normalize(text)
        val m = number.find(t) ?: return null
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
            else -> "DZD"
        }
    }
}
