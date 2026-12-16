package com.nendo.argosy.ui.screens.gamedetail.components

import com.nendo.argosy.ui.primitives.valueFitsBesideLabel
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ValueFitsBesideLabelTest {

    @Test
    fun `a label and value that fit the row sit side by side`() {
        assertTrue(valueFitsBesideLabel(labelWidth = 200, valueWidth = 100, rowWidth = 400, gap = 16))
    }

    @Test
    fun `a short value stays beside a long label that wraps`() {
        assertTrue(valueFitsBesideLabel(labelWidth = 900, valueWidth = 150, rowWidth = 400, gap = 16))
    }

    @Test
    fun `a value wider than half the row moves under a label it cannot share the row with`() {
        assertFalse(valueFitsBesideLabel(labelWidth = 300, valueWidth = 250, rowWidth = 400, gap = 16))
    }

    @Test
    fun `exactly filling the row still counts as fitting`() {
        assertTrue(valueFitsBesideLabel(labelWidth = 284, valueWidth = 100, rowWidth = 400, gap = 16))
    }
}
