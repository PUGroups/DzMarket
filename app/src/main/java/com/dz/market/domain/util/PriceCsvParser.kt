package com.dz.market.domain.util

import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

data class CsvPriceRow(
    val productId: String, val priceMinor: Long, val currency: String,
    val timeMs: Long, val source: String?, val seller: String?
)
data class CsvParseResult(val rows: List<CsvPriceRow>, val errors: List<String>)

/** أعمدة: product أو product_id، price، (currency, date, source, seller). الفاصل , أو ; */
object PriceCsvParser {
    private val currencies = setOf("DZD", "EUR", "USD")

    fun parse(
        text: String, productsByName: Map<String, String>, productIds: Set<String>,
        zone: ZoneId = ZoneId.systemDefault(), now: Long = System.currentTimeMillis(),
        currencyById: Map<String, String> = emptyMap()
    ): CsvParseResult {
        val lines = text.removePrefix("\uFEFF").lines().filter { it.isNotBlank() }
        if (lines.isEmpty()) return CsvParseResult(emptyList(), listOf("empty file"))
        val delim = if (lines[0].count { it == ';' } > lines[0].count { it == ',' }) ';' else ','
        val header = split(lines[0], delim).map { it.lowercase() }
        val iName = header.indexOf("product"); val iId = header.indexOf("product_id"); val iPrice = header.indexOf("price")
        if (iPrice < 0 || (iName < 0 && iId < 0)) return CsvParseResult(emptyList(), listOf("header must contain price and product or product_id"))
        val iCur = header.indexOf("currency"); val iDate = header.indexOf("date")
        val iSrc = header.indexOf("source"); val iSeller = header.indexOf("seller")

        val rows = mutableListOf<CsvPriceRow>(); val errors = mutableListOf<String>()
        for (n in 1 until lines.size) {
            val c = split(lines[n], delim)
            fun col(i: Int) = if (i in c.indices) c[i] else ""
            val lineNo = n + 1
            val id = when {
                iId >= 0 && col(iId).isNotBlank() -> col(iId).takeIf { it in productIds }
                iName >= 0 -> productsByName[col(iName).trim().lowercase()]
                else -> null
            }
            if (id == null) { errors += "line $lineNo: product not found"; continue }
            val price = MoneyParser.toMinor(col(iPrice))
            if (price == null) { errors += "line $lineNo: invalid price"; continue }
            val cur = col(iCur).ifBlank { currencyById[id] ?: "DZD" }.uppercase()
            if (cur !in currencies) { errors += "line $lineNo: unsupported currency $cur"; continue }
            val time = if (col(iDate).isBlank()) now else parseDate(col(iDate), zone)
            if (time == null) { errors += "line $lineNo: invalid date"; continue }
            rows += CsvPriceRow(id, price, cur, time, col(iSrc).ifBlank { null }, col(iSeller).ifBlank { null })
        }
        return CsvParseResult(rows, errors)
    }

    private fun parseDate(s: String, zone: ZoneId): Long? {
        val t = Digits.normalize(s.trim()).replace(' ', 'T')
        return runCatching { LocalDateTime.parse(t).atZone(zone).toInstant().toEpochMilli() }.getOrNull()
            ?: runCatching { LocalDate.parse(t).atStartOfDay(zone).toInstant().toEpochMilli() }.getOrNull()
    }

    private fun split(line: String, d: Char): List<String> {
        val out = mutableListOf<String>(); val sb = StringBuilder(); var q = false; var i = 0
        while (i < line.length) {
            val ch = line[i]
            if (ch == '"') {
                if (q && i + 1 < line.length && line[i + 1] == '"') { sb.append('"'); i++ } else q = !q
            } else if (ch == d && !q) { out += sb.toString(); sb.clear() } else sb.append(ch)
            i++
        }
        out += sb.toString()
        return out.map { it.trim() }
    }
}
