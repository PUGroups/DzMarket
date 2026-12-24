package com.dz.market.feature.sourcemonitor.data

import com.dz.market.feature.sourcemonitor.domain.ValueType
import java.util.UUID

/**
 * يُنشئ مصدراً (صفحة تُراقَب) مع قواعده. الـ selectors الاختيارية للاستخراج:
 * itemCss حاوية المنتج، titleCss وpriceCss نسبةً إلى الحاوية. بدونها يقرأ التطبيق بيانات schema.org تلقائياً.
 */
suspend fun SourceMonitorDao.createSource(
    name: String, url: String, marketplaceId: String?, renderJs: Boolean, waitSelector: String?,
    itemCss: String, titleCss: String, priceCss: String
): String {
    val slug = name.lowercase().replace(Regex("[^a-z0-9]+"), "_").trim('_').ifBlank { "src" }
    val id = slug + "_" + UUID.randomUUID().toString().take(6)
    upsertSource(
        MonitoredSourceEntity(
            sourceId = id, name = name.trim(), url = url.trim(), renderJs = renderJs,
            waitSelector = waitSelector?.trim()?.ifBlank { null }, marketplaceId = marketplaceId
        )
    )
    if (itemCss.isNotBlank()) {
        insertRule(SelectorRuleEntity(sourceId = id, name = "item", css = itemCss.trim()))
        if (titleCss.isNotBlank()) insertRule(SelectorRuleEntity(sourceId = id, name = "item.title", css = titleCss.trim()))
        if (priceCss.isNotBlank()) insertRule(SelectorRuleEntity(sourceId = id, name = "item.price", css = priceCss.trim(), type = ValueType.PRICE))
    }
    return id
}
