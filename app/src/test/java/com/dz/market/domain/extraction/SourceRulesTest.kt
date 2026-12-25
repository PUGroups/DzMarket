package com.dz.market.domain.extraction

import org.junit.Assert.*
import org.junit.Test

class SourceRulesTest {
    private fun img(h: String) = ListingExtractor.extract("<div>" + (1..3).joinToString("") { """<div class="c"><a href="/product/p$it">$h</a><a href="/product/p$it">Produit $it</a><b>${it}900 DA</b></div>""" } + "</div>", "https://x.dz/l").listings.map { it.imageUrl }.toSet().single()

    @Test fun lazyImagesAreFound() {
        assertEquals("https://x.dz/a.jpg", img("""<img src="data:image/svg+xml,x" data-src="/a.jpg">"""))
        assertEquals("https://x.dz/a.jpg", img("""<img src="/img/placeholder.png" data-lazy-src="a.jpg">"""))
        assertEquals("https://cdn.dz/p-400.jpg", img("""<img srcset="//cdn.dz/p-100.jpg 100w, //cdn.dz/p-400.jpg 400w, //cdn.dz/p-900.jpg 900w">"""))
        assertEquals("https://x.dz/b.webp", img("""<div style="background-image: url('/b.webp')"></div>"""))
        assertEquals("https://x.dz/real.jpg", img("""<img src="/logo.png"><img src="/real.jpg">"""))
        assertNull(img("""<img src="data:image/gif;base64,R0">"""))
    }

    @Test fun imageNamesAreNotMistakenForIcons() {
        assertEquals("https://x.dz/coque-silicone.jpg", img("""<img src="http://x.dz/coque-silicone.jpg">"""))
        assertEquals("https://x.dz/google-pixel.jpg", img("""<img src="/google-pixel.jpg">"""))
        assertEquals("https://x.dz/n.jpg", img("""<img src="data:image/gif;base64,R0"><noscript><img src="/n.jpg"></noscript>"""))
    }

    @Test fun mediumSizeIsPreferredAndOddAttributesWork() {
        assertEquals("https://x.dz/f.jpg?width=360", img("""<img src="/f.jpg?width=3840" srcset="/f.jpg?width=180 180w, /f.jpg?width=360 360w, /f.jpg?width=1080 1080w">"""))
        assertEquals("https://x.dz/f.jpg", img("""<img src="/f.jpg" srcset="/f2.jpg 2x">"""))
        assertEquals("https://x.dz/g.png", img("""<img data-lazy_src="/g.png">""")); assertEquals("https://x.dz/h.webp", img("""<img data-poster="/h.webp">"""))
    }

    @Test fun userSelectorsForNameImagePriceAndLink() {
        val h = """<ul><li><a href="/cat">Cat</a><a class="go" href="/p/1">x</a><p class="n">Lampe LED</p><img class="i" src="/s.gif" data-full="/big.jpg"><span class="p"><del>900 DA</del> 700 DA</span></li></ul>"""
        val l = ListingExtractor.extract(h, "https://x.dz/l", SelectorItemRules("li", ".n", ".p", "img.i@data-full", "a.go")).listings.single()
        assertEquals(listOf<Any?>("Lampe LED", 70_000L, "https://x.dz/big.jpg", "https://x.dz/p/1"), listOf(l.title, l.priceMinor, l.imageUrl, l.url))
    }

    @Test fun shopifyJson() {
        val j = """{"products":[{"title":"Hachoir &amp; bol","handle":"hachoir","images":[{"src":"https://c.dz/h.jpg"}],"variants":[{"price":"15500.00"}]},{"title":"Sans prix","handle":"z","images":[],"variants":[]}]}"""
        val r = ListingExtractor.extract(j, "https://x.dz/products.json", JsonItemRules("products", "title", "variants.0.price", "images.0.src", "/products/{handle}"))
        assertEquals(ExtractionMethod.JSON_API, r.method)
        assertEquals(listOf<Any?>("Hachoir & bol", 1_550_000L, "https://c.dz/h.jpg", "https://x.dz/products/hachoir"), r.listings[0].let { listOf(it.title, it.priceMinor, it.imageUrl, it.url) })
        assertNull(r.listings[1].priceMinor); assertNull(r.listings[1].imageUrl)
    }

    @Test fun wooCommerceJsonMinorUnits() {
        val j = """[{"name":"RTX","permalink":"https://x.dz/produit/rtx/","prices":{"price":"14500000","currency_code":"DZD","currency_minor_unit":2},"images":[{"src":"https://x.dz/r.jpg"}]}]"""
        val l = ListingExtractor.extract(j, "https://x.dz/wp-json/wc/store/v1/products", JsonItemRules("$", "name", "prices.price", "images", "permalink")).listings.single()
        assertEquals(14_500_000L, l.priceMinor); assertEquals("https://x.dz/r.jpg", l.imageUrl)
        assertEquals(14_500_000L, ListingExtractor.extract(j.replace("14500000", "145000").replace("unit\":2", "unit\":0"), "https://x.dz/", JsonItemRules("$", "name", "prices.price")).listings.single().priceMinor)
    }

    @Test fun badJsonGivesNothing() = assertEquals(ExtractionMethod.NONE, ListingExtractor.extract("<html>", "https://x.dz/", JsonItemRules("a", "b", "c")).method)
}
