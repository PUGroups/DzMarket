package com.dz.market.feature.sourcemonitor

import com.dz.market.domain.extraction.JsonItemRules
import com.dz.market.domain.extraction.SelectorItemRules
import com.dz.market.feature.sourcemonitor.domain.*
import org.junit.Assert.*
import org.junit.Test

class SourceInputTest {
    private val base = SourceInput("X", "https://x.dz/collections/tv?page=2")
    private fun reload(i: SourceInput) = SourceInput.of(i.name, i.url, i.method == FetchMethod.JS, i.wait, i.intervalHours, i.enabled, i.rules())

    @Test fun savedRulesComeBackTheSame() {
        val css = base.copy(method = FetchMethod.JS, wait = ".p", item = ".card", title = "h3", price = ".p", image = "img@data-src", link = "@href", intervalHours = 24, enabled = false)
        for (i in listOf(base, css, base.shopify(), base.wooCommerce())) assertEquals(i, reload(i))
        assertEquals(SelectorItemRules(".card", "h3", ".p", "img@data-src", "@href"), css.itemRules())
        assertNull(base.itemRules())
    }

    @Test fun presets() {
        assertEquals("https://x.dz/collections/tv/products.json?limit=100", base.shopify().url)
        assertEquals("https://x.dz/wp-json/wc/store/v1/products?per_page=50", base.wooCommerce().url)
        assertTrue(base.shopify().itemRules() is JsonItemRules); assertTrue(base.wooCommerce().valid)
    }

    @Test fun mistakesAreCaughtBeforeSaving() {
        assertTrue(base.valid)
        assertFalse(base.copy(url = "x.dz").valid); assertFalse(base.copy(url = "file:///etc").valid)
        assertFalse(base.copy(image = "img").valid)
        assertFalse(base.copy(item = ".card[").valid)
        assertFalse(base.copy(method = FetchMethod.JSON).valid)
    }

    @Test fun wrongSelectorDoesNotStopTheCheck() {
        val s = StructureFingerprinter.build("s", "https://x.dz/", 200, "https://x.dz/", "<div class=c><img data-src='/a.jpg'></div>",
            listOf(SelectorRule("bad", ".c["), SelectorRule("item.image", "img", null, ValueType.IMAGE)), null)
        assertEquals(0, s.selectorResults["bad"]!!.matchCount); assertEquals(1, s.selectorResults["item.image"]!!.validCount)
    }
}
