package com.nendo.argosy.data.preferences

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class VideoWallpaperTest {

    @Test
    fun `an unset or unknown style reads as full screen`() {
        assertEquals(VideoWallpaperStyle.FULL_SCREEN, VideoWallpaperStyle.fromString(null))
        assertEquals(VideoWallpaperStyle.FULL_SCREEN, VideoWallpaperStyle.fromString("SIDEWAYS"))
    }

    @Test
    fun `an unset or unknown dimming level reads as medium`() {
        assertEquals(VideoWallpaperDim.MEDIUM, VideoWallpaperDim.fromString(null))
        assertEquals(VideoWallpaperDim.MEDIUM, VideoWallpaperDim.fromString("BLINDING"))
    }

    @Test
    fun `every style and dimming level reads back from its stored name`() {
        VideoWallpaperStyle.entries.forEach { assertEquals(it, VideoWallpaperStyle.fromString(it.name)) }
        VideoWallpaperDim.entries.forEach { assertEquals(it, VideoWallpaperDim.fromString(it.name)) }
    }

    @Test
    fun `dimming levels darken in order and never hide the video`() {
        val alphas = VideoWallpaperDim.entries.map { it.alpha }

        assertEquals(alphas.sorted(), alphas)
        assertEquals(alphas.distinct(), alphas)
        assertTrue(alphas.all { it > 0f && it < 1f })
    }
}
