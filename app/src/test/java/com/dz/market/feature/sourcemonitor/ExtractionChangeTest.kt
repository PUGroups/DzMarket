package com.dz.market.feature.sourcemonitor

import com.dz.market.feature.sourcemonitor.domain.*
import org.junit.Assert.*
import org.junit.Test

class ExtractionChangeTest {
    private val base = StructureFingerprinter.build(
        "s", "https://x.dz/list", 200, "https://x.dz/list", "<html><body><div>x</div></body></html>", emptyList(), null, 0
    )
    private fun withEx(n: Int, m: String) = base.copy(extractedCount = n, extractionMethod = m)

    @Test fun extractionDropsToZero_isCritical() {
        val f = ChangeDetector.compare(withEx(20, "JSON_LD"), withEx(0, "NONE"))
        assertTrue(f.any { it.type == ChangeType.EXTRACTION_BROKEN && it.severity == Severity.CRITICAL })
    }

    @Test fun extractionHalved_isMajor() {
        val f = ChangeDetector.compare(withEx(20, "JSON_LD"), withEx(5, "JSON_LD"))
        assertTrue(f.any { it.type == ChangeType.EXTRACTION_BROKEN && it.severity == Severity.MAJOR })
    }

    @Test fun methodChange_isMinor() {
        val f = ChangeDetector.compare(withEx(20, "JSON_LD"), withEx(20, "SELECTORS"))
        assertTrue(f.any { it.type == ChangeType.EXTRACTION_METHOD_CHANGED && it.severity == Severity.MINOR })
        assertTrue(f.none { it.type == ChangeType.EXTRACTION_BROKEN })
    }

    @Test fun neverExtracted_noFinding() =
        assertTrue(ChangeDetector.compare(withEx(0, "NONE"), withEx(0, "NONE")).isEmpty())
}
