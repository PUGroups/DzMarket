package com.dz.market.domain.util

object PriceText {
    private val number = Regex("""\d[\d\s.,\u00A0\u202F]*""")

    /** "45 000 DA" / "12.500 DZD" / "٤٥٠٠٠ دج" → الوحدة الصغرى. أول رقم في النص. */
    fun parse(text: String): Long? {
        val t = Digits.normalize(text)
        val m = number.find(t) ?: return null
        return MoneyParser.toMinor(m.value.trim().trimEnd('.', ','))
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
