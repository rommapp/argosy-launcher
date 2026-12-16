package com.nendo.argosy.ui.screens.gamedetail

import com.nendo.argosy.R
import com.nendo.argosy.ui.detail.DetailZone
import com.nendo.argosy.ui.gameoptions.GameOptionGroup
import com.nendo.argosy.ui.gameoptions.GameOptionId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GameDetailLayoutStateTest {

    private val manual = GameDocument("manual.pdf", "Manual", "manual")

    @Test
    fun `a game with nothing else has one rail row and the three buttons`() {
        val layout = GameDetailUiState().detailLayout

        assertEquals(listOf(DetailSection.OVERVIEW), layout.sections)
        assertEquals(listOf(OverviewStop.PLAY, OverviewStop.FAVORITE, OverviewStop.OPTIONS), layout.overviewStops)
    }

    @Test
    fun `a game with a manual lists Documents on the rail`() {
        val layout = GameDetailUiState(documents = listOf(manual)).detailLayout

        assertEquals(listOf(DetailSection.OVERVIEW, DetailSection.DOCUMENTS), layout.sections)
        assertEquals(1, layout.documentCount)
    }

    @Test
    fun `a narrow screen draws fewer columns`() {
        val wide = GameDetailUiState().detailLayout
        val narrow = GameDetailUiState(isNarrowLayout = true).detailLayout

        assertTrue(narrow.screenshotColumns < wide.screenshotColumns)
        assertTrue(narrow.relatedColumns < wide.relatedColumns)
    }

    @Test
    fun `focus asked for in a section the game lacks is shown on Overview`() {
        val state = GameDetailUiState(
            requestedFocus = DetailFocus(DetailSection.ACHIEVEMENTS, DetailZone.SECTION, ACHIEVEMENT_FILTER_STOPS)
        )

        assertEquals(DetailSection.OVERVIEW, state.detailFocus.section)
        assertEquals(DetailSection.ACHIEVEMENTS, state.requestedFocus.section)
    }

    @Test
    fun `reviews hold the write row alone until a page arrives`() {
        assertEquals(emptyList<ReviewRow>(), reviewRows(page = null, showWriteRow = false))

        val rows = reviewRows(page = null, showWriteRow = true)

        assertEquals(1, rows.size)
        assertNull(rows.single().review)
        assertEquals(R.string.reviews_heading_yours, rows.single().headingRes)
    }

    @Test
    fun `a review row sits below every heading drawn above it`() {
        val rows = listOf(
            ReviewRow(null, R.string.reviews_heading_yours),
            ReviewRow(null, R.string.reviews_heading_friends),
            ReviewRow(null, null),
            ReviewRow(null, R.string.reviews_heading_everyone)
        )

        assertEquals(1, reviewListIndex(rows, 0))
        assertEquals(3, reviewListIndex(rows, 1))
        assertEquals(4, reviewListIndex(rows, 2))
        assertEquals(6, reviewListIndex(rows, 3))
        assertEquals(-1, reviewListIndex(rows, -1))
        assertEquals(-1, reviewListIndex(rows, 4))
    }

    @Test
    fun `the actions moved off the left list are Options rows`() {
        val rows = moreOptionRows(
            MoreOptionsContext(
                isRommGame = true,
                isDownloaded = true,
                canManageSaves = true,
                offersStartOptions = true,
                offersSyncSaves = true,
                visibleToFriends = true,
                offersPerGameSettings = true
            )
        )
        val groups = rows.associate { it.id to it.group }

        assertEquals(GameOptionGroup.PLAY, groups[GameOptionId.START_OPTIONS])
        assertEquals(GameOptionGroup.SAVES, groups[GameOptionId.SYNC_SAVES])
        assertEquals(GameOptionGroup.THIS_GAME, groups[GameOptionId.VISIBLE_TO_FRIENDS])
        assertEquals(GameOptionGroup.THIS_GAME, groups[GameOptionId.PER_GAME_SETTINGS])
        assertTrue(
            rows.indexOfFirst { it.id == GameOptionId.SYNC_SAVES } <
                rows.indexOfFirst { it.id == GameOptionId.MANAGE_SAVES }
        )
    }

    @Test
    fun `the moved rows run their own actions`() {
        val actions = buildMoreOptions(
            MoreOptionsContext(
                isRommGame = true,
                isDownloaded = true,
                offersStartOptions = true,
                offersSyncSaves = true,
                visibleToFriends = false,
                offersPerGameSettings = true
            )
        )

        assertTrue(actions.contains(MoreOptionAction.StartOptions))
        assertTrue(actions.contains(MoreOptionAction.SyncSaves))
        assertTrue(actions.contains(MoreOptionAction.VisibleToFriends))
        assertTrue(actions.contains(MoreOptionAction.PerGameSettings))
    }

    @Test
    fun `a game offers none of the moved rows by default`() {
        val ids = moreOptionRows(MoreOptionsContext(isRommGame = true, isDownloaded = true)).map { it.id }

        assertFalse(ids.contains(GameOptionId.START_OPTIONS))
        assertFalse(ids.contains(GameOptionId.SYNC_SAVES))
        assertFalse(ids.contains(GameOptionId.VISIBLE_TO_FRIENDS))
        assertFalse(ids.contains(GameOptionId.PER_GAME_SETTINGS))
        assertFalse(ids.contains(GameOptionId.STREAM))
    }

    @Test
    fun `Visible to Friends reads on or off from the state`() {
        val shared = moreOptionRows(MoreOptionsContext(isRommGame = true, visibleToFriends = true))
            .single { it.id == GameOptionId.VISIBLE_TO_FRIENDS }
        val hidden = moreOptionRows(MoreOptionsContext(isRommGame = true, visibleToFriends = false))
            .single { it.id == GameOptionId.VISIBLE_TO_FRIENDS }

        assertEquals(R.string.gamedetail_more_options_value_on, shared.value?.res)
        assertEquals(R.string.gamedetail_more_options_value_off, hidden.value?.res)
    }

    @Test
    fun `a state with no social account offers no Visible to Friends row`() {
        assertNull(GameDetailUiState().moreOptionsContext(hasSteamBackups = false).visibleToFriends)
        assertEquals(
            false,
            GameDetailUiState(hasSocialAccount = true, isPrivate = true)
                .moreOptionsContext(hasSteamBackups = false)
                .visibleToFriends
        )
    }
}
