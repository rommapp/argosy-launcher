package com.nendo.argosy.ui.screensaver

import com.nendo.argosy.data.local.entity.GameListItem
import com.nendo.argosy.domain.model.ScreensaverGames
import com.nendo.argosy.domain.model.ScreensaverSettings
import com.nendo.argosy.domain.model.forScreensaver
import io.mockk.every
import io.mockk.mockk
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

class ScreensaverTest {

    private fun game(
        id: Long,
        platform: String = "snes",
        downloaded: Boolean = false,
        favorite: Boolean = false,
        hidden: Boolean = false,
        played: Long? = null
    ) = mockk<GameListItem> {
        every { this@mockk.id } returns id
        every { platformSlug } returns platform
        every { isDownloaded } returns downloaded
        every { packageName } returns null
        every { isFavorite } returns favorite
        every { isHidden } returns hidden
        every { lastPlayed } returns played?.let(Instant::ofEpochSecond)
    }

    private val library = listOf(
        game(1, downloaded = true, played = 10),
        game(2, favorite = true),
        game(3, platform = "gba", downloaded = true, favorite = true, played = 20),
        game(4, downloaded = true, favorite = true, hidden = true, played = 30)
    )

    private fun shown(settings: ScreensaverSettings, collection: Set<Long>? = null) =
        library.forScreensaver(settings, collection).map { it.id }

    @Test
    fun `filters combine and a hidden game never shows`() {
        assertEquals(listOf(1L, 2L, 3L), shown(ScreensaverSettings()))
        assertEquals(listOf(1L, 3L), shown(ScreensaverSettings(games = ScreensaverGames.DOWNLOADED)))
        assertEquals(listOf(3L, 1L), shown(ScreensaverSettings(games = ScreensaverGames.RECENT)))
        assertEquals(listOf(3L), shown(ScreensaverSettings(games = ScreensaverGames.FAVORITES, platformSlugs = setOf("gba"))))
        assertEquals(listOf(2L), shown(ScreensaverSettings(platformSlugs = setOf("snes")), collection = setOf(2, 3, 4)))
        assertEquals(emptyList<Long>(), shown(ScreensaverSettings(), collection = emptySet()))
    }

    @Test
    fun `it holds the screen on until its sleep time, or for good, and never while it is off`() {
        val minute = 60_000L
        val settings = ScreensaverSettings(startAfterMinutes = 2, sleepAfterMinutes = 5)

        assertTrue(settings.holdsScreen(0))
        assertTrue(settings.holdsScreen(7 * minute - 1))
        assertFalse(settings.holdsScreen(7 * minute))
        assertTrue(settings.copy(sleepAfterMinutes = ScreensaverSettings.NEVER).holdsScreen(900 * minute))
        assertFalse(ScreensaverSettings().holdsScreen(0))
    }

    @Test
    fun `the text goes in the calmest corner of what the screen shows of a picture`() {
        val width = 64
        val height = 36
        val noisyExcept = { quietLeft: Boolean, quietTop: Boolean ->
            IntArray(width * height) { index ->
                val x = index % width
                val y = index / width
                val isQuiet = (x < 38) == quietLeft && (y < 16) == quietTop
                if (isQuiet || (x + y) % 2 == 0) 0xFF202020.toInt() else 0xFFF0F0F0.toInt()
            }
        }

        assertEquals(ScreenCorner.TOP_LEFT, calmestCorner(cornerBusyness(noisyExcept(true, true), width, height, 16f / 9), null))
        assertEquals(ScreenCorner.BOTTOM_LEFT, calmestCorner(cornerBusyness(noisyExcept(true, false), width, height, 16f / 9), null))
    }

    @Test
    fun `corners that are about as calm take turns, and a clearly calmer one always wins`() {
        val even = mapOf(
            ScreenCorner.TOP_LEFT to 5f, ScreenCorner.TOP_RIGHT to 6f, ScreenCorner.BOTTOM_LEFT to 40f, ScreenCorner.BOTTOM_RIGHT to 50f
        )

        assertEquals(ScreenCorner.TOP_LEFT, calmestCorner(even, null))
        assertEquals(ScreenCorner.TOP_RIGHT, calmestCorner(even, ScreenCorner.TOP_LEFT))
        assertEquals(ScreenCorner.TOP_LEFT, calmestCorner(even + (ScreenCorner.TOP_RIGHT to 30f), ScreenCorner.TOP_LEFT))
    }

    @Test
    fun `Android gets its own screen timeout to sleep, and none where that is never`() {
        assertTrue(waitForAndroidMs(60_000) > 60_000)
        assertEquals(0L, waitForAndroidMs(Int.MAX_VALUE.toLong()))
    }

    @Test
    fun `small pictures are left out only where enough sharp ones are found`() {
        val sharp = List(8) { 1280 }

        assertEquals(null, minArtWidthFor(emptyList()))
        assertEquals(0, minArtWidthFor(listOf(320, 480, 1280)))
        assertEquals(0, minArtWidthFor(sharp.drop(1) + List(30) { 320 }))
        assertTrue(minArtWidthFor(sharp + List(30) { 320 })!! in 641..1280)
    }

    @Test
    fun `the card turns at every edge and never leaves the field`() {
        val card = BouncingCard(10f, 10f)
        var meetings = 0
        repeat(4_000) {
            if (card.move(0.1f, 100, 60)) meetings++
            assertTrue(card.x in 0..100 && card.y in 0..60)
        }

        assertTrue(meetings > 100)
    }

    @Test
    fun `a field no larger than the card keeps it still`() {
        val card = BouncingCard(0f, 0f)
        repeat(50) { card.move(0.1f, 0, 0) }

        assertEquals(0 to 0, card.x to card.y)
    }
}
