package com.nendo.argosy.ui.screens.home.retro

import com.nendo.argosy.ui.retro.RETRO_BOTTOM_BAR_HEIGHT
import com.nendo.argosy.ui.retro.RetroCardSize
import com.nendo.argosy.ui.retro.RetroLaunchSpot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RetroHomeSpotsTest {

    private val stripBottom = 56

    @Test
    fun `a 360 pixel tall screen has the drawn layout`() {
        val spots = RetroHomeSpots(360)

        assertEquals(RetroCardSize.NORMAL, spots.size)
        assertEquals(listOf(56, 191, 275, 306), listOf(spots.titleTop, spots.cardsCenter, spots.listTop, spots.hintsTop))
        assertTrue(spots.movesAside)
    }

    @Test
    fun `an upright screen has large cards, with everything between the platforms and the buttons`() {
        listOf(640, 720, 800, 960).forEach { height ->
            val spots = RetroHomeSpots(height)

            assertEquals(RetroCardSize.TALL, spots.size)
            assertTrue("$height", spots.titleTop >= stripBottom)
            assertTrue("$height", spots.titleTop + RETRO_TITLE_HEIGHT <= spots.cardsCenter - spots.size.height / 2)
            assertTrue("$height", spots.cardsCenter + spots.size.height / 2 <= spots.listTop)
            assertTrue("$height", spots.listTop + RETRO_TINY_LIST_HEIGHT <= spots.hintsTop)
            assertTrue("$height", spots.hintsTop < height - RETRO_BOTTOM_BAR_HEIGHT)
        }
    }

    @Test
    fun `the title of a starting game stands clear of its cover`() {
        listOf(360, 480, 640, 800).forEach { height ->
            val spot = RetroLaunchSpot(height)
            val coverTop = spot.cardCenter - spot.size.height / 2 + 5

            assertTrue("$height", spot.titleTop > 0)
            assertTrue("$height", spot.titleTop + 35 <= coverTop + (spot.size.height - 31 - spot.size.cover.height) / 2)
        }
    }
}
