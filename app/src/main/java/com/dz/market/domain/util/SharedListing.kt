package com.dz.market.domain.util

/** نص مُشارَك من تطبيق آخر: رابط الإعلان، وعنوانه وسعره إن كُتبا في النص. لا يُفتح الرابط آلياً. */
data class SharedListing(val url: String?, val title: String, val price: String, val currency: String) {
    companion object {
        private val link = Regex("""https?://\S+""")

        fun parse(text: String?, subject: String?): SharedListing? {
            val body = text.orEmpty().trim()
            val url = link.find(body)?.value?.trimEnd('.', ',', ')', ']', '»')
            val rest = body.replace(link, " ").lines().map { it.trim() }.filter { it.isNotEmpty() }
            val title = (subject?.trim()?.ifEmpty { null } ?: rest.firstOrNull().orEmpty()).take(200)
            if (url == null && title.isEmpty()) return null
            val price = PriceText.findPriced(rest.joinToString("\n")).firstOrNull()
            return SharedListing(url, title, price?.let { MoneyFormat.toInput(it.minor) }.orEmpty(), price?.currency ?: "DZD")
        }
    }
}
