package com.nendo.argosy.ui.screens.gamedetail

import com.nendo.argosy.R
import com.nendo.argosy.data.local.entity.GameEntity
import com.nendo.argosy.data.model.GamePlayDay
import com.nendo.argosy.data.model.GamePlayHistory
import com.nendo.argosy.data.model.GamePlaySession
import com.nendo.argosy.data.model.GameSource
import com.nendo.argosy.ui.common.RunningGameUi
import com.nendo.argosy.ui.detail.DetailZone
import com.nendo.argosy.ui.gameoptions.GameOptionGroup
import com.nendo.argosy.ui.gameoptions.GameOptionId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate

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
    fun `a played game lists Play Time under Overview and opens it from the figure`() {
        val day = GamePlayDay(LocalDate.of(2026, 6, 11), listOf(GamePlaySession(Instant.EPOCH, 60_000L, null)))
        val layout = GameDetailUiState(playHistory = GamePlayHistory(days = listOf(day))).detailLayout

        assertEquals(listOf(DetailSection.OVERVIEW, DetailSection.PLAY_TIME), layout.sections)
        assertTrue(OverviewStop.PLAY_FIGURE in layout.overviewStops)
    }

    @Test
    fun `the last frame of a running game takes the figure's place and Play Time stays on the rail`() {
        val day = GamePlayDay(LocalDate.of(2026, 6, 11), listOf(GamePlaySession(Instant.EPOCH, 60_000L, null)))
        val running = RunningGameUi(
            gameId = 1L,
            variantFileId = null,
            taskId = 1,
            slotIndex = 1,
            displayId = 0,
            emulatorPackage = "builtin",
            playedThisRunMs = 0L,
            isClosing = false,
            order = 0
        )
        val state = GameDetailUiState(playHistory = GamePlayHistory(days = listOf(day)), running = running)
        val framed = state.copy(running = running.copy(snapshotPath = "/frame.jpg"))

        assertTrue(OverviewStop.PLAY_FIGURE in state.detailLayout.overviewStops)
        assertFalse(OverviewStop.PLAY_FIGURE in framed.detailLayout.overviewStops)
        assertTrue(DetailSection.PLAY_TIME in framed.detailLayout.sections)
    }

    @Test
    fun `finish times without play time are a stop only where the page scrolls to them`() {
        val game = GameEntity(
            id = 42,
            platformId = 1,
            platformSlug = "snes",
            title = "Test game",
            sortTitle = "Test game",
            localPath = null,
            rommId = 42,
            igdbId = null,
            source = GameSource.ROMM_REMOTE
        ).toGameDetailUi(art = null, screenshotRows = emptyList(), platformName = "SNES", emulatorName = null)
        val stacked = GameDetailUiState(
            game = game.copy(timeToBeatExtraSec = 3600),
            overviewStacking = OverviewStacking(body = true)
        )

        assertTrue(OverviewStop.PLAY_FIGURE in stacked.detailLayout.overviewStops)
        assertFalse(
            OverviewStop.PLAY_FIGURE in
                stacked.copy(overviewStacking = OverviewStacking()).detailLayout.overviewStops
        )
        listOf(null, 0).forEach { seconds ->
            assertFalse(
                OverviewStop.PLAY_FIGURE in
                    stacked.copy(game = game.copy(timeToBeatExtraSec = seconds)).detailLayout.overviewStops
            )
        }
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
            GameDetailUiState(hasSocialAccount = true, isPrivate = true, canMarkPrivate = true)
                .moreOptionsContext(hasSteamBackups = false)
                .visibleToFriends
        )
    }

    @Test
    fun `a game the server can't mark offers no Visible to Friends row`() {
        val state = GameDetailUiState(hasSocialAccount = true, canMarkPrivate = false)

        assertFalse(state.offersPrivacy)
        assertNull(state.moreOptionsContext(hasSteamBackups = false).visibleToFriends)
    }
}
