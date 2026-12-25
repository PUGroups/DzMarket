package com.dz.market.domain.market

import com.dz.market.domain.quality.TextNorm

/** سعر رآه التطبيق فعلاً في متجر. */
data class SeenPrice(val title: String, val minor: Long, val currency: String, val site: String, val seenAt: Long, val url: String)

data class ReferencePrice(
    val currency: String, val offers: Int, val sites: Int,
    val minMinor: Long, val medianMinor: Long, val maxMinor: Long,
    val cheapest: SeenPrice, val newestAt: Long
) {
    /** عرض واحد أو متجر واحد لا يكفي لنقول «سعر السوق». */
    val solid: Boolean get() = offers >= 3 && sites >= 2
}

/** السعر المرجعي لمنتج: من الأسعار المرصودة وحدها، دون تقدير أو تعبئة ناقص. */
object ReferencePrices {
    const val MAX_AGE = 30L * 24 * 3600 * 1000

    /** "coque iPhone 13" ليست iPhone 13: الملحقات تُستبعد إلا إذا بحث عنها المستخدم. */
    private val accessories = listOf(
        "coque", "coques", "housse", "etui", "pochette", "cable", "chargeur", "adaptateur", "protection", "protecteur", "verre", "support", "batterie", "bracelet",
        "ecran de rechange", "piece", "pieces", "filtre", "sac", "case", "cover", "charger", "screen protector",
        "كفر", "حافظه", "غطاء", "شاحن", "كابل", "حمايه", "سوار", "بطاريه", "قطع غيار"
    )

    private fun has(text: String, word: String) = " $text ".contains(" $word ")

    fun compute(query: String, seen: List<SeenPrice>, now: Long): ReferencePrice? {
        val q = TextNorm.normalize(query)
        val excluded = accessories.map(TextNorm::normalize).filterNot { has(q, it) }
        val hits = seen.filter { s ->
            now - s.seenAt <= MAX_AGE && s.minor > 0 && TitleMatch.matches(query, s.title) &&
                TextNorm.normalize(s.title).let { t -> excluded.none { has(t, it) } }
        }
        // لا نخلط العملات: الأكثر حضوراً، والدينار عند التساوي
        val (currency, items) = hits.groupBy { it.currency }.entries.maxWithOrNull(compareBy({ it.value.size }, { it.key == "DZD" })) ?: return null
        val sorted = items.sortedBy { it.minor }; val n = sorted.size
        return ReferencePrice(
            currency, n, items.map { it.site }.distinct().size, sorted.first().minor,
            if (n % 2 == 1) sorted[n / 2].minor else (sorted[n / 2 - 1].minor + sorted[n / 2].minor) / 2,
            sorted.last().minor, sorted.first(), items.maxOf { it.seenAt }
        )
    }
}
