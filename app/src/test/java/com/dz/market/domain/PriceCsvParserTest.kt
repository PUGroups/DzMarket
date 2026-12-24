package com.dz.market.domain

import com.dz.market.domain.util.PriceCsvParser
import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneOffset

class PriceCsvParserTest {
    private val byName = mapOf("samsung a15" to "p1")
    private val ids = setOf("p1")

    @Test fun parsesGoodRowsAndReportsErrors() {
        val csv = """
            product,price,currency,date,source,seller
            Samsung A15,"45 000",DZD,2026-12-01,ouedkniss,Ali
            Unknown,1000,DZD,2026-12-01,,
            Samsung A15,abc,DZD,2026-12-01,,
            Samsung A15,50000,GBP,2026-12-01,,
        """.trimIndent()
        val r = PriceCsvParser.parse(csv, byName, ids, ZoneOffset.UTC)
        assertEquals(1, r.rows.size)
        assertEquals(3, r.errors.size)
        val row = r.rows[0]
        assertEquals("p1", row.productId)
        assertEquals(4_500_000L, row.priceMinor)
        assertEquals("ouedkniss", row.source)
        assertEquals(LocalDate.of(2026, 12, 1).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(), row.timeMs)
    }

    @Test fun semicolonDelimiterAndProductId() {
        val csv = "product_id;price\np1;1 000,50"
        val r = PriceCsvParser.parse(csv, byName, ids, ZoneOffset.UTC, now = 123L)
        assertEquals(1, r.rows.size)
        assertEquals(100_050L, r.rows[0].priceMinor)
        assertEquals(123L, r.rows[0].timeMs)
        assertEquals("DZD", r.rows[0].currency)
    }

    @Test fun badHeader() = assertEquals(0, PriceCsvParser.parse("a,b\n1,2", byName, ids).rows.size)

    @Test fun blankCurrencyUsesProductCurrency() {
        val r = PriceCsvParser.parse("product_id,price\np1,20", byName, ids, ZoneOffset.UTC, currencyById = mapOf("p1" to "EUR"))
        assertEquals("EUR", r.rows[0].currency)
    }
}
