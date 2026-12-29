package com.nendo.argosy.ui.screens.home

import com.nendo.argosy.domain.model.HomeColumnTheme
import com.nendo.argosy.domain.model.HomeLayoutKind
import com.nendo.argosy.domain.model.HomeSectionKey
import com.nendo.argosy.domain.model.HomeSections
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HomeRecommendationsRowTest {

    private fun game(id: Long) = HomeGameUi(
        id = id,
        title = "Game $id",
        platformId = 7,
        platformSlug = "snes",
        platformDisplayName = "SNES",
        platformShortName = "SNES",
        coverPath = null,
        backgroundPath = null,
        developer = null,
        releaseYear = null,
        genre = null,
        isFavorite = false,
        isDownloaded = true,
        isRommGame = true,
        isSteamGame = false,
        needsInstall = false
    )

    private fun home(
        layout: HomeLayoutKind,
        showRecommendations: Boolean,
        row: HomeRow = HomeRow.Continue,
        focusedIndex: Int = 0
    ) = HomeUiState(
        layoutKind = layout,
        currentRow = row,
        focusedGameIndex = focusedIndex,
        recentGames = listOf(game(1), game(2)),
        recommendedGames = listOf(game(11), game(12), game(13)),
        favoriteGames = listOf(game(21)),
        sections = if (showRecommendations) HomeSections() else picksHidden
    )

    private val picksHidden = HomeSections(hidden = setOf(HomeSectionKey.theme(HomeColumnTheme.RECOMMENDATIONS)))

    @Test
    fun `the picks row stands on the carousel and the games layout while switched on`() {
        listOf(HomeLayoutKind.CAROUSEL, HomeLayoutKind.AUTO_GRID).forEach { layout ->
            assertTrue(layout.name, HomeRow.Recommendations in home(layout, showRecommendations = true).availableRows)
        }
    }

    @Test
    fun `switching the picks row off removes it from the carousel and the games layout`() {
        listOf(HomeLayoutKind.CAROUSEL, HomeLayoutKind.AUTO_GRID).forEach { layout ->
            val rows = home(layout, showRecommendations = false).availableRows

            assertFalse(layout.name, HomeRow.Recommendations in rows)
            assertEquals(layout.name, listOf(HomeRow.Continue, HomeRow.Favorites), rows)
        }
    }

    @Test
    fun `a switched off picks row holds no games even while the cursor names it`() {
        val state = home(HomeLayoutKind.CAROUSEL, showRecommendations = false, row = HomeRow.Recommendations)

        assertTrue(state.currentItems.isEmpty())
        assertEquals(null, state.focusedGame)
    }

    @Test
    fun `switching the picks row off under the cursor moves it to the first row on offer`() {
        val before = home(
            HomeLayoutKind.CAROUSEL,
            showRecommendations = true,
            row = HomeRow.Recommendations,
            focusedIndex = 2
        )

        val after = before.copy(sections = picksHidden).leavingWithdrawnRow(before)

        assertEquals(HomeRow.Continue, after.currentRow)
        assertEquals(0, after.focusedGameIndex)
        assertEquals(1L, after.focusedGame?.id)
    }

    @Test
    fun `switching the picks row off elsewhere leaves the cursor where it is`() {
        val before = home(
            HomeLayoutKind.AUTO_GRID,
            showRecommendations = true,
            row = HomeRow.Favorites,
            focusedIndex = 0
        )

        val after = before.copy(sections = picksHidden).leavingWithdrawnRow(before)

        assertEquals(HomeRow.Favorites, after.currentRow)
        assertEquals(21L, after.focusedGame?.id)
    }

    @Test
    fun `a row not yet on offer before the change is left alone`() {
        val before = home(HomeLayoutKind.CAROUSEL, showRecommendations = true, row = HomeRow.Steam)

        val after = before.copy(sections = picksHidden).leavingWithdrawnRow(before)

        assertEquals(HomeRow.Steam, after.currentRow)
    }
}
