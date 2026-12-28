package com.nendo.argosy.ui.components

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class StatusBarItemsTest {

    @Test
    fun `a narrow screen draws the compact bar`() {
        assertTrue(StatusBarItems().fitting(widthUnits = 387).compact)
        assertTrue(StatusBarItems().fitting(widthUnits = 479).compact)
    }

    @Test
    fun `a wider screen follows the player's setting`() {
        assertFalse(StatusBarItems().fitting(widthUnits = 480).compact)
        assertTrue(StatusBarItems(compact = true).fitting(widthUnits = 1280).compact)
    }

    @Test
    fun `a narrow screen keeps what the player chose to show`() {
        val chosen = StatusBarItems(clock = false, network = true)

        assertEquals(chosen.copy(compact = true), chosen.fitting(widthUnits = 387))
    }
}
