package com.nendo.argosy

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ArgosyActivityLiveWallpaperOfferTest {

    @Test
    fun `the offer waits until setup is done`() {
        assertFalse(isLiveWallpaperOfferDue(isLiveActive = false, wasOffered = false, needsSetup = true))
        assertTrue(isLiveWallpaperOfferDue(isLiveActive = false, wasOffered = false, needsSetup = false))
    }

    @Test
    fun `the offer is made once and never while the wallpaper is already on`() {
        assertFalse(isLiveWallpaperOfferDue(isLiveActive = false, wasOffered = true, needsSetup = false))
        assertFalse(isLiveWallpaperOfferDue(isLiveActive = true, wasOffered = false, needsSetup = false))
    }
}
