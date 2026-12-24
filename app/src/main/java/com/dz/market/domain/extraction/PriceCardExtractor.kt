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
        "en stock", "rupture de stock", "prix négociable", "ajouter aux favoris", "ajouter au panier", "voir", "détails", "partager",
        "اتصال", "إتصال", "التوصيل متوفر", "جديد", "مستعمل", "عرض", "بيع"
    )

    fun extract(doc: Document): List<ExtractedListing> {
        val body = doc.clone().also { it.setBaseUri(doc.baseUri()) }.body()
        body.select("script,style,noscript,template,nav,footer,del,s,strike,[role=deletion]").remove()
        val prices = priceElements(body)
        if (prices.size < 2) return emptyList()

        val count = IdentityHashMap<Element, Int>()
        for (p in prices) { var e: Element? = p; while (e != null) { count[e] = (count[e] ?: 0) + 1; e = e.parent() } }

        return prices.mapNotNull { p ->
            var card = p
            while (true) { val up = card.parent() ?: break; if (up === body || count[up] != 1) break; card = up }
            val priced = PriceText.findPriced(p.text()).first()
            val title = titleOf(card, p) ?: return@mapNotNull null
            ExtractedListing(
                title = title.take(300), url = urlOf(card, title) ?: doc.location(),
                priceMinor = priced.minor, currency = priced.currency,
                imageUrl = card.selectFirst("img")?.let { it.absUrl("src").ifBlank { it.absUrl("data-src") } }?.ifBlank { null },
                brand = null, seller = null, availability = Availability.UNKNOWN
            )
        }.distinctBy { it.url + "|" + it.title }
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

    private fun titleOf(card: Element, price: Element): String? {
        card.selectFirst(HEADINGS)?.text()?.trim()?.takeIf(::looksLikeTitle)?.let { return it }
        val skip = price.allElements.toSet()
        card.allElements.firstOrNull { it !in skip && looksLikeTitle(it.ownText().trim()) }?.let { return it.ownText().trim() }
        return card.select("a[title],a[aria-label],button[aria-label],img[alt]").firstNotNullOfOrNull { e ->
            listOf("title", "aria-label", "alt").map { e.attr(it).trim() }.firstOrNull(::looksLikeTitle)
        }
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
