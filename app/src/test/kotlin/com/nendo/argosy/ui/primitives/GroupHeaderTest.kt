package com.nendo.argosy.ui.primitives

import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.Locale

class GroupHeaderTest {

    @Test
    fun aLatinLabelIsSetInCapitals() {
        assertEquals("CACHES & SYSTEM", groupHeaderLabel("Caches & System", Locale.ENGLISH))
    }

    @Test
    fun capitalsFollowTheLocaleRules() {
        assertEquals("LİBRARY", groupHeaderLabel("library", Locale.forLanguageTag("tr")))
        assertEquals("LIBRARY", groupHeaderLabel("library", Locale.ENGLISH))
    }

    @Test
    fun aScriptWithoutCapitalsIsLeftAsWritten() {
        val japanese = "設定"
        assertEquals(japanese, groupHeaderLabel(japanese, Locale.JAPANESE))
    }
}
