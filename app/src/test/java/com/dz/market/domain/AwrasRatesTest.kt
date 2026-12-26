package com.dz.market.domain

import com.dz.market.domain.calculator.AwrasRates
import com.dz.market.domain.model.AppCurrency.*
import com.dz.market.domain.model.RateType.*
import org.junit.Assert.*
import org.junit.Test
import java.time.Instant

class AwrasRatesTest {
    private val now = Instant.parse("2026-12-26T10:00:00Z").toEpochMilli()
    // نفس بنية الصفحة الحقيقية يوم 2026-12-26
    private fun page(eur: String = "274", at: String = "2026-12-26T08:33:05+01:00") = """<div data-awdp="status"><time datetime="$at">x</time></div>
        <div data-awdp="eur"><span class="awdp-price"><bdi>$eur</bdi><small> دج</small></span><span class="awdp-change"><bdi>1</bdi></span></div>
        <div data-awdp="usd"><span class="awdp-price"><bdi>250</bdi></span></div>
        <div id="parallel-pane"><li><img src="/flags/eu.svg?v=1"><span class="fw-bold fs-5"><span data-buy="277">277</span></span></li></div>
        <div id="official-pane"><ul><li><img src="/flags/eu.svg?v=1"><span class="ms-2">1 يورو</span><span class="fw-bold fs-5">150.0 <span>دج</span></span></li>
        <li><img src="/flags/us.svg?v=1"><span class="fw-bold fs-5">140.0 <span>دج</span></span></li></ul></div>"""

    @Test fun squareAndBank() {
        val r = AwrasRates.parse(page(), now)!!
        assertEquals(mapOf((EUR to PARALLEL) to 2_740_000L, (USD to PARALLEL) to 2_500_000L, (EUR to OFFICIAL) to 1_500_000L, (USD to OFFICIAL) to 1_400_000L), r.rates)
        assertEquals(Instant.parse("2026-12-26T07:33:05Z").toEpochMilli(), r.at)
    }
    @Test fun oldOrBrokenPagesGiveNothing() {
        assertNull(AwrasRates.parse(page(at = "2026-12-01T08:00:00+01:00"), now)); assertNull(AwrasRates.parse("<p>x</p>", now))
        assertNull(AwrasRates.parse(page(eur = "27400"), now)!!.rates[EUR to PARALLEL])
    }
    @Test fun bigJumpIsRefused() { assertTrue(AwrasRates.plausible(null, 1)); assertTrue(AwrasRates.plausible(2_740_000, 2_800_000)); assertFalse(AwrasRates.plausible(2_740_000, 1_500_000)) }
}
