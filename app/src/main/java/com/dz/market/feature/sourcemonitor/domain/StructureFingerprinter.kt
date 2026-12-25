package com.dz.market.feature.sourcemonitor.domain

import com.dz.market.domain.extraction.ImageFinder
import kotlinx.serialization.json.*
import org.jsoup.Jsoup
import org.jsoup.nodes.Element
import java.net.URI
import java.security.MessageDigest

object StructureFingerprinter {

    private val blockMarkers = listOf(
        "cf-challenge" to "Cloudflare challenge", "just a moment..." to "Cloudflare challenge",
        "g-recaptcha" to "reCAPTCHA", "hcaptcha" to "hCaptcha", "px-captcha" to "PerimeterX",
        "access denied" to "Access Denied", "are you a robot" to "Bot check"
    )
    private val priceRegex = Regex("""\d[\d\s.,\u00A0]*""")

    fun detectBlock(status: Int, html: String): String? {
        if (status == 403 || status == 429 || status == 503) return "HTTP $status"
        val lower = html.take(60_000).lowercase()
        return blockMarkers.firstOrNull { lower.contains(it.first) }?.second
    }

    fun build(
        sourceId: String, url: String, status: Int, finalUrl: String, html: String,
        rules: List<SelectorRule>, robotsText: String?, now: Long = System.currentTimeMillis()
    ): PageSnapshot {
        val doc = Jsoup.parse(html, finalUrl)
        val paths = sortedSetOf<String>()
        doc.body()?.let { walk(it, "body", 0, paths) }

        val classes = doc.select("[class]").flatMap { it.classNames() }
            .filter { isStableClass(it) }.toSortedSet()

        val hosts = doc.select("script[src]").mapNotNull {
            runCatching { URI(it.absUrl("src")).host }.getOrNull()
        }.toSortedSet()

        val ld = sortedSetOf<String>()
        doc.select("script[type=application/ld+json]").forEach { collectJsonKeys(it.data(), "ld", ld) }
        val emb = sortedSetOf<String>()
        doc.select("script#__NEXT_DATA__, script#__NUXT_DATA__").forEach { collectJsonKeys(it.data(), "emb", emb) }

        val results = rules.associate { r ->
            // selector كتبه المستخدم: الخاطئ أو الفارغ لا يوقف الفحص
            val els = if (r.css.isBlank()) emptyList() else runCatching { doc.select(r.css).toList() }.getOrDefault(emptyList())
            r.name to SelectorResult(els.size, els.count { isValid(extract(it, r), r.type) })
        }
        return PageSnapshot(
            sourceId, url, now, status, finalUrl, html.length, sha(paths.joinToString("|")),
            paths, classes, hosts, ld, emb,
            doc.select("meta[name=generator]").attr("content").ifBlank { null },
            detectBlock(status, html), robotsText?.let { sha(it) }, results
        )
    }

    /** للمصادر التي لها API رسمي: بصمة مفاتيح JSON. */
    fun buildFromJson(sourceId: String, url: String, status: Int, body: String, now: Long = System.currentTimeMillis()): PageSnapshot {
        val keys = sortedSetOf<String>()
        collectJsonKeys(body, "api", keys)
        return PageSnapshot(sourceId, url, now, status, url, body.length, sha(keys.joinToString("|")),
            emptySet(), emptySet(), emptySet(), emptySet(), keys, null,
            if (status == 403 || status == 429) "HTTP $status" else null, null, emptyMap())
    }

    private fun walk(el: Element, prefix: String, depth: Int, out: MutableSet<String>) {
        if (depth > 7) return
        for (c in el.children()) {
            if (c.tagName() in setOf("script", "style", "svg", "noscript")) continue
            val p = "$prefix>${c.tagName()}"
            out += p
            walk(c, p, depth + 1, out)
        }
    }

    // نتجاهل الأسماء المولّدة تلقائياً (css-1a2b3c, sc-xxx, jss123) لأنها تتغير مع كل بناء.
    private fun isStableClass(c: String) =
        c.length in 3..30 && !c.startsWith("css-") && !c.startsWith("sc-") &&
            !c.startsWith("jss") && !Regex("\\d{3,}").containsMatchIn(c) &&
            !(c.any { it.isDigit() } && c.any { it.isUpperCase() })

    private fun extract(el: Element, r: SelectorRule) = when {
        r.attr != null -> el.attr(r.attr)
        r.type == ValueType.IMAGE -> ImageFinder.ofElement(el).orEmpty()
        r.type == ValueType.URL -> (if (el.hasAttr("href")) el else el.selectFirst("a[href]"))?.absUrl("href").orEmpty()
        else -> el.text()
    }.trim()

    private fun isValid(v: String, t: ValueType) = when (t) {
        ValueType.PRICE -> priceRegex.containsMatchIn(v)
        ValueType.URL -> v.startsWith("http") || v.startsWith("/")
        ValueType.IMAGE -> v.isNotBlank()
        ValueType.TEXT -> v.isNotBlank()
    }

    private fun collectJsonKeys(raw: String, prefix: String, out: MutableSet<String>) {
        val el = runCatching { Json.parseToJsonElement(raw) }.getOrNull() ?: return
        fun rec(e: JsonElement, p: String, d: Int) {
            if (d > 5) return
            when (e) {
                is JsonObject -> e.forEach { (k, v) -> out += "$p.$k"; rec(v, "$p.$k", d + 1) }
                is JsonArray -> e.firstOrNull()?.let { rec(it, "$p[]", d + 1) }
                else -> {}
            }
        }
        rec(el, prefix, 0)
    }

    fun sha(s: String): String =
        MessageDigest.getInstance("SHA-256").digest(s.toByteArray()).joinToString("") { "%02x".format(it) }.take(16)
}
