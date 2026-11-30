package com.nendo.argosy.ui.components

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GameTileArtTest {

    @Test
    fun `a tile without a chosen picture draws the game's art, badge and shape`() {
        val art = gameTileArt(customCoverPath = null, useBoxArt = true)

        assertTrue(art.drawsBoxArt)
        assertTrue(art.showsPlatformBadge)
        assertNull(art.shapePicturePath)
    }

    @Test
    fun `a chosen picture hides the platform badge of the game behind it`() {
        val art = gameTileArt(customCoverPath = "/sdcard/Pictures/link.png", useBoxArt = false)

        assertFalse(art.showsPlatformBadge)
    }

    @Test
    fun `a chosen picture replaces the 3D box even when box art is on`() {
        val art = gameTileArt(customCoverPath = "/sdcard/Pictures/link.png", useBoxArt = true)

        assertFalse(art.drawsBoxArt)
    }

    @Test
    fun `a fitted tile takes the chosen picture's shape, not the hidden cover's`() {
        val art = gameTileArt(customCoverPath = "/sdcard/Pictures/link.png", useBoxArt = true)

        assertEquals("/sdcard/Pictures/link.png", art.shapePicturePath)
    }

    @Test
    fun `box art stays off when the surface has it off`() {
        assertFalse(gameTileArt(customCoverPath = null, useBoxArt = false).drawsBoxArt)
    }
}
