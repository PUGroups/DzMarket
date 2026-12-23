package com.dz.market.feature.sourcemonitor

import com.dz.market.feature.sourcemonitor.domain.*
import org.junit.Assert.*
import org.junit.Test

class ChangeDetectorTest {
    private val rules = listOf(SelectorRule("price", ".price", type = ValueType.PRICE))
    private fun snap(html: String, status: Int = 200) =
        StructureFingerprinter.build("s", "https://x.dz/list", status, "https://x.dz/list", html, rules, null, 0)

    private val old = """<html><body><div class="list"><div class="card"><span class="price">45 000 DA</span></div>
        <div class="card"><span class="price">12 500 DA</span></div></div></body></html>"""

    @Test fun identicalPages_noFindings() =
        assertTrue(ChangeDetector.compare(snap(old), snap(old)).isEmpty())

    @Test fun renamedPriceClass_isCritical() {
        val new = old.replace("class=\"price\"", "class=\"amount\"")
        val f = ChangeDetector.compare(snap(old), snap(new))
        assertTrue(f.any { it.type == ChangeType.SELECTOR_BROKEN && it.severity == Severity.CRITICAL })
    }

    @Test fun captchaPage_reportedAsBlocked_notBypassed() {
        val f = ChangeDetector.compare(snap(old), snap("<html><body>Just a moment...</body></html>", 200))
        assertTrue(f.any { it.type == ChangeType.BLOCKED })
    }

    @Test fun http403_isBlocked() =
        assertTrue(ChangeDetector.compare(snap(old), snap("", 403)).any { it.type == ChangeType.BLOCKED })

    @Test fun generatedClassNamesIgnored() {
        val a = snap("<body><div class='css-1a2b3c card'>x</div></body>")
        assertFalse(a.classSet.any { it.startsWith("css-") })
    }
}
