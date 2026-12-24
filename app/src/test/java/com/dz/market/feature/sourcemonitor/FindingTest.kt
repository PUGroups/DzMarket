package com.dz.market.feature.sourcemonitor

import com.dz.market.R
import com.dz.market.feature.sourcemonitor.domain.Finding
import org.junit.Assert.assertEquals
import org.junit.Test

class FindingTest {
    private fun show(s: String) = Finding.render(s) { id, a -> "$id:" + a.joinToString("|") }

    @Test fun storedCodeIsTranslatedWhenShown() =
        assertEquals("${R.string.find_extract_drop}:\u206820\u2069|\u20683\u2069", show(Finding.EXTRACT_DROP.text(20, 3)))

    @Test fun missingValueShowsDash() = assertEquals("${R.string.find_heading}:\u2068—\u2069|\u2068A\u2069", show(Finding.HEADING.text(null, "A")))

    @Test fun oldArabicMessageStaysAsIs() = assertEquals("تعذّر تحميل الصفحة", show("تعذّر تحميل الصفحة"))
}
