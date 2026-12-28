package com.nendo.argosy.ui.primitives

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HeaderActionsTest {

    @Test
    fun `labels stay while the whole title fits beside them`() {
        assertTrue(headerActionsKeepLabels(titleWidth = 80, labelledWidth = 200, gap = 8, available = 288))
    }

    @Test
    fun `labels go before the title is cut`() {
        assertFalse(headerActionsKeepLabels(titleWidth = 80, labelledWidth = 200, gap = 8, available = 287))
    }
}
