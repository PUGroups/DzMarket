package com.dz.market.domain.market

import com.dz.market.domain.ai.*
import com.dz.market.domain.model.CompetitionLevel
import com.dz.market.domain.report.*
import com.dz.market.domain.util.PriceText
import kotlinx.serialization.json.*
import org.junit.Assert.*
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.util.zip.ZipInputStream
import javax.xml.parsers.DocumentBuilderFactory

class MarketLogicTest {
    private val day = 86_400_000L

    @Test fun symbolBeforePrice() { // itch.io يعرض السعر حسب بلد الزائر
        assertEquals(listOf(699L to "GBP"), PriceText.findPriced("£6.99 -30%").map { it.minor to it.currency })
        assertEquals(listOf(1_299L to "USD"), PriceText.findPriced("$12.99").map { it.minor to it.currency })
        assertEquals(listOf(500L, 700L), PriceText.findPriced("5 € 7 €").map { it.minor })
        assertEquals(listOf(4_500_000L), PriceText.findPriced("45 000 DA").map { it.minor })
    }

    @Test fun titleMatchingKeepsModelsApart() {
        assertTrue(TitleMatch.matches("Samsung Galaxy A15 128", "SAMSUNG Galaxy A15 128 Go neuf"))
        assertFalse(TitleMatch.matches("Samsung Galaxy A15", "Samsung Galaxy A25")); assertFalse(TitleMatch.matches("", "x"))
        assertFalse(TitleMatch.matches("Samsung Galaxy A15 128", "Samsung Galaxy A15 256"))
    }

    @Test fun competition() {
        val items = listOf(100L, 200, 300, 400, 500).mapIndexed { i, p -> CompetitorItem("x", p, if (i < 2) "Ali" else " ali ", null, seenAt = 100 * day) } + CompetitorItem("x", null, null, null)
        val r = CompetitionAnalyzer.analyze(items, 350, 101 * day)
        assertEquals(6, r.listings); assertEquals(1, r.sellers); assertEquals(5, r.priced)
        assertEquals(300L, r.medianMinor); assertEquals(300L, r.avgMinor); assertEquals(60, r.cheaperPercent)
        assertEquals(5, r.buckets.sumOf { it.count }); assertEquals(5, r.newLast30Days); assertEquals(CompetitionLevel.MEDIUM, r.level)
        assertNull(CompetitionAnalyzer.analyze(emptyList(), 1, 0).level)
    }

    @Test fun trendsNeedTwoWeeksOfHistory() {
        val now = 100 * day
        fun l(id: Long, t: String, ago: Int, ch: Double? = null) = SeenListing(id, t, now - ago * day, ch, now)
        val phones = (1L..4).map { l(it, "iPhone 1$it", 2) }
        assertFalse(TrendCalculator.compute(phones, now).enoughHistory); assertTrue(TrendCalculator.compute(phones, now).categories.isEmpty())
        val r = TrendCalculator.compute(phones + l(9, "iPhone X", 10) + l(10, "Table", 20, -12.0), now)
        assertEquals(listOf(CategoryTrend("smartphones", 4, 1)), r.categories); assertEquals(listOf(10L), r.drops.map { it.id })
    }

    @Test fun alerts() {
        assertEquals(PriceAlert.TARGET_REACHED, AlertRules.evaluate(110, 100, 100, 5)); assertNull(AlertRules.evaluate(100, 99, 100, 5))
        assertEquals(PriceAlert.PRICE_DOWN, AlertRules.evaluate(100, 90, null, 5)); assertEquals(PriceAlert.PRICE_UP, AlertRules.evaluate(100, 105, null, 5))
        assertNull(AlertRules.evaluate(100, 104, null, 5)); assertNull(AlertRules.evaluate(null, 104, null, 5))
    }

    @Test fun envato() {
        val r = EnvatoSearch.parse("""{"took":1,"matches":[{"id":1,"name":"Avada","url":"https://themeforest.net/item/1","price_cents":6900,"number_of_sales":9,"author_username":"tf"},{"name":"bad","url":"javascript:x"}]}""")
        assertEquals(1, r.size); assertEquals(6_900L, r[0].priceMinor); assertEquals("USD", r[0].currency); assertEquals("tf", r[0].seller)
        assertTrue(EnvatoSearch.parse("<html>").isEmpty()); assertTrue(EnvatoSearch.parse("""{"matches":[]}""").isEmpty())
    }

    @Test fun csv() {
        val s = CsvWriter.write(listOf(ReportTable("T", listOf("اسم", "سعر"), listOf(listOf(text("=HYPERLINK(\"x\")"), money(-150_050))))))
        assertEquals("\uFEFFاسم,سعر\r\n\"'=HYPERLINK(\"\"x\"\")\",-1500.50\r\n", s)
    }

    @Test fun xlsxIsWellFormedAndKeepsNumbers() {
        val out = ByteArrayOutputStream()
        XlsxWriter.write(listOf(ReportTable("أسعار: 1/2", listOf("a"), listOf(listOf(text("<b>&\u0001"), money(4_500_000)))), ReportTable("أسعار: 1/2", listOf("b"), emptyList())), out, rtl = true)
        val files = mutableMapOf<String, String>()
        ZipInputStream(out.toByteArray().inputStream()).use { z -> while (true) { val e = z.nextEntry ?: break; files[e.name] = z.readBytes().decodeToString() } }
        assertEquals(6, files.size)
        files.values.forEach { DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(it.byteInputStream()) }
        assertTrue("<c r=\"B2\"><v>45000.00</v></c>" in files.getValue("xl/worksheets/sheet1.xml")); assertTrue("&lt;b&gt;&amp;<" in files.getValue("xl/worksheets/sheet1.xml"))
        assertEquals("AA", XlsxWriter.column(26)); assertEquals(2, XlsxWriter.sheetNames(listOf("a", "A")).toSet().size)
    }

    @Test fun aiProtocol() {
        val a = AiProtocol.request(AiProvider.ANTHROPIC, "https://api.anthropic.com/v1/", "KEY", "m", "D", listOf(AiTurn(true, "س")))
        assertEquals("https://api.anthropic.com/v1/messages", a.url); assertEquals("KEY", a.headers["x-api-key"]); assertFalse("KEY" in a.body)
        val b = Json.parseToJsonElement(a.body).jsonObject
        assertTrue("<data>\nD\n</data>" in b["system"]!!.jsonPrimitive.content); assertEquals(1, b["messages"]!!.jsonArray.size)
        assertEquals("مرحبا", AiProtocol.answer(AiProvider.ANTHROPIC, """{"content":[{"type":"thinking","thinking":"x"},{"type":"text","text":"مرحبا"}]}"""))
        val o = AiProtocol.request(AiProvider.OPENAI_COMPATIBLE, "https://x.y/v1", "K", "m", "D", listOf(AiTurn(true, "q")))
        assertEquals("https://x.y/v1/chat/completions", o.url); assertEquals("system", Json.parseToJsonElement(o.body).jsonObject["messages"]!!.jsonArray[0].jsonObject["role"]!!.jsonPrimitive.content)
        assertEquals("ok", AiProtocol.answer(AiProvider.OPENAI_COMPATIBLE, """{"choices":[{"message":{"content":"ok"}}]}"""))
        assertNull(AiProtocol.answer(AiProvider.ANTHROPIC, "{}")); assertEquals("bad key", AiProtocol.error("""{"error":{"message":"bad key"}}"""))
        assertThrows(IllegalArgumentException::class.java) { AiProtocol.request(AiProvider.ANTHROPIC, "http://x", "K", "m", "", emptyList()) }
    }
}
