package com.dz.market.domain.quality

import com.dz.market.domain.extraction.*
import com.dz.market.domain.quality.ListingQuality.*
import com.dz.market.domain.util.PriceText
import org.junit.Assert.*
import org.junit.Test

/** النصوص والأسعار شوهدت على المواقع الحية يوم 2026-12-24؛ وسوم HTML مُعاد بناؤها من بنية الصفحة وليست نسخة منها. */
class DataQualityTest {
    @Test fun realPriceTexts() {
        assertEquals(2_250_000L, PriceText.parse("\u206622 500\u2069 DA"))        // dlaladz: علامات اتجاه مخفية
        assertEquals(1_290_000L, PriceText.parse("12 900 DA ≈ 1 million"))        // kloufi
        assertEquals(790_000L, PriceText.parse("7,900 DZD"))                      // jts-electronics
        assertEquals(13_000_000L, PriceText.parse("130000 د.ج"))                  // alger-bazar
        assertNull(PriceText.parse("2.80 مليار"))                                 // ouedkniss
        assertEquals(70_000L, PriceText.parse("Coque Samsung A32 700 DA"))        // رقم الموديل ليس جزءاً من السعر
        assertEquals("DZD", PriceText.findPriced("130000 د.ج").single().currency)
    }

    @Test fun fakePricesAreNotTrusted() {
        assertEquals(PLACEHOLDER, PriceSanity.check(100, "DZD"))      // «1 دج»
        assertEquals(PLACEHOLDER, PriceSanity.check(1_800, "DZD"))    // طبّاخة بـ 18 DA على dlaladz
        assertEquals(AMBIGUOUS, PriceSanity.check(2_590, "DZD"))      // «25.90 دج»
        assertEquals(PLACEHOLDER, PriceSanity.check(11_111_100, "DZD")); assertEquals(PLACEHOLDER, PriceSanity.check(12_345_600, "DZD"))
        assertEquals(PLAUSIBLE, PriceSanity.check(5_500, "DZD"))      // مقاومة بـ 55 DA على websoog سعر حقيقي
        assertEquals(PLAUSIBLE, PriceSanity.check(999, "USD"))
        assertEquals(NO_PRICE, PriceSanity.check(null, "DZD"))
        assertEquals(SUSPICIOUS_CHANGE, PriceSanity.check(1_800_000, "DZD", 180_000)); assertEquals(PLAUSIBLE, PriceSanity.check(200_000, "DZD", 180_000))
    }

    @Test fun cardsWhereWholeCardIsALink() {
        fun card(id: String, badge: String, price: String, title: String, meta: String) =
            """<a href="/browse/$id"><div><span>$badge</span><button aria-label="Ajouter aux favoris"></button></div>
               <div><div>$price</div><div>$title</div><div><span>$meta</span></div></div></a>"""
        val html = "<main><h1>Dernières annonces</h1><div>" +
            card("1", "Vente", "\u20662 990\u2069 DA", "Stronger With You 100ml", "Sétif · il y a 3 j") +
            card("2", "Services", "Prix négociable", "BONNE AFFAIRES", "Alger · il y a 3 j") +
            card("3", "3", "<bdi>700</bdi> DA", "Coque Samsung Galaxy A32", "Jijel · 15 décembre") + "</div></main>"
        val r = ListingExtractor.extract(html, "https://x.dz/browse")
        assertEquals(ExtractionMethod.PRICE_CARDS, r.method)
        assertEquals(listOf("Stronger With You 100ml" to 299_000L, "Coque Samsung Galaxy A32" to 70_000L), r.listings.map { it.title to it.priceMinor })
        assertEquals("https://x.dz/browse/1", r.listings[0].url)
    }

    @Test fun shopCardsWithCategoryLinksOldPriceAndEmptyCart() {
        fun li(slug: String, name: String, price: String) =
            """<li><div><span><a href="/smartphone/">Smartphone</a></span><a href="/$slug/"><h2>$name</h2><img src="/$slug.jpg"></a></div><div>$price</div></li>"""
        val html = "<div class=cart>0 د.ج</div><ul>" + li("a", "Apple iPhone 11 128GB", "<span>130000 <span>د.ج</span></span>") +
            li("b", "Bracelet Intelligent M3", "<ins><span>1200 د.ج</span></ins> <del><span>1500 د.ج</span></del>") + "</ul><footer>500 DA</footer>"
        val l = ListingExtractor.extract(html, "https://y.dz/p/").listings
        assertEquals(listOf(13_000_000L, 120_000L), l.map { it.priceMinor })
        assertEquals("https://y.dz/a/", l[0].url); assertEquals("Bracelet Intelligent M3", l[1].title)
    }

    @Test fun repeatedButtonsAreNotTitles() { // itch.io: زر يسبق العنوان في كل بطاقة
        fun c(id: Int) = """<div class="cell"><a href="https://u.itch.io/p$id">${if (id == 2) "<div>GIF</div>" else ""}</a><a href="/g/u/p$id/add-to-collection">Add to collection</a>
            <div><a href="https://u.itch.io/p$id">Asset pack $id</a><span>$$id.99</span></div></div>"""
        val l = ListingExtractor.extract("<div>" + (1..5).joinToString("") { c(it) } + "</div>", "https://itch.io/game-assets").listings
        assertEquals((1..5).map { "Asset pack $it" }, l.map { it.title }); assertEquals("https://u.itch.io/p1", l[0].url); assertEquals(199L, l[0].priceMinor)
    }

    @Test fun oldAndNewPriceInOneBox() { // websoog: السعر القديم مشطوب بـ CSS، والبطاقة أزرار بلا روابط
        fun c(t: String, now: String, old: String) = """<div><div><button aria-label="$t"></button><div>-48%</div></div><div><button><div>$t</div><div>Connecteurs</div></button>
            <div><div><div>$now DA</div><div><span>$old DA</span></div><div><i></i><div>En stock</div></div></div><button aria-label="Ajouter au panier"></button></div></div></div>"""
        val l = ListingExtractor.extract("<div>" + c("Gaine thermique 530 pcs", "980", "1 900") + c("Potentiomètre 15mm", "55", "65") + c("SUNSHINE SS-109 Cutter", "580", "650") + "</div>", "https://w.dz/").listings
        assertEquals(listOf("Gaine thermique 530 pcs" to 98_000L, "Potentiomètre 15mm" to 5_500L, "SUNSHINE SS-109 Cutter" to 58_000L), l.map { it.title to it.priceMinor })
    }

    @Test fun wooCommerceSalePrice() { // نص مخفي لقارئ الشاشة يكرر السعرين
        fun c(id: Int, old: String, now: String) = """<li class="product"><a href="/p/$id"><h2>Creme $id</h2></a><span class="price"><del aria-hidden="true"><span><bdi>DA $old</bdi></span></del>
            <span class="screen-reader-text">Le prix initial était : DA $old.</span><ins><span><bdi>DA $now</bdi></span></ins><span class="screen-reader-text">Le prix actuel est : DA $now.</span></span></li>"""
        val l = ListingExtractor.extract("<ul>" + c(1, "3.200,00", "2.700,00") + c(2, "990", "495") + c(3, "5.500,00", "4.400,00") + "</ul>", "https://o.dz/").listings
        assertEquals(listOf(270_000L, 49_500L, 440_000L), l.map { it.priceMinor }); assertEquals("https://o.dz/p/1", l[0].url)
    }

    @Test fun brandsMenusFiltersAndCartsAreNotProducts() {
        fun c(b: String, id: Int) = """<li><a href="/marque/$b">$b</a><a href="/produit/p$id">Produit $id</a><span class="price">$id 500 DA</span></li>"""
        val shop = """<div><h2>Promotions</h2><a href="/categorie/promo">Gros électroménager</a><b>3 700 DA</b></div><div><p>Activez des filtres :</p><i>Max 58 800 DA</i></div>"""
        val l = ListingExtractor.extract(shop + "<ul>" + c("BIODERMA", 1) + c("EUCERIN", 2) + c("AVENE", 3) + c("VICHY", 4) + "</ul>", "https://o.dz/categorie/x").listings
        assertEquals((1..4).map { "Produit $it" }, l.map { it.title }); assertEquals("https://o.dz/produit/p1", l[0].url)
        // بلا روابط: السلة تُميَّز بشكل المبلغ
        val cart = """<h1>Processeur</h1><div class="cart"><p>Votre Panier</p><b>1 200 DA</b></div>""" + (1..4).joinToString("") { """<div class="item"><h4>CPU modele $it</h4><p class="price">$it 900 DA</p></div>""" }
        assertEquals((1..4).map { "CPU modele $it" }, ListingExtractor.extract(cart, "https://h.dz/categorie.php?id=4").listings.map { it.title })
    }

    @Test fun twoCardsWithCategoryLabelAndQueryLinks() { // hardsoft.dz
        fun c(id: Int) = """<div><h2><a href="categorie.php?id=19">Carte Graphique (GPU)</a></h2><h3><a href="produit.php?id=$id">GIGABYTE RX $id</a></h3><p>${id}000.00 DA</p></div>"""
        val l = ListingExtractor.extract("<h1>&gt; Carte Graphique (GPU)</h1><div>" + c(145) + c(275) + "</div><div><p>Liste de vos articles</p><b>1 DA</b></div>", "https://h.dz/categorie.php?id=19").listings
        assertEquals(listOf("GIGABYTE RX 145" to "https://h.dz/produit.php?id=145", "GIGABYTE RX 275" to "https://h.dz/produit.php?id=275"), l.map { it.title to it.url })
    }

    @Test fun promoTileWithAnotherAmountIsLeftOut() { // proxima: «وفّر 3 700» في القائمة ليست سعراً
        val tile = """<div><p>Économisez</p><b>3 700 DA</b><a href="/product/lave-linge">Découvrir →</a></div>"""
        fun c(id: Int) = """<article><h3><a href="/product/tv-$id">TV modele $id</a></h3><span class="amount">$id 400 DA</span></article>"""
        assertEquals((1..4).map { "TV modele $it" }, ListingExtractor.extract(tile + "<div>" + (1..4).joinToString("") { c(it) } + "</div>", "https://p.dz/product-category/tv/").listings.map { it.title })
    }

    @Test fun singlePriceOrPlainPageIsNotAList() {
        assertEquals(ExtractionMethod.NONE, ListingExtractor.extract("<main><h1>X</h1><p>500 DA</p></main>", "https://x.dz").method)
        assertEquals(ExtractionMethod.NONE, ListingExtractor.extract("webserver is functioning normally", "https://x.com").method) // batolis.com
    }

    private fun page(title: String, price: String) = "<title>$title</title><body><h2>$title</h2><p>Price:</p><span>$price</span><p>subtotal: 0 DZD</p></body>"
    private fun verify(html: String) = DetailVerifier.verify(html, "https://x.dz/1", "DEEPCOOL GAMERSTORM 500W 80+ BRONZE", 790_000, "DZD")

    @Test fun detailPage() {
        assertEquals(CONFIRMED, verify(page("DEEPCOOL GAMERSTORM 500W 80+ BRONZE", "7,900 DZD")))
        assertEquals(MISMATCH, verify(page("DEEPCOOL GAMERSTORM 500W 80+ BRONZE", "9,900 DZD")))
        assertEquals(PLAUSIBLE, verify(page("Annonce supprimée", "9,900 DZD")))
        assertEquals(PLAUSIBLE, verify("<h1>DEEPCOOL GAMERSTORM 500W 80+ BRONZE</h1> chargement"))
    }

    @Test fun verdicts() {
        val day = 86_400_000L
        fun v(total: Int, trusted: Int, ok: Int, bad: Int, hash: String = "h", h: List<PastCheck> = emptyList()) =
            SourceVerdicts.decide(total, trusted, ok, bad, hash, 30 * day, h)
        assertEquals(SourceVerdict.NO_DATA, v(0, 0, 0, 0)); assertEquals(SourceVerdict.SUSPECT, v(10, 6, 1, 0))
        assertEquals(SourceVerdict.SUSPECT, v(10, 10, 0, 1)); assertEquals(SourceVerdict.UNPROVEN, v(10, 9, 0, 0)); assertEquals(SourceVerdict.CONFIRMED, v(10, 9, 2, 0))
        val same = listOf(PastCheck(29 * day, "h"), PastCheck(10 * day, "h"))
        assertEquals(SourceVerdict.STALE, v(10, 9, 2, 0, h = same))
        assertEquals(SourceVerdict.CONFIRMED, v(10, 9, 2, 0, h = listOf(PastCheck(29 * day, "h"), PastCheck(28 * day, "z"), PastCheck(1 * day, "h"))))
    }

    @Test fun goodsClassification() {
        assertEquals("smartphones", GoodsClassifier.classify("Oppo A78 8/256")); assertEquals("clothing", GoodsClassifier.classify("Veste karakou noir كركو أسود للبيع"))
        assertEquals("home_appliances", GoodsClassifier.classify("🔥 سخانات ماء للبيع")); assertEquals("computer_hardware", GoodsClassifier.classify("GLOWAY SSD NVME 512GB GEN3 USED"))
        assertEquals("home_appliances", GoodsClassifier.classify("بيع الثلاجة")); assertEquals("unknown", GoodsClassifier.classify("BONNE AFFAIRES"))
        assertEquals("refrigerateur a", TextNorm.normalize("Réfrigérateur À")); assertEquals("احذيه", TextNorm.normalize("أَحْذِيَة"))
    }

    @Test fun goodsDrift() {
        val rule = GoodsRule("smartphones", listOf("nokia"), listOf("coque"))
        assertTrue(rule.matches("NOKIA 105")); assertFalse(rule.matches("Coque iPhone 12"))
        fun obs(phones: Int, others: Int, h: String = "telephones") = GoodsMonitor.observe(List(phones) { "iPhone 1$it" } + List(others) { "Table basse $it" }, rule, h)
        assertEquals(90, obs(9, 1).matchPercent)
        assertTrue(GoodsMonitor.drift(obs(9, 1), obs(8, 2)).isEmpty())
        assertEquals(setOf(GoodsDrift.SECTION_CONTENT_CHANGED, GoodsDrift.DISTRIBUTION_CHANGED), GoodsMonitor.drift(obs(9, 1), obs(2, 8)))
        assertEquals(setOf(GoodsDrift.HEADING_CHANGED), GoodsMonitor.drift(obs(9, 1), obs(9, 1, "voitures")))
        assertEquals("annonces multimedia", GoodsMonitor.headingOf("<h1>144 307 annonces Multimédia</h1>"))
    }
}
