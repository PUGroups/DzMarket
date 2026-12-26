package com.dz.market.domain.calculator

import com.dz.market.domain.model.AppCurrency
import com.dz.market.domain.model.RateType
import org.jsoup.Jsoup
import org.jsoup.nodes.Element
import java.time.OffsetDateTime

/** أسعار منشورة: at وقت تحديث الموقع لها، لا وقت قراءتنا. */
data class PublishedRates(val at: Long, val rates: Map<Pair<AppCurrency, RateType>, Long>)

/**
 * صفحة أوراس لسعر العملات: كتلة «أسعار السكوار» المحدّثة مع وقتها، وتبويب «السوق الرسمي» للبنك.
 * ملف robots.txt يسمح بها، والموقع يطلب ذكره عند النقل (docs/SITES.md). ما لا يُفهم لا يُخمَّن: null.
 */
object AwrasRates {
    const val URL = "https://www.awras.com/%d8%b3%d8%b9%d8%b1-100-%d9%8a%d9%88%d8%b1%d9%88-%d8%a8%d8%a7%d9%84%d8%af%d9%8a%d9%86%d8%a7%d8%b1-%d8%a7%d9%84%d8%ac%d8%b2%d8%a7%d8%a6%d8%b1%d9%8a-%d9%81%d9%8a-%d8%a7%d9%84%d8%b3%d9%88%d9%82-%d8%a7/"
    private const val MAX_AGE = 7 * 86_400_000L
    private val sane = 50 * 10_000L..1_000 * 10_000L

    fun parse(html: String, now: Long): PublishedRates? {
        val doc = Jsoup.parse(html)
        val at = doc.selectFirst("[data-awdp=status] time")?.attr("datetime")?.let { runCatching { OffsetDateTime.parse(it).toInstant().toEpochMilli() }.getOrNull() } ?: return null
        if (now - at > MAX_AGE || at - now > 86_400_000L) return null
        fun square(c: String) = number(doc.selectFirst("[data-awdp=$c] .awdp-price bdi"))
        fun bank(flag: String) = doc.select("#official-pane li").firstOrNull { it.selectFirst("img[src*=/$flag.svg]") != null }?.selectFirst(".fw-bold")?.ownText()?.let(::number)
        val all = mapOf(
            (AppCurrency.EUR to RateType.PARALLEL) to square("eur"), (AppCurrency.USD to RateType.PARALLEL) to square("usd"),
            (AppCurrency.EUR to RateType.OFFICIAL) to bank("eu"), (AppCurrency.USD to RateType.OFFICIAL) to bank("us")
        ).mapNotNull { (k, v) -> v?.takeIf { it in sane }?.let { k to it } }.toMap()
        return PublishedRates(at, all).takeIf { all.isNotEmpty() }
    }

    /** تغيّر أكبر من الربع دفعة واحدة خطأ قراءة أو نشر أغلب الظن: لا يُقبل آلياً. */
    fun plausible(old: Long?, new: Long): Boolean = old == null || kotlin.math.abs(new - old) * 4 <= old

    private fun number(e: Element?) = e?.text()?.let(::number)
    private fun number(t: String) = DecimalInput.rateE4(t)
}
