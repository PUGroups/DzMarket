package com.dz.market.domain.extraction

import com.dz.market.domain.model.Availability
import com.dz.market.domain.util.PriceText
import kotlinx.serialization.json.*
import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import org.jsoup.nodes.Element
import java.net.URI

data class ExtractedListing(
    val title: String, val url: String, val priceMinor: Long?, val currency: String,
    val imageUrl: String?, val brand: String?, val seller: String?, val availability: Availability
)

enum class ExtractionMethod { JSON_API, JSON_LD, MICRODATA, SELECTORS, PRICE_CARDS, NONE }
data class ExtractionResult(val method: ExtractionMethod, val listings: List<ExtractedListing>)

/** طريقة اختارها المستخدم لمصدر بدل التلقائية. */
sealed interface ItemRules

/** selector الحاوية، والبقية نسبةً إليها. تقبل صفةً بعد @ مثل "img@data-src". */
data class SelectorItemRules(val container: String, val title: String?, val price: String?, val image: String? = null, val link: String? = null) : ItemRules

/**
 * يستخرج المنتجات من HTML بلا قواعد خاصة بكل موقع: بيانات schema.org (JSON-LD) أولاً، ثم microdata.
 * إن وُجدت قواعد من المستخدم فهي الأولى. لا يعمل إلا على ما يعرضه الموقع فعلاً في الصفحة.
 */
object ListingExtractor {

    fun extract(html: String, pageUrl: String, rules: ItemRules? = null, limit: Int = 200): ExtractionResult {
        if (rules is JsonItemRules) {
            val r = runCatching { JsonListingExtractor.extract(html, pageUrl, rules) }.getOrDefault(emptyList())
            return ExtractionResult(if (r.isEmpty()) ExtractionMethod.NONE else ExtractionMethod.JSON_API, r.take(limit))
        }
        val doc = runCatching { Jsoup.parse(html, pageUrl) }.getOrNull() ?: return ExtractionResult(ExtractionMethod.NONE, emptyList())
        if (rules is SelectorItemRules && rules.container.isNotBlank()) {
            val r = runCatching { bySelectors(doc, rules) }.getOrDefault(emptyList())
            if (r.isNotEmpty()) return ExtractionResult(ExtractionMethod.SELECTORS, r.take(limit))
        }
        val ld = runCatching { fromJsonLd(doc, pageUrl) }.getOrDefault(emptyList())
        if (ld.size > 1) return ExtractionResult(ExtractionMethod.JSON_LD, ld.take(limit))
        val md = runCatching { fromMicrodata(doc) }.getOrDefault(emptyList())
        if (md.size > 1) return ExtractionResult(ExtractionMethod.MICRODATA, md.take(limit))
        val cards = runCatching { PriceCardExtractor.extract(doc) }.getOrDefault(emptyList())
        // منتج واحد في JSON-LD مع عدة بطاقات = صفحة قائمة تصف منتجاً واحداً فقط: البطاقات أصدق
        if (cards.size >= 3 || (cards.isNotEmpty() && ld.isEmpty() && md.isEmpty()))
            return ExtractionResult(ExtractionMethod.PRICE_CARDS, cards.take(limit))
        if (ld.isNotEmpty()) return ExtractionResult(ExtractionMethod.JSON_LD, ld)
        if (md.isNotEmpty()) return ExtractionResult(ExtractionMethod.MICRODATA, md)
        return ExtractionResult(ExtractionMethod.NONE, emptyList())
    }

    // ---------- JSON-LD ----------
    private fun fromJsonLd(doc: Document, pageUrl: String): List<ExtractedListing> {
        val out = mutableListOf<ExtractedListing>()
        for (s in doc.select("script[type=application/ld+json]")) {
            val root = runCatching { Json.parseToJsonElement(s.data()) }.getOrNull() ?: continue
            collect(root, out, pageUrl, 0)
        }
        return out.distinctBy { it.url + "|" + it.title }
    }

    private fun collect(e: JsonElement, out: MutableList<ExtractedListing>, pageUrl: String, depth: Int) {
        if (depth > 6) return
        when (e) {
            is JsonArray -> e.forEach { collect(it, out, pageUrl, depth + 1) }
            is JsonObject -> {
                if (isProduct(e)) toListing(e, pageUrl)?.let { out += it }
                else for (k in listOf("@graph", "itemListElement", "item", "mainEntity"))
                    e[k]?.let { collect(it, out, pageUrl, depth + 1) }
            }
            else -> {}
        }
    }

    private fun isProduct(o: JsonObject): Boolean {
        val types = when (val t = o["@type"]) {
            is JsonPrimitive -> setOfNotNull(t.contentOrNull)
            is JsonArray -> t.mapNotNull { (it as? JsonPrimitive)?.contentOrNull }.toSet()
            else -> emptySet()
        }
        return types.any { it.substringAfterLast('/').substringAfterLast(':') == "Product" }
    }

    private fun toListing(o: JsonObject, pageUrl: String): ExtractedListing? {
        val name = o.str("name") ?: return null
        val rawUrl = o.str("url") ?: o.str("@id")?.takeIf { it.startsWith("http") || it.startsWith("/") } ?: pageUrl
        val offer: JsonObject? = when (val of = o["offers"]) {
            is JsonObject -> of
            is JsonArray -> of.firstOrNull { it is JsonObject } as? JsonObject
            else -> null
        }
        val priceRaw = offer?.str("price") ?: offer?.str("lowPrice") ?: (offer?.get("priceSpecification") as? JsonObject)?.str("price")
        val avail = offer?.str("availability").orEmpty()
        return ExtractedListing(
            title = name.take(300),
            url = abs(pageUrl, rawUrl),
            priceMinor = priceRaw?.let(PriceText::parseMachine),
            currency = offer?.str("priceCurrency")?.uppercase() ?: "DZD",
            imageUrl = imageOf(o["image"])?.let { abs(pageUrl, it) },
            brand = when (val b = o["brand"]) { is JsonPrimitive -> b.contentOrNull; is JsonObject -> b.str("name"); else -> null },
            seller = (offer?.get("seller") as? JsonObject)?.str("name"),
            availability = when {
                "InStock" in avail -> Availability.IN_STOCK
                "OutOfStock" in avail || "SoldOut" in avail -> Availability.OUT_OF_STOCK
                "Limited" in avail -> Availability.LIMITED
                else -> Availability.UNKNOWN
            }
        )
    }

    private fun imageOf(e: JsonElement?): String? = when (e) {
        is JsonPrimitive -> e.contentOrNull
        is JsonArray -> e.firstNotNullOfOrNull { imageOf(it) }
        is JsonObject -> e.str("url") ?: e.str("contentUrl")
        else -> null
    }

    private fun JsonObject.str(k: String): String? = (this[k] as? JsonPrimitive)?.contentOrNull?.trim()?.ifBlank { null }

    private fun abs(base: String, u: String): String = runCatching { URI(base).resolve(u).toString() }.getOrDefault(u)

    // ---------- microdata ----------
    private fun fromMicrodata(doc: Document): List<ExtractedListing> =
        doc.select("[itemtype*=\"schema.org/Product\"]").mapNotNull { el ->
            val name = el.selectFirst("[itemprop=name]")?.let { it.attr("content").ifBlank { it.text() } }?.trim()
            if (name.isNullOrBlank()) return@mapNotNull null
            val priceEl = el.selectFirst("[itemprop=price]")
            // content قيمة آلية (schema.org)، أما النص الظاهر فيُقرأ كما يكتبه الموقع للزوار
            val price = priceEl?.attr("content")?.ifBlank { null }?.let(PriceText::parseMachine)
                ?: priceEl?.text()?.let(PriceText::parse)
            val cur = el.selectFirst("[itemprop=priceCurrency]")?.let { it.attr("content").ifBlank { it.text() } }?.trim()?.uppercase()
            ExtractedListing(
                title = name.take(300),
                url = el.selectFirst("a[href]")?.absUrl("href")?.ifBlank { null } ?: doc.location(),
                priceMinor = price,
                currency = cur?.ifBlank { null } ?: "DZD",
                imageUrl = ImageFinder.of(el),
                brand = null, seller = null, availability = Availability.UNKNOWN
            )
        }.distinctBy { it.url + "|" + it.title }

    // ---------- selectors من المستخدم ----------
    private fun bySelectors(doc: Document, r: SelectorItemRules): List<ExtractedListing> =
        doc.select(r.container).mapNotNull { el ->
            val title = (pick(el, r.title)?.let { (e, a) -> if (a == null) e.text() else e.attr(a) } ?: el.selectFirst("h1,h2,h3,h4,a")?.text())?.trim()
            if (title.isNullOrBlank()) return@mapNotNull null
            val priceText = pick(el, r.price)?.let { (e, a) -> if (a == null) e.clone().also { c -> c.select("del,s,strike").remove() }.text() else e.attr(a) }
            // عدة أسعار في العنصر (قبل التخفيض وبعده): الأدنى. وبلا selector: أول سعر مكتوب بعملته
            val priced = PriceText.findPriced(priceText ?: el.clone().also { c -> c.select("del,s,strike").remove() }.text())
            val found = if (priceText != null) priced.minByOrNull { it.minor } else priced.firstOrNull()
            ExtractedListing(
                title = title.take(300),
                url = (pick(el, r.link)?.first?.let { if (it.hasAttr("href")) it else it.selectFirst("a[href]") } ?: el.takeIf { it.hasAttr("href") } ?: el.selectFirst("a[href]"))
                    ?.absUrl("href")?.ifBlank { null } ?: doc.location(),
                priceMinor = found?.minor ?: priceText?.let(PriceText::parse),
                currency = found?.currency ?: PriceText.currencyOrDefault(priceText.orEmpty()),
                imageUrl = pick(el, r.image)?.let { (e, a) -> if (a == null) ImageFinder.ofElement(e) else ImageFinder.ofAttr(e, a) } ?: ImageFinder.of(el),
                brand = null, seller = null, availability = Availability.UNKNOWN
            )
        }.distinctBy { it.url + "|" + it.title }

    private fun pick(card: Element, rule: String?): Pair<Element, String?>? {
        if (rule.isNullOrBlank()) return null
        val css = rule.substringBeforeLast('@').trim(); val attr = rule.substringAfterLast('@', "").trim().ifEmpty { null }
        val e = if (css.isEmpty()) card else card.selectFirst(css)
        return e?.let { it to attr }
    }
}
