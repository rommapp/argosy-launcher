package com.nendo.argosy.ui.screens.home

import androidx.compose.ui.graphics.Color
import com.nendo.argosy.domain.model.PresentationStat
import com.nendo.argosy.domain.model.VideoOverlayPart
import com.nendo.argosy.domain.model.VideoOverlayStyle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HomeVideoCaptionTest {

    private val everything = VideoOverlayStyle(hiddenParts = emptySet(), hiddenStats = emptySet())

    @Test
    fun `a row fact that repeats the platform shows once`() {
        val details = videoCaptionDetails(everything, null, "Wii U", "Wii U", 2012, null, null)

        assertEquals(listOf("Wii U", "2012"), details)
    }

    @Test
    fun `the facts line follows platform, row fact, year, genre, developer`() {
        val details = videoCaptionDetails(
            everything, "Recent", "Wii", "Added today", 2011, "Platform, Adventure", "HAL Laboratory"
        )

        assertEquals(listOf("Wii", "Added today", "2011", "Platform", "HAL Laboratory"), details)
    }

    @Test
    fun `hidden parts and stats leave the facts line`() {
        val style = everything
            .withPart(VideoOverlayPart.PLATFORM, false)
            .withPart(VideoOverlayPart.ROW_NAME, false)
            .withStat(PresentationStat.RELEASE_YEAR, false)

        val details = videoCaptionDetails(style, "Recent", "Wii", "Added today", 2011, "Platform", "HAL Laboratory")

        assertEquals(listOf("Platform", "HAL Laboratory"), details)
    }

    @Test
    fun `a platform row does not repeat its name in the facts line`() {
        val details = videoCaptionDetails(everything, "Wii U", "Wii U", "Not played yet", 2012, null, null)

        assertEquals(listOf("Not played yet", "2012"), details)
    }

    @Test
    fun `the platform comes back when the row name is hidden`() {
        val style = everything.withPart(VideoOverlayPart.ROW_NAME, false)

        val details = videoCaptionDetails(style, "Wii U", "Wii U", "Not played yet", 2012, null, null)

        assertEquals(listOf("Wii U", "2012"), details)
    }

    @Test
    fun `blank values are skipped`() {
        assertTrue(videoCaptionDetails(everything, null, " ", null, null, "", "  ").isEmpty())
    }

    @Test
    fun `every stat the game has shows when nothing is hidden`() {
        val badges = badgesFor(everything)

        assertEquals(listOf("82%", "8/10", "4/10", "3/95", "9h", "2h played", "1-4"), badges)
    }

    @Test
    fun `hidden stats leave the badges`() {
        val style = everything
            .withStat(PresentationStat.ACHIEVEMENTS, false)
            .withStat(PresentationStat.TIME_TO_BEAT, false)
            .withStat(PresentationStat.PLAYERS, false)

        assertEquals(listOf("82%", "8/10", "4/10", "2h played"), badgesFor(style))
    }

    @Test
    fun `a game with no play time shows no play time badge`() {
        val badges = videoCaptionBadges(
            everything, game().copy(playTimeMinutes = 0), null, "0m played", Color.White, Color.White
        ).map { it.label }

        assertTrue(badges.none { it.endsWith("played") })
    }

    @Test
    fun `a long description pages down, stops at the end, then returns to the top`() {
        assertEquals(40, nextDescriptionOffset(value = 0, max = 100, page = 40))
        assertEquals(80, nextDescriptionOffset(value = 40, max = 100, page = 40))
        assertEquals(100, nextDescriptionOffset(value = 80, max = 100, page = 40))
        assertEquals(0, nextDescriptionOffset(value = 100, max = 100, page = 40))
    }

    @Test
    fun `a description that fits stays put`() {
        assertEquals(0, nextDescriptionOffset(value = 0, max = 0, page = 40))
    }

    private fun badgesFor(style: VideoOverlayStyle): List<String> =
        videoCaptionBadges(style, game(), "9h", "2h played", Color.White, Color.White).map { it.label }

    private fun game() = HomeGameUi(
        id = 1L,
        title = "Kirby's Return to Dream Land",
        platformId = 1L,
        platformSlug = "wii",
        platformDisplayName = "Wii",
        platformShortName = "Wii",
        coverPath = null,
        backgroundPath = null,
        developer = "HAL Laboratory",
        releaseYear = 2011,
        genre = "Platform",
        isFavorite = false,
        isDownloaded = true,
        rating = 82f,
        userRating = 8,
        userDifficulty = 4,
        achievementCount = 95,
        earnedAchievementCount = 3,
        playTimeMinutes = 120,
        players = "1-4"
    )

    @Test
    fun `the caption names a row in full where the breadcrumb shortens it`() {
        val nes = HomePlatformUi(
            id = 1,
            slug = "nes",
            name = "Nintendo Entertainment System",
            shortName = "NES",
            displayName = "NES",
            logoPath = null
        )
        val state = HomeUiState(platforms = listOf(nes))
        val pinned = HomeRow.PinnedRegular(pinId = 1, collectionId = 2, name = "Couch Co-op Night")

        assertEquals("Nintendo Entertainment System", state.captionLabelFor(HomeRow.Platform(0)))
        assertEquals("Couch Co-op Night", state.captionLabelFor(pinned))
        assertEquals("Steam", state.captionLabelFor(HomeRow.Steam))
    }

    @Test
    fun `rows worded the same every time carry their own full caption name`() {
        val fixedRows = listOf(
            HomeRow.Continue, HomeRow.Recommendations, HomeRow.Favorites, HomeRow.ContinueWatching, HomeRow.NextUp
        )

        fixedRows.forEach { row ->
            assertNotNull(row.captionLabelRes)
            assertNotEquals(row.shortLabelRes, row.captionLabelRes)
            assertEquals("", HomeUiState().captionLabelFor(row))
        }
    }
}
