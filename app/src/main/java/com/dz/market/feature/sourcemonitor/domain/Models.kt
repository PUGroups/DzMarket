package com.dz.market.feature.sourcemonitor.domain

import kotlinx.serialization.Serializable

enum class ValueType { PRICE, TEXT, URL, IMAGE }
enum class Severity { INFO, MINOR, MAJOR, CRITICAL }
enum class ChangeType {
    BLOCKED, HTTP_ERROR, ROBOTS_DISALLOWED, ROBOTS_CHANGED, REDIRECTED,
    SELECTOR_BROKEN, SELECTOR_DEGRADED, LAYOUT_CHANGED, CLASSES_CHANGED,
    SCRIPTS_CHANGED, GENERATOR_CHANGED, DATA_SCHEMA_CHANGED, CONTENT_SHRUNK,
    EXTRACTION_BROKEN, EXTRACTION_METHOD_CHANGED,
    TERMS_FORBIDDEN, PRICE_MISMATCH, DATA_SUSPECT, GOODS_TYPE_CHANGED, SECTION_CHANGED
}

/** قاعدة استخراج (CSS selector) نتوقع أن تعطي نتائج صحيحة دائماً. */
data class SelectorRule(
    val name: String,
    val css: String,
    val attr: String? = null,
    val type: ValueType = ValueType.TEXT
)

@Serializable
data class SelectorResult(val matchCount: Int, val validCount: Int)

@Serializable
data class PageSnapshot(
    val sourceId: String,
    val url: String,
    val takenAt: Long,
    val httpStatus: Int,
    val finalUrl: String,
    val bodyLength: Int,
    val skeletonHash: String,
    val pathSet: Set<String>,
    val classSet: Set<String>,
    val scriptHosts: Set<String>,
    val jsonLdKeys: Set<String>,
    val embeddedJsonKeys: Set<String>,
    val generator: String?,
    val blockSignal: String?,
    val robotsHash: String?,
    val selectorResults: Map<String, SelectorResult>,
    val extractedCount: Int = 0,
    val extractionMethod: String? = null
)

data class ChangeFinding(val type: ChangeType, val severity: Severity, val message: String)
