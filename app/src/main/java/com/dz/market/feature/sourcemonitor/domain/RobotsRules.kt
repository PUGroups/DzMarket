package com.dz.market.feature.sourcemonitor.domain

/**
 * قراءة robots.txt حسب RFC 9309: مجموعات بعدة User-agent، الرموز * و$، أطول قاعدة تفوز، وAllow يفوز عند التساوي.
 * إن وُجدت مجموعة باسم التطبيق فهي وحدها السارية، وإلا مجموعة *.
 */
object RobotsRules {
    private class Rule(val pattern: String, val allow: Boolean)

    fun allows(robots: String, pathAndQuery: String, agent: String = "DZMarketIntelligence"): Boolean {
        val own = mutableListOf<Rule>()
        val any = mutableListOf<Rule>()
        var ownFound = false
        var agents = mutableListOf<String>()
        var inRules = false
        for (raw in robots.removePrefix("\uFEFF").lines()) {
            val line = raw.substringBefore('#').trim()
            if (':' !in line) continue
            val key = line.substringBefore(':').trim().lowercase()
            val value = line.substringAfter(':').trim()
            when (key) {
                "user-agent" -> {
                    if (inRules) { agents = mutableListOf(); inRules = false }
                    agents += value.lowercase()
                    if (value.equals(agent, ignoreCase = true)) ownFound = true
                }
                "allow", "disallow" -> {
                    inRules = true
                    if (value.isEmpty()) continue
                    val rule = Rule(value, key == "allow")
                    if (agent.lowercase() in agents) own += rule
                    if ("*" in agents) any += rule
                }
            }
        }
        val path = pathAndQuery.ifBlank { "/" }
        return (if (ownFound) own else any)
            .filter { matches(it.pattern, path) }
            .maxWithOrNull(compareBy<Rule>({ it.pattern.length }, { it.allow }))
            ?.allow ?: true
    }

    /** مطابقة جشعة بلا regex: لا يمكن لملف robots خبيث أن يعلّق التطبيق. */
    private fun matches(pattern: String, path: String): Boolean {
        val anchored = pattern.endsWith("$")
        val parts = pattern.removeSuffix("$").split('*')
        if (!path.startsWith(parts.first())) return false
        var pos = parts.first().length
        if (parts.size == 1) return !anchored || pos == path.length
        for (part in parts.subList(1, parts.size - 1)) {
            val i = path.indexOf(part, pos)
            if (i < 0) return false
            pos = i + part.length
        }
        val last = parts.last()
        return if (anchored) path.length - last.length >= pos && path.endsWith(last) else path.indexOf(last, pos) >= 0
    }
}
