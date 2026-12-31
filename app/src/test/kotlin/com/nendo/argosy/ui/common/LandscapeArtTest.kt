package com.nendo.argosy.ui.common

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LandscapeArtTest {

    @Test
    fun `wide art fills the screen`() {
        assertTrue(fillsLandscape(1280, 720))
        assertTrue(fillsLandscape(1280, 800))
        assertTrue(fillsLandscape(1920, 620))
    }

    @Test
    fun `console screenshots and stacked screens do not`() {
        assertFalse(fillsLandscape(320, 240))
        assertFalse(fillsLandscape(1280, 960))
        assertFalse(fillsLandscape(480, 720))
        assertFalse(fillsLandscape(745, 419))
    }

    @Test
    fun `a file that is not a picture does not`() {
        assertFalse(fillsLandscape(-1, -1))
        assertFalse(fillsLandscape(1280, 0))
    }
}
