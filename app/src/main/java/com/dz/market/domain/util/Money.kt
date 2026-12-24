package com.dz.market.domain.util

import java.math.BigDecimal
import java.math.RoundingMode
import kotlin.math.abs

object Digits {
    /** يحوّل الأرقام العربية الهندية والفارسية إلى لاتينية، ويحذف الفواصل العربية للآلاف. */
    fun normalize(s: String): String {
        val sb = StringBuilder()
        for (ch in s) when (ch) {
            in '\u0660'..'\u0669' -> sb.append('0' + (ch - '\u0660'))
            in '\u06F0'..'\u06F9' -> sb.append('0' + (ch - '\u06F0'))
            '\u066B' -> sb.append('.')
            '\u066C' -> {}
            // علامات اتجاه النص غير المرئية (تضعها بعض المواقع حول السعر)
            '\u200E', '\u200F', '\u061C', in '\u202A'..'\u202E', in '\u2066'..'\u2069' -> {}
            else -> sb.append(ch)
        }
        return sb.toString()
    }
}

object MoneyParser {
    /** "45 000,50" / "45000.5" / "12.500" / "٤٥٠٠٠" → الوحدة الصغرى (سنتيم). null إذا غير صالح. */
    fun toMinor(text: String): Long? {
        val t = Digits.normalize(text).filter { !it.isWhitespace() && it != '\u00A0' && it != '\u202F' }
        if (t.isEmpty() || t.length > 18) return null
        val n = normalizeSeparators(t)
        if (!Regex("""\d+(\.\d+)?""").matches(n)) return null
        return runCatching { BigDecimal(n).movePointRight(2).setScale(0, RoundingMode.HALF_UP).longValueExact() }.getOrNull()
    }

    private fun normalizeSeparators(t: String): String {
        val commas = t.count { it == ',' }
        val dots = t.count { it == '.' }
        return when {
            commas == 0 && dots == 0 -> t
            commas > 0 && dots > 0 -> {
                val last = maxOf(t.lastIndexOf(','), t.lastIndexOf('.'))
                t.substring(0, last).replace(",", "").replace(".", "") + "." + t.substring(last + 1)
            }
            else -> {
                val sep = if (commas > 0) ',' else '.'
                val after = t.length - t.lastIndexOf(sep) - 1
                // فاصل واحد وبعده خانة أو خانتان = عشري، وإلا فهو فاصل آلاف
                if (commas + dots == 1 && after in 1..2) t.replace(sep, '.') else t.replace(sep.toString(), "")
            }
        }
    }
}

object MoneyFormat {
    /** معزول الاتجاه (LRI…PDI) وبمسافات غير قابلة للكسر: وإلا ظهر "38 500 DZD" مقلوباً داخل جملة عربية. */
    fun format(minor: Long, currency: String = "DZD"): String {
        val neg = minor < 0
        val a = abs(minor)
        val major = (a / 100).toString().reversed().chunked(3).joinToString("\u00A0").reversed()
        val cents = (a % 100).toInt()
        val body = if (cents == 0) major else "$major,${cents.toString().padStart(2, '0')}"
        return "\u2066" + (if (neg) "-" else "") + body + "\u00A0" + currency + "\u2069"
    }

    /** قيمة قابلة للتعديل داخل حقل نصي. */
    fun toInput(minor: Long): String =
        if (minor % 100 == 0L) (minor / 100).toString()
        else "${minor / 100}.${(minor % 100).toString().padStart(2, '0')}"
}
