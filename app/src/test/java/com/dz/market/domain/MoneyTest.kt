package com.dz.market.domain

import com.dz.market.domain.util.MoneyFormat
import com.dz.market.domain.util.MoneyParser
import org.junit.Assert.*
import org.junit.Test

class MoneyTest {
    @Test fun plainInteger() = assertEquals(4_500_000L, MoneyParser.toMinor("45000"))
    @Test fun spacesAndDecimalComma() = assertEquals(4_500_050L, MoneyParser.toMinor("45 000,50"))
    @Test fun dotAsThousands() = assertEquals(1_250_000L, MoneyParser.toMinor("12.500"))
    @Test fun mixedSeparators() = assertEquals(123_456L, MoneyParser.toMinor("1,234.56"))
    @Test fun shortDecimal() = assertEquals(1_250L, MoneyParser.toMinor("12,5"))
    @Test fun arabicIndicDigits() = assertEquals(4_500_000L, MoneyParser.toMinor("٤٥٠٠٠"))
    @Test fun invalid() { assertNull(MoneyParser.toMinor("abc")); assertNull(MoneyParser.toMinor("")); assertNull(MoneyParser.toMinor("-5")) }
    @Test fun formatWhole() = assertEquals("\u206645\u00A0000\u00A0DZD\u2069", MoneyFormat.format(4_500_000))
    @Test fun formatCents() = assertEquals("\u206612\u00A0500,50\u00A0DZD\u2069", MoneyFormat.format(1_250_050))
    @Test fun inputRoundTrip() { assertEquals("450", MoneyFormat.toInput(45_000)); assertEquals("450.05", MoneyFormat.toInput(45_005)) }
}
