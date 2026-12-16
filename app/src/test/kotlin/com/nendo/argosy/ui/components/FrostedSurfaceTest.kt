package com.nendo.argosy.ui.components

import androidx.compose.ui.graphics.Color
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FrostedSurfaceTest {
    @Test
    fun `status pill disappears only when every status item is hidden`() {
        val hidden = StatusBarItems(clock = false, battery = false, network = false)
        assertFalse(hasStatusBarContent(hidden, scrapingArtwork = false))
        assertTrue(hasStatusBarContent(hidden.copy(clock = true), scrapingArtwork = false))
        assertTrue(hasStatusBarContent(hidden.copy(battery = true), scrapingArtwork = false))
        assertTrue(hasStatusBarContent(hidden.copy(network = true), scrapingArtwork = false))
        assertTrue(hasStatusBarContent(hidden, scrapingArtwork = true))
    }

    @Test
    fun `compact status bar follows its preference and adds no content of its own`() {
        val prefs = com.nendo.argosy.data.preferences.UserPreferences(
            display = com.nendo.argosy.data.preferences.DisplayPreferences(compactStatusBar = true)
        )
        assertTrue(statusBarItemsOf(prefs).compact)
        assertFalse(statusBarItemsOf(prefs.copy(display = prefs.display.copy(compactStatusBar = false))).compact)
        val hidden = StatusBarItems(clock = false, battery = false, network = false, compact = true)
        assertFalse(hasStatusBarContent(hidden, scrapingArtwork = false))
    }

    @Test
    fun `frosted content chooses readable foreground at both contrast extremes`() {
        assertEquals(Color.White, contrastingFrostedContent(Color.Black))
        assertEquals(Color.Black, contrastingFrostedContent(Color.White))
        assertEquals(Color.Black, contrastingFrostedContent(Color.Yellow))
        assertEquals(Color.White, contrastingFrostedContent(Color.Blue))
    }
}
