package com.dz.market.domain.quality

import androidx.annotation.StringRes
import com.dz.market.R
import com.dz.market.domain.extraction.ExtractedListing
import com.dz.market.domain.extraction.ListingExtractor
import com.dz.market.domain.extraction.PriceCardExtractor
import com.dz.market.domain.util.PriceText
import org.jsoup.Jsoup

/** حكم على سعر إعلان واحد. لا يُحفظ في التاريخ إلا السعر الموثوق. */
enum class ListingQuality(@StringRes val labelRes: Int, val trusted: Boolean) {
    UNCHECKED(R.string.q_unchecked, true),
    /** سعر معقول لكن لم يُطابَق بعد مع صفحة الإعلان. */
    PLAUSIBLE(R.string.q_plausible, true),
    /** فتح التطبيق صفحة الإعلان نفسها ووجد السعر ذاته. */
    CONFIRMED(R.string.q_confirmed, true),
    NO_PRICE(R.string.q_no_price, false),
    /** "1 دج" أو "111111": قيمة للفت الانتباه وليست سعراً. */
    PLACEHOLDER(R.string.q_placeholder, false),
    /** "25.90 دج": على الأغلب 25 900، ولا نصحّحها بالتخمين. */
    AMBIGUOUS(R.string.q_ambiguous, false),
    SUSPICIOUS_CHANGE(R.string.q_change, false),
    MISMATCH(R.string.q_mismatch, false)
}

/** حكم على المصدر كله بعد كل فحص. */
enum class SourceVerdict(@StringRes val labelRes: Int) {
    CONFIRMED(R.string.v_confirmed), UNPROVEN(R.string.v_unproven), STALE(R.string.v_stale),
    SUSPECT(R.string.v_suspect), NO_DATA(R.string.v_no_data)
}

object PriceSanity {
    private const val MIN_DZD = 2_000L // 20 دج

    fun check(priceMinor: Long?, currency: String, previousMinor: Long? = null): ListingQuality {
        if (priceMinor == null) return ListingQuality.NO_PRICE
        if (currency == "DZD") {
            if (priceMinor < 100_000 && priceMinor % 100 != 0L) return ListingQuality.AMBIGUOUS
            if (priceMinor < MIN_DZD) return ListingQuality.PLACEHOLDER
        }
        val digits = (priceMinor / 100).toString()
        if (digits.length >= 4 && (digits.toSet().size == 1 || "123456789".startsWith(digits))) return ListingQuality.PLACEHOLDER
        if (previousMinor != null && previousMinor > 0 && (priceMinor >= previousMinor * 5 || priceMinor * 5 <= previousMinor))
            return ListingQuality.SUSPICIOUS_CHANGE
        return ListingQuality.PLAUSIBLE
    }
}

/** يطابق إعلاناً من القائمة مع صفحته الخاصة. */
object DetailVerifier {
    fun verify(html: String, url: String, title: String, priceMinor: Long, currency: String): ListingQuality {
        val doc = Jsoup.parse(html, url)
        val text = TextNorm.normalize(doc.title() + " " + doc.body().text())
        val words = TextNorm.normalize(title).split(' ').filter { it.length >= 3 }.distinct()
        // صفحة لا تذكر المنتج (محذوف، خطأ، تحميل ناقص) لا تثبت شيئاً ولا تنفيه
        if (words.isEmpty() || words.count { it in text } * 2 < words.size) return ListingQuality.PLAUSIBLE
        val found = PriceCardExtractor.priceElements(doc.body()).flatMap { PriceText.findPriced(it.text()) }
            .filter { it.currency == currency }.map { it.minor }.toMutableSet()
        PriceText.findPriced(doc.body().text()).filter { it.currency == currency }.mapTo(found) { it.minor }
        ListingExtractor.extract(html, url).listings.filter { it.currency == currency }.mapNotNullTo(found) { it.priceMinor }
        found.remove(0L)
        return when {
            found.isEmpty() -> ListingQuality.PLAUSIBLE
            priceMinor in found -> ListingQuality.CONFIRMED
            else -> ListingQuality.MISMATCH
        }
    }
}

data class PastCheck(val checkedAt: Long, val contentHash: String)

object SourceVerdicts {
    private const val STALE_MS = 14L * 24 * 60 * 60 * 1000

    /** [history] الفحوص السابقة من الأحدث إلى الأقدم. */
    fun decide(
        total: Int, trusted: Int, confirmed: Int, mismatched: Int, contentHash: String, now: Long, history: List<PastCheck>
    ): SourceVerdict {
        if (total == 0) return SourceVerdict.NO_DATA
        if (mismatched > confirmed || trusted * 10 < total * 7) return SourceVerdict.SUSPECT
        val sameSince = history.takeWhile { it.contentHash == contentHash }.lastOrNull()?.checkedAt
        if (sameSince != null && now - sameSince >= STALE_MS) return SourceVerdict.STALE
        return if (confirmed > 0) SourceVerdict.CONFIRMED else SourceVerdict.UNPROVEN
    }

    fun contentKey(items: List<ExtractedListing>): String =
        items.map { "${it.url}|${it.title}|${it.priceMinor}|${it.currency}" }.sorted().joinToString("\n")
}
