package com.dz.market.domain.calculator

import com.dz.market.domain.model.AppCurrency
import com.dz.market.domain.model.AppCurrency.*
import com.dz.market.domain.model.ProductKind
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.*
import org.junit.Test

/** أسعار الصرف هنا أرقام اختبار وليست أسعاراً حقيقية. */
class CalcEvaluatorTest {
    private val rates = RateTable(mapOf(EUR to 1_500_000L, USD to 1_250_000L)) // 150 و125
    private val none = RateTable(emptyMap())
    private fun phys(purchase: String, pc: AppCurrency, selling: String, sc: AppCurrency = DZD, out: AppCurrency = DZD) =
        CalcForm(ProductKind.PHYSICAL, mapOf(MoneyField.P_PURCHASE to MoneyInput(purchase, pc), MoneyField.P_SELLING to MoneyInput(selling, sc)), output = out)

    @Test fun convert() {
        assertEquals(15_000L, rates.convert(100, EUR, DZD))
        assertEquals(120L, rates.convert(100, EUR, USD))   // 150/125
        assertEquals(67L, rates.convert(10_000, DZD, EUR)) // 66.67 → 67
        assertEquals(5L, none.convert(5, EUR, EUR))
        assertNull(none.convert(5, EUR, DZD))
    }

    @Test fun buyInEuroSellInDinar() {
        val r = CalcEvaluator.evaluate(phys("20", EUR, "5000"), rates) as CalcOutcome.Physical
        assertEquals(200_000L, r.result.netProfitMinor) // 5000 − 20×150 = 2000
    }

    @Test fun missingRateIsReportedNotGuessed() =
        assertEquals(CalcOutcome.MissingRates(setOf(EUR)), CalcEvaluator.evaluate(phys("20", EUR, "5000"), none))

    @Test fun sameForeignCurrencyNeedsNoRate() =
        assertTrue(CalcEvaluator.evaluate(phys("20", EUR, "30", EUR, EUR), none) is CalcOutcome.Physical)

    @Test fun incompleteAndInvalid() {
        assertEquals(CalcOutcome.Incomplete, CalcEvaluator.evaluate(CalcForm(ProductKind.PHYSICAL), rates))
        assertEquals(CalcOutcome.Incomplete, CalcEvaluator.evaluate(CalcForm(ProductKind.DIGITAL, mapOf(MoneyField.D_PRICE to MoneyInput("10"))), rates))
        val bad = phys("abc", DZD, "5000").copy(percents = mapOf(PercentField.P_REFUSED to "150"), counts = mapOf(CountField.P_ORDERS to "0"))
        assertEquals(CalcOutcome.Invalid(setOf(MoneyField.P_PURCHASE, PercentField.P_REFUSED, CountField.P_ORDERS)), CalcEvaluator.evaluate(bad, rates))
    }

    @Test fun extremeInputsDoNotOverflow() {
        val f = phys("1", DZD, "1000000000").copy(counts = mapOf(CountField.P_ORDERS to "999999"))
        assertTrue(CalcEvaluator.evaluate(f, rates) is CalcOutcome.Physical)
        assertTrue(CalcEvaluator.evaluate(phys("1", DZD, "1000000001"), rates) is CalcOutcome.Invalid)
        assertTrue(CalcEvaluator.evaluate(phys("1", DZD, "1000000000", EUR), rates) is CalcOutcome.Invalid)
    }

    @Test fun extremeDigitalDoesNotOverflow() {
        val f = CalcForm(ProductKind.DIGITAL,
            money = MoneyField.entries.filter { it.kind == ProductKind.DIGITAL }.associateWith { MoneyInput("1000000000") },
            percents = mapOf(PercentField.D_PAYMENT to "99.99"),
            counts = mapOf(CountField.D_SALES to "999999", CountField.D_SUBSCRIBERS to "999999", CountField.D_MONTHS to "1"))
        assertTrue(CalcEvaluator.evaluate(f, rates) is CalcOutcome.Digital)
    }

    @Test fun decimalInputs() {
        assertEquals(1_512_500L, DecimalInput.rateE4("151,25")); assertEquals(2_430_000L, DecimalInput.rateE4("٢٤٣"))
        assertNull(DecimalInput.rateE4("0")); assertNull(DecimalInput.rateE4("1.234,5")); assertNull(DecimalInput.rateE4("-3"))
        assertEquals(250, DecimalInput.percentBp("2,5%")); assertNull(DecimalInput.percentBp("100.01"))
        assertEquals(1200, DecimalInput.count("1 200")); assertNull(DecimalInput.count("1.5"))
        assertEquals("151.25", DecimalInput.formatRate(1_512_500)); assertEquals("150", DecimalInput.formatRate(1_500_000))
    }

    @Test fun formSurvivesJson() {
        val f = phys("20", EUR, "5000").copy(percents = mapOf(PercentField.P_REFUSED to "20"), counts = mapOf(CountField.P_ORDERS to "7"))
        assertEquals(f, Json.decodeFromString<CalcForm>(Json.encodeToString(f)))
    }
}
