package com.dz.market.domain

import com.dz.market.domain.extraction.*
import com.dz.market.domain.model.Availability
import org.junit.Assert.*
import org.junit.Test

/** صفحات الاختبار مصطنعة (ليست من مواقع حقيقية): تختبر المنطق وليس مواقع بعينها. */
class ListingExtractorTest {
    private val page = "https://x.dz/list"

    @Test fun jsonLdProduct() {
        val html = """<html><head><script type="application/ld+json">
            {"@context":"https://schema.org","@type":"Product","name":"Galaxy A15","image":["https://x.dz/a.jpg"],
             "brand":{"@type":"Brand","name":"Samsung"},
             "offers":{"@type":"Offer","price":"45000","priceCurrency":"DZD","availability":"https://schema.org/InStock"}}
            </script></head><body></body></html>"""
        val r = ListingExtractor.extract(html, page)
        assertEquals(ExtractionMethod.JSON_LD, r.method)
        assertEquals(1, r.listings.size)
        val l = r.listings[0]
        assertEquals("Galaxy A15", l.title); assertEquals(4_500_000L, l.priceMinor); assertEquals("DZD", l.currency)
        assertEquals("Samsung", l.brand); assertEquals("https://x.dz/a.jpg", l.imageUrl)
        assertEquals(Availability.IN_STOCK, l.availability); assertEquals(page, l.url)
    }

    @Test fun jsonLdItemListWithRelativeUrls() {
        val html = """<script type="application/ld+json">
            {"@type":"ItemList","itemListElement":[
              {"@type":"ListItem","position":1,"item":{"@type":"Product","name":"A","url":"/p/a","offers":{"price":1000}}},
              {"@type":"ListItem","position":2,"item":{"@type":"Product","name":"B","url":"https://x.dz/p/b","offers":{"lowPrice":"2 000"}}}]}
            </script>"""
        val r = ListingExtractor.extract(html, page)
        assertEquals(2, r.listings.size)
        assertEquals("https://x.dz/p/a", r.listings[0].url); assertEquals(100_000L, r.listings[0].priceMinor)
        assertEquals(200_000L, r.listings[1].priceMinor)
    }

    @Test fun microdata() {
        val html = """<div itemscope itemtype="https://schema.org/Product"><span itemprop="name">Redmi 13</span>
            <meta itemprop="price" content="30000"><meta itemprop="priceCurrency" content="DZD"><a href="/r">x</a></div>"""
        val r = ListingExtractor.extract(html, page)
        assertEquals(ExtractionMethod.MICRODATA, r.method)
        assertEquals(3_000_000L, r.listings[0].priceMinor); assertEquals("https://x.dz/r", r.listings[0].url)
    }

    @Test fun userSelectors() {
        val html = """<div class="card"><a href="/p/1"><h3 class="t">Phone 1</h3></a><span class="price">45 000 DA</span><img src="/i1.jpg"></div>
            <div class="card"><a href="/p/2"><h3 class="t">Phone 2</h3></a><span class="price">12 500 DA</span></div>"""
        val r = ListingExtractor.extract(html, page, SelectorItemRules(".card", ".t", ".price"))
        assertEquals(ExtractionMethod.SELECTORS, r.method)
        assertEquals(2, r.listings.size)
        assertEquals(4_500_000L, r.listings[0].priceMinor)
        assertEquals("https://x.dz/p/1", r.listings[0].url)
        assertEquals("https://x.dz/i1.jpg", r.listings[0].imageUrl)
        assertNull(r.listings[1].imageUrl)
    }

    @Test fun invalidSelectorDoesNotCrash() {
        val r = ListingExtractor.extract("<html><body>hi</body></html>", page, SelectorItemRules(".card[", null, null))
        assertEquals(ExtractionMethod.NONE, r.method)
    }

    @Test fun nothingFound() {
        val r = ListingExtractor.extract("<html><body>hello</body></html>", page)
        assertEquals(ExtractionMethod.NONE, r.method); assertTrue(r.listings.isEmpty())
    }

    @Test fun jsonLdThreeDecimalsIsNotThousands() {
        val html = """<script type="application/ld+json">{"@type":"Product","name":"A","offers":{"price":"45000.000","priceCurrency":"DZD"}}</script>"""
        assertEquals(4_500_000L, ListingExtractor.extract(html, page).listings[0].priceMinor)
    }

    @Test fun microdataVisiblePriceText() {
        val html = """<div itemscope itemtype="https://schema.org/Product"><span itemprop="name">A</span><span itemprop="price">45 000 DA</span></div>"""
        assertEquals(4_500_000L, ListingExtractor.extract(html, page).listings[0].priceMinor)
    }
}
