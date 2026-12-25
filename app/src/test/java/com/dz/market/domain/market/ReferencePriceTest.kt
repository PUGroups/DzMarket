package com.dz.market.domain.market

import com.dz.market.domain.util.PriceText
import org.junit.Assert.*
import org.junit.Test

class ReferencePriceTest {
    private val day = 24L * 3600 * 1000; private val now = 100 * day
    private fun s(t: String, dzd: Long, site: String = "a", cur: String = "DZD", at: Long = now) = SeenPrice(t, dzd * 100, cur, site, at, "u")

    @Test fun medianAcrossShops() {
        val r = ReferencePrices.compute("iPhone 13 128", listOf(s("Apple iPhone 13 128 Go", 75_000), s("iPhone 13 128Go neuf iphone 13 128", 70_800, "b"), s("IPHONE 13 128 noir", 80_000, "c")), now)!!
        assertEquals(listOf(7_080_000L, 7_500_000L, 8_000_000L), listOf(r.minMinor, r.medianMinor, r.maxMinor)); assertEquals("b", r.cheapest.site); assertTrue(r.solid)
    }
    @Test fun accessoriesOldAndOtherModelsAreLeftOut() {
        val seen = listOf(s("Coque iPhone 13", 1_500), s("Chargeur pour iPhone 13", 2_000), s("iPhone 14", 95_000), s("iPhone 13", 60_000, at = now - 40 * day), s("iPhone 13", 74_000))
        val r = ReferencePrices.compute("iphone 13", seen, now)!!
        assertEquals(1, r.offers); assertEquals(7_400_000L, r.medianMinor); assertFalse(r.solid)
        assertEquals(150_000L, ReferencePrices.compute("coque iphone 13", seen, now)!!.minMinor)
    }
    @Test fun currenciesAreNotMixedAndNothingIsInvented() {
        val r = ReferencePrices.compute("galaxy buds", listOf(s("Galaxy Buds", 9_000), s("Galaxy Buds", 50, cur = "EUR")), now)!!
        assertEquals("DZD", r.currency); assertEquals(1, r.offers); assertNull(ReferencePrices.compute("ps5", emptyList(), now))
    }
    @Test fun discountBadgeIsNotAPrice() {
        assertEquals(listOf(5_400_000L, 5_510_000L), PriceText.findPriced("-1 100 DA 54 000 DA 55 100 DA").map { it.minor })
        assertEquals(listOf(90_000L), PriceText.findPriced("Creme - 900 DA").map { it.minor })
    }
    @Test fun currencyWrittenBeforeTheAmount() {
        assertEquals(listOf(490_000L), PriceText.findPriced("د.ج 4.900,00").map { it.minor }); assertEquals(listOf(520_000L), PriceText.findPriced("Prix DA 5.200,00").map { it.minor })
        assertEquals(listOf(98_000L, 190_000L), PriceText.findPriced("980 DA 1 900 DA").map { it.minor }); assertEquals(listOf(60_000L), PriceText.findPriced("600 DA 128 Go").map { it.minor })
        assertTrue(PriceText.findPriced("Panda 3 couleurs").isEmpty())
    }
}
