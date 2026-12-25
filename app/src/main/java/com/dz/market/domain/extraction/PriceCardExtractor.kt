package com.dz.market.domain.extraction

import com.dz.market.domain.model.Availability
import com.dz.market.domain.util.PriceText
import org.jsoup.nodes.Document
import org.jsoup.nodes.Element
import java.util.IdentityHashMap

/**
 * استخراج بلا أسماء classes: نجد كل سعر مكتوب مع عملته، ثم نصعد إلى أكبر حاوية لا تضم سعراً آخر = بطاقة المنتج.
 * يصمد أمام إعادة التصميم لأنه لا يعتمد على CSS. السعر المشطوب والقيمة صفر (سلة فارغة) يُتجاهلان.
 */
object PriceCardExtractor {
    private const val HEADINGS = "h1,h2,h3,h4,h5,h6"
    private val badges = setOf(
        "vente", "services", "service", "location", "emploi", "vidéo", "video", "neuf", "occasion", "nouveau", "promo", "promotion",
        "en stock", "rupture de stock", "prix négociable", "ajouter aux favoris", "ajouter au panier", "voir", "détails", "partager", "gif", "add to collection", "add to cart", "new", "sale",
        "اتصال", "إتصال", "التوصيل متوفر", "جديد", "مستعمل", "عرض", "بيع"
    )

    fun extract(doc: Document): List<ExtractedListing> {
        val body = doc.clone().also { it.setBaseUri(doc.baseUri()) }.body()
        body.select("script,style,noscript,template,nav,footer,del,s,strike,[role=deletion]").remove()
        // نص لقارئ الشاشة يكرر السعر القديم والجديد ("Le prix initial était : …") في متاجر WooCommerce
        body.select(".screen-reader-text,.visually-hidden,.sr-only").filter { PriceText.findPriced(it.text()).isNotEmpty() }.forEach { it.remove() }
        // السعر القديم المشطوب بـ CSS يجاور الجديد في صندوق صغير: نعدّهما منتجاً واحداً
        val groups = priceElements(body).groupByTo(LinkedHashMap()) { priceBox(it, body) }
        if (groups.size < 2) return emptyList()

        val count = IdentityHashMap<Element, Int>()
        for (g in groups.keys) { var e: Element? = g; while (e != null) { count[e] = (count[e] ?: 0) + 1; e = e.parent() } }
        val cards = groups.keys.map { g ->
            var card = g
            while (true) { val up = card.parent() ?: break; if (up === body || count[up] != 1) break; card = up }
            card
        }
        val candidates = groups.keys.zip(cards).map { (g, c) -> titleCandidates(c, g) }
        // نص يتكرر في بطاقات كثيرة ("Add to collection"، "En stock") زر أو شارة وليس اسم منتج
        val repeated = candidates.flatMap { it.toSet() }.groupingBy { it }.eachCount().filterValues { it >= 3 && it * 10 > cards.size * 3 }.keys

        return groups.entries.mapIndexedNotNull { i, (_, prices) ->
            val card = cards[i]
            val title = candidates[i].firstOrNull { it !in repeated } ?: return@mapIndexedNotNull null
            val all = prices.map { PriceText.findPriced(it.text()).first() }
            val priced = all.filter { it.currency == all[0].currency }.minBy { it.minor }
            ExtractedListing(
                title = title.take(300), url = urlOf(card, title) ?: doc.location(),
                priceMinor = priced.minor, currency = priced.currency,
                imageUrl = card.selectFirst("img")?.let { it.absUrl("src").ifBlank { it.absUrl("data-src") } }?.ifBlank { null },
                brand = null, seller = null, availability = Availability.UNKNOWN
            )
        }.distinctBy { it.url + "|" + it.title }
    }

    /** أكبر حاوية حول السعر لا تضم إلا أسعاراً وكلمات قليلة مثل "En stock". */
    private fun priceBox(price: Element, body: Element): Element {
        var box = price
        while (true) {
            val up = box.parent() ?: break
            val t = up.text()
            if (up === body || t.length > 60 || up.selectFirst(HEADINGS) != null) break
            val found = PriceText.findPriced(t)
            if (found.size > 3 || t.count { it.isLetter() } - found.size * 3 > 12) break
            if (found.size > 1) box = up else { if (up.children().size > 1 && t.length > found.sumOf { it.length } + 12) break; box = up }
        }
        return if (PriceText.findPriced(box.text()).size > 1) box else price
    }

    /** أصغر عنصر نصّه سعر واحد مع عملته (مع هامش قصير مثل "≈ 1 million"). */
    fun priceElements(root: Element): List<Element> {
        val out = mutableListOf<Element>()
        fun visit(e: Element): Boolean {
            var inside = false
            for (c in e.children()) if (visit(c)) inside = true
            if (inside) return true
            val t = e.text()
            if (t.length > 60) return false
            val found = PriceText.findPriced(t)
            if (found.size != 1 || found[0].minor == 0L || t.length - found[0].length > 24) return false
            out.add(e)
            return true
        }
        visit(root)
        return out
    }

    private fun titleCandidates(card: Element, price: Element): List<String> {
        val skip = price.allElements.toSet()
        val heading = card.select(HEADINGS).map { it.text().trim() }
        val leaves = card.allElements.filter { it !in skip }.map { it.ownText().trim() }
        val attrs = card.select("a[title],a[aria-label],button[aria-label],img[alt]").flatMap { e -> listOf("title", "aria-label", "alt").map { e.attr(it).trim() } }
        return (heading + leaves + attrs).filter(::looksLikeTitle)
    }

    private fun looksLikeTitle(s: String) =
        s.count { it.isLetter() } >= 3 && s.lowercase() !in badges && PriceText.findPriced(s).isEmpty()

    private fun urlOf(card: Element, title: String): String? {
        val heading = card.selectFirst(HEADINGS)
        val candidates = listOfNotNull(
            heading?.selectFirst("a[href]"), heading?.closest("a[href]"), card.closest("a[href]"),
            card.select("a[href]").firstOrNull { title in it.text() }, card.selectFirst("a[href]")
        )
        return candidates.firstNotNullOfOrNull { a -> a.absUrl("href").takeIf { it.startsWith("http") } }
    }
}
