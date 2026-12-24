package com.dz.market.domain

import com.dz.market.domain.util.PriceText
import org.junit.Assert.*
import org.junit.Test

class PriceTextTest {
    @Test fun spacedThousandsWithDA() = assertEquals(4_500_000L, PriceText.parse("45 000 DA"))
    @Test fun decimalComma() = assertEquals(125_050L, PriceText.parse("1 250,50 DZD"))
    @Test fun dotThousands() = assertEquals(1_250_000L, PriceText.parse("Prix: 12.500 DA"))
    @Test fun arabicDigits() = assertEquals(4_500_000L, PriceText.parse("٤٥٠٠٠ دج"))
    @Test fun noNumber() = assertNull(PriceText.parse("prix sur demande"))
    @Test fun currency() {
        assertEquals("EUR", PriceText.currencyOrDefault("12 €"))
        assertEquals("USD", PriceText.currencyOrDefault("$ 12"))
        assertEquals("DZD", PriceText.currencyOrDefault("45 000 DA"))
    }

    @Test fun machinePriceDotIsAlwaysDecimal() {
        assertEquals(4_500_000L, PriceText.parseMachine("45000.000"))
        assertEquals(1_999L, PriceText.parseMachine("19.99"))
        assertEquals(4_500_000L, PriceText.parseMachine("4.5E4"))
        assertEquals(200_000L, PriceText.parseMachine("2 000"))
        assertNull(PriceText.parseMachine("-5"))
    }
}
