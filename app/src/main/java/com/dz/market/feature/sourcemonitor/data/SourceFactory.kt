package com.dz.market.feature.sourcemonitor.data

import com.dz.market.feature.sourcemonitor.domain.FetchMethod
import com.dz.market.feature.sourcemonitor.domain.SelectorRule
import com.dz.market.feature.sourcemonitor.domain.SourceInput
import java.util.UUID

fun SelectorRuleEntity.toRule() = SelectorRule(name, css, attr, type)
private fun SourceInput.rows(id: String) = rules().map { SelectorRuleEntity(sourceId = id, name = it.name, css = it.css, attr = it.attr, type = it.type) }

/** يُنشئ مصدراً (صفحة تُراقَب) مع قواعده. */
suspend fun SourceMonitorDao.createSource(i: SourceInput, marketplaceId: String?): String {
    val slug = i.name.lowercase().replace(Regex("[^a-z0-9]+"), "_").trim('_').ifBlank { "src" }
    val id = slug + "_" + UUID.randomUUID().toString().take(6)
    saveConfig(
        MonitoredSourceEntity(
            sourceId = id, name = i.name.trim(), url = i.url.trim(), renderJs = i.method == FetchMethod.JS, intervalHours = i.intervalHours, enabled = i.enabled,
            waitSelector = i.wait.trim().ifEmpty { null }, marketplaceId = marketplaceId
        ), i.rows(id), restart = false
    )
    return id
}

suspend fun SourceMonitorDao.inputOf(s: MonitoredSourceEntity): SourceInput =
    SourceInput.of(s.name, s.url, s.renderJs, s.waitSelector, s.intervalHours, s.enabled, rules(s.sourceId).map { it.toRule() })

/** يعيد true إن تغيّرت طريقة الجلب: تُنسى اللقطة القديمة حتى لا يُحسب تعديل المستخدم تغييراً في الموقع. */
suspend fun SourceMonitorDao.updateSource(id: String, i: SourceInput, marketIdFor: suspend (String) -> String?): Boolean {
    val s = source(id) ?: return false
    val old = inputOf(s)
    val new = s.copy(name = i.name.trim(), url = i.url.trim(), renderJs = i.method == FetchMethod.JS, waitSelector = i.wait.trim().ifEmpty { null }, intervalHours = i.intervalHours, enabled = i.enabled)
    val restart = new.url != s.url || new.renderJs != s.renderJs || new.waitSelector != s.waitSelector || i.rules() != old.rules()
    saveConfig(
        if (!restart) new else new.copy(lastCheckedAt = null, marketplaceId = if (SourceFetcher.sameSite(new.url, s.url)) s.marketplaceId else marketIdFor(new.url)),
        i.rows(id), restart
    )
    return restart
}
