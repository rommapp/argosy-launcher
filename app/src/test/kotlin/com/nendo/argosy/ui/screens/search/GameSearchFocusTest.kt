package com.nendo.argosy.ui.screens.search

import com.nendo.argosy.data.model.GameButtonAction
import com.nendo.argosy.ui.components.AppLaunchTarget
import com.nendo.argosy.ui.gameoptions.GameOptionId
import com.nendo.argosy.ui.gameoptions.buildGameOptions
import com.nendo.argosy.ui.screens.common.GamePlayRows
import com.nendo.argosy.ui.screens.home.HomeGameUi
import com.nendo.argosy.ui.screens.stream.StreamOffer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GameSearchFocusTest {

    private fun game(id: Long, isFavorite: Boolean = false) = SearchResultUi.Game(
        key = "game:$id",
        title = "Game $id",
        gameId = id,
        card = HomeGameUi(
            id = id,
            title = "Game $id",
            platformId = 1,
            platformSlug = "snes",
            platformDisplayName = "SNES",
            platformShortName = "SNES",
            coverPath = null,
            backgroundPath = null,
            developer = null,
            releaseYear = null,
            genre = null,
            isFavorite = isFavorite,
            isDownloaded = true
        )
    )

    private fun games(count: Int) = (1..count).map { game(it.toLong()) }

    private fun landing(recents: Int, played: Int, focus: Int = SearchViewModel.SEARCH_FIELD_INDEX) = SearchUiState(
        query = "",
        recentSearches = (1..recents).map { "query $it" },
        recentGames = games(played),
        columns = 5,
        focusedIndex = focus
    )

    private fun results(count: Int, focus: Int = SearchViewModel.SEARCH_FIELD_INDEX) = SearchUiState(
        query = "tide",
        recentSearches = listOf("zelda"),
        gameResults = games(count),
        columns = 5,
        focusedIndex = focus
    )

    @Test
    fun `a negative stop is the field`() {
        val stops = gameSearchStops(-1, recentCount = 3)

        assertTrue(stops.fieldFocused)
        assertEquals(-1, stops.focusedRecent)
        assertEquals(-1, stops.focusedGame)
    }

    @Test
    fun `stops count the recent searches and then the games`() {
        assertEquals(GameSearchStops(false, 2, -1), gameSearchStops(2, recentCount = 3))
        assertEquals(GameSearchStops(false, -1, 0), gameSearchStops(3, recentCount = 3))
        assertEquals(GameSearchStops(false, -1, 4), gameSearchStops(4, recentCount = 0))
    }

    @Test
    fun `the recent searches are one row`() {
        val state = landing(recents = 3, played = 7)

        assertEquals(FocusTarget.Stop(1), moveAcross(state.focusRegions, 0, FocusMove.RIGHT))
        assertEquals(FocusTarget.Stop(1), moveAcross(state.focusRegions, 2, FocusMove.LEFT))
        assertEquals(FocusTarget.Boundary, moveAcross(state.focusRegions, 2, FocusMove.RIGHT))
        assertEquals(FocusTarget.Boundary, moveAcross(state.focusRegions, 0, FocusMove.LEFT))
        assertEquals(FocusTarget.Field, moveAcross(state.focusRegions, 1, FocusMove.UP))
    }

    @Test
    fun `down from a recent search enters the first cover and up returns to the row`() {
        val state = landing(recents = 3, played = 7)

        assertEquals(FocusTarget.Stop(3), moveAcross(state.focusRegions, 1, FocusMove.DOWN))
        assertEquals(FocusTarget.Stop(0), moveAcross(state.focusRegions, 5, FocusMove.UP))
    }

    @Test
    fun `the covers are a grid five across`() {
        val state = results(count = 11)

        assertEquals(FocusTarget.Stop(5), moveAcross(state.focusRegions, 0, FocusMove.DOWN))
        assertEquals(FocusTarget.Stop(10), moveAcross(state.focusRegions, 5, FocusMove.DOWN))
        assertEquals(FocusTarget.Stop(10), moveAcross(state.focusRegions, 9, FocusMove.DOWN))
        assertEquals(FocusTarget.Boundary, moveAcross(state.focusRegions, 10, FocusMove.DOWN))
        assertEquals(FocusTarget.Boundary, moveAcross(state.focusRegions, 4, FocusMove.RIGHT))
        assertEquals(FocusTarget.Boundary, moveAcross(state.focusRegions, 5, FocusMove.LEFT))
        assertEquals(FocusTarget.Field, moveAcross(state.focusRegions, 3, FocusMove.UP))
    }

    @Test
    fun `a running query hides the recent searches and shows the results`() {
        val state = results(count = 4, focus = 2)

        assertTrue(state.shownRecents.isEmpty())
        assertEquals(4, state.shownGames.size)
        assertEquals(3L, state.focusedGame?.gameId)
    }

    @Test
    fun `the landing shows the recent searches over the recently played games`() {
        val state = landing(recents = 2, played = 3, focus = 3)

        assertEquals(2, state.shownRecents.size)
        assertEquals(3, state.shownGames.size)
        assertEquals(2L, state.focusedGame?.gameId)
        assertNull(state.copy(focusedIndex = 1).focusedGame)
        assertNull(state.copy(focusedIndex = SearchViewModel.SEARCH_FIELD_INDEX).focusedGame)
    }

    @Test
    fun `focus past the last stop falls back to the last one and to the field when none are left`() {
        val state = landing(recents = 2, played = 3, focus = 4)

        assertEquals(4, state.withFocusClamped().focusedIndex)
        assertEquals(2, state.copy(recentGames = games(1)).withFocusClamped().focusedIndex)
        assertEquals(
            SearchViewModel.SEARCH_FIELD_INDEX,
            state.copy(recentGames = emptyList(), recentSearches = emptyList()).withFocusClamped().focusedIndex
        )
    }

    @Test
    fun `a favorite change reaches the game in both lists and no other`() {
        val state = SearchUiState(query = "tide", gameResults = games(2), recentGames = games(2))

        val flipped = state.withFavorite(gameId = 2, isFavorite = true)

        assertTrue(flipped.gameResults[1].card.isFavorite)
        assertTrue(flipped.recentGames[1].card.isFavorite)
        assertFalse(flipped.gameResults[0].card.isFavorite)
        assertFalse(flipped.withFavorite(gameId = 2, isFavorite = false).gameResults[1].card.isFavorite)
    }

    @Test
    fun `a result offers play, details, favorite and add to collection and nothing a list cannot run`() {
        val context = searchGameOptionsContext(game(1).card, GameButtonAction.PLAY, isRunning = false)
        val ids = buildGameOptions(context).map { it.id }

        assertEquals(
            listOf(GameOptionId.PLAY, GameOptionId.DETAILS, GameOptionId.FAVORITE, GameOptionId.ADD_TO_COLLECTION),
            ids
        )
    }

    @Test
    fun `a result offers stream, play on each screen and active variant when the game can use them`() {
        val playRows = GamePlayRows(
            stream = StreamOffer(containerLabel = "Box", isLive = false),
            screens = listOf(AppLaunchTarget(displayId = 0, number = 1), AppLaunchTarget(displayId = 7, number = 2)),
            hasSiblingGroup = true
        )
        val context = searchGameOptionsContext(game(1).card, GameButtonAction.PLAY, isRunning = false, playRows = playRows)

        assertEquals(
            listOf(
                GameOptionId.PLAY,
                GameOptionId.DETAILS,
                GameOptionId.STREAM,
                GameOptionId.PLAY_ON_DISPLAY,
                GameOptionId.PLAY_ON_DISPLAY,
                GameOptionId.FAVORITE,
                GameOptionId.ADD_TO_COLLECTION,
                GameOptionId.ACTIVE_VARIANT
            ),
            buildGameOptions(context).map { it.id }
        )
    }

    @Test
    fun `leaving the keyboard for a result lands focus on it in the grid`() {
        val state = results(count = 4).copy(showKeyboard = true, previewFocused = true, previewIndex = 1)

        val left = state.leavingKeyboardFor(2)

        assertFalse(left.showKeyboard)
        assertFalse(left.previewFocused)
        assertEquals(3L, left.focusedGame?.gameId)
    }

    @Test
    fun `a running result offers resume in place of play`() {
        val context = searchGameOptionsContext(game(1).card, GameButtonAction.DETAILS, isRunning = true)
        val ids = buildGameOptions(context).map { it.id }

        assertEquals(
            listOf(GameOptionId.RESUME, GameOptionId.DETAILS, GameOptionId.FAVORITE, GameOptionId.ADD_TO_COLLECTION),
            ids
        )
    }

    @Test
    fun `the grid is five across beside the pane and left to the width without it`() {
        assertEquals(5, gameSearchFixedColumns(paneAllowed = true))
        assertNull(gameSearchFixedColumns(paneAllowed = false))
    }
}
