package com.nendo.argosy.ui.screens.library

import com.nendo.argosy.R
import com.nendo.argosy.data.model.GameSource
import com.nendo.argosy.data.model.GameButtonAction
import com.nendo.argosy.data.remote.romm.ServerState
import com.nendo.argosy.ui.components.AppLaunchTarget
import com.nendo.argosy.ui.gameoptions.GameOptionGroup
import com.nendo.argosy.ui.gameoptions.GameOptionId
import com.nendo.argosy.ui.gameoptions.GameOptionRow
import com.nendo.argosy.ui.gameoptions.buildGameOptions
import com.nendo.argosy.ui.gameoptions.gameOptionsOpeningFocus
import com.nendo.argosy.ui.screens.running.RunningMoveTarget
import com.nendo.argosy.ui.screens.stream.StreamOffer
import io.mockk.mockk
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LibraryQuickMenuRowsTest {

    private fun game(
        isDownloaded: Boolean = false,
        canRemoveFromLibrary: Boolean = false,
        isAndroidApp: Boolean = false,
        isHidden: Boolean = false,
        source: GameSource = GameSource.ROMM_REMOTE
    ) = LibraryGameUi(
        id = 1,
        title = "Game",
        sortTitle = "game",
        platformId = 7,
        platformSlug = "snes",
        platformDisplayName = "SNES",
        coverPath = null,
        source = source,
        isFavorite = false,
        isDownloaded = isDownloaded,
        isRommGame = !isAndroidApp,
        canRemoveFromLibrary = canRemoveFromLibrary,
        isAndroidApp = isAndroidApp,
        emulatorName = null,
        isHidden = isHidden,
        listDetails = com.nendo.argosy.ui.common.GameListDetails()
    )

    private fun rows(
        game: LibraryGameUi = game(),
        state: LibraryUiState = LibraryUiState(),
        serverState: ServerState = ServerState.ONLINE
    ): List<GameOptionRow> = buildGameOptions(
        libraryGameOptionsContext(state, game, serverState).copy(offersLibraryRows = false)
    )

    private fun ids(rows: List<GameOptionRow>) = rows.map { it.id }

    @Test
    fun `the active variant row is hidden for a single-member group`() {
        assertFalse(ids(rows()).contains(GameOptionId.ACTIVE_VARIANT))
    }

    @Test
    fun `a game not on the device lists every row the library offers, in order`() {
        assertEquals(
            listOf(
                GameOptionId.PLAY,
                GameOptionId.DETAILS,
                GameOptionId.FAVORITE,
                GameOptionId.ADD_TO_COLLECTION,
                GameOptionId.ADD_TO_HOME_GRID,
                GameOptionId.ACTIVE_VARIANT,
                GameOptionId.REFRESH_DATA,
                GameOptionId.RESYNC_PLATFORM,
                GameOptionId.HIDE
            ),
            ids(rows(state = LibraryUiState(isCustomGridHome = true, quickMenuHasSiblingGroup = true)))
        )
    }

    @Test
    fun `a downloaded game adds delete before hide`() {
        assertEquals(
            listOf(
                GameOptionId.PLAY,
                GameOptionId.DETAILS,
                GameOptionId.FAVORITE,
                GameOptionId.ADD_TO_COLLECTION,
                GameOptionId.REFRESH_DATA,
                GameOptionId.RESYNC_PLATFORM,
                GameOptionId.DELETE,
                GameOptionId.HIDE
            ),
            ids(rows(game(isDownloaded = true)))
        )
    }

    @Test
    fun `a removable game offers remove from library just before hide`() {
        val rows = ids(rows(game(canRemoveFromLibrary = true)))

        assertEquals(GameOptionId.REMOVE_FROM_LIBRARY, rows[rows.lastIndex - 1])
        assertEquals(GameOptionId.HIDE, rows.last())
        assertFalse(ids(rows()).contains(GameOptionId.REMOVE_FROM_LIBRARY))
    }

    @Test
    fun `a streamable game offers the stream row after details`() {
        val offer = StreamOffer(containerLabel = "Box", isLive = false)

        assertEquals(
            listOf(GameOptionId.PLAY, GameOptionId.DETAILS, GameOptionId.STREAM),
            ids(rows(state = LibraryUiState(quickMenuStream = offer))).take(3)
        )
        assertFalse(ids(rows()).contains(GameOptionId.STREAM))
    }

    @Test
    fun `a downloaded game offers each screen only when there is more than one`() {
        fun screens(isDownloaded: Boolean, vararg numbers: Int) = buildGameOptions(
            libraryGameOptionsContext(
                LibraryUiState(quickMenuScreens = numbers.map { AppLaunchTarget(displayId = it, number = it) }),
                game(isDownloaded = isDownloaded),
                ServerState.ONLINE
            )
        ).filter { it.id == GameOptionId.PLAY_ON_DISPLAY }.map { it.label.number }

        assertEquals(listOf<Int?>(1, 2), screens(isDownloaded = true, 1, 2))
        assertEquals(emptyList<Int?>(), screens(isDownloaded = true, 1))
        assertEquals(emptyList<Int?>(), screens(isDownloaded = false, 1, 2))
    }

    @Test
    fun `stream mode puts the stream row on top and download second`() {
        val offer = StreamOffer(containerLabel = "Box", isLive = false, leads = true)
        val rows = ids(rows(state = LibraryUiState(quickMenuStream = offer)))

        assertEquals(listOf(GameOptionId.STREAM, GameOptionId.DOWNLOAD), rows.take(2))
        assertEquals(1, rows.count { it == GameOptionId.STREAM })
    }

    @Test
    fun `resync platform needs a configured server and an online one to run`() {
        assertFalse(ids(rows(serverState = ServerState.NOT_CONFIGURED)).contains(GameOptionId.RESYNC_PLATFORM))
        assertTrue(rows().single { it.id == GameOptionId.RESYNC_PLATFORM }.isEnabled)
        val configuredOffline = ServerState.entries.first { it.isConfigured && it != ServerState.ONLINE }
        assertFalse(rows(serverState = configuredOffline).single { it.id == GameOptionId.RESYNC_PLATFORM }.isEnabled)
    }

    @Test
    fun `a running game leads with resume, its move targets and close`() {
        val running = LibraryUiState(
            quickMenuRunning = mockk(),
            quickMenuMoveTargets = listOf(RunningMoveTarget(displayId = 4, screenNumber = 2, swapsRoles = false))
        )
        val rows = rows(game(isDownloaded = true), running)

        assertEquals(
            listOf(GameOptionId.RESUME, GameOptionId.MOVE_TO_DISPLAY, GameOptionId.CLOSE_GAME, GameOptionId.DETAILS),
            ids(rows).take(4)
        )
        assertFalse(ids(rows(game(isDownloaded = true))).contains(GameOptionId.CLOSE_GAME))
    }

    @Test
    fun `an installed android app uninstalls and a local game is deleted outright`() {
        val app = rows(game(isDownloaded = true, isAndroidApp = true, source = GameSource.ANDROID_APP))
        val local = rows(game(isDownloaded = true, source = GameSource.LOCAL_ONLY))

        assertEquals(R.string.library_quickmenu_uninstall, app.single { it.id == GameOptionId.DELETE }.label.res)
        assertEquals(R.string.library_quickmenu_delete_local_game, local.single { it.id == GameOptionId.DELETE }.label.res)
    }

    @Test
    fun `a steam game linked to a launcher unlinks in place of deleting`() {
        val linked = game(isDownloaded = true, source = GameSource.STEAM).copy(managingLauncherName = "GameNative")

        val delete = rows(linked).single { it.id == GameOptionId.DELETE }

        assertEquals(R.string.gamedetail_more_options_unlink_from_launcher, delete.label.res)
        assertEquals("GameNative", delete.label.text)
    }

    @Test
    fun `a paused download offers to resume it`() {
        val state = LibraryUiState(games = listOf(game()), showQuickMenu = true, quickMenuDownloadPaused = true)

        val play = libraryGameOptionRows(state, ServerState.ONLINE).single { it.id == GameOptionId.PLAY }

        assertEquals(R.string.home_quick_actions_resume_download, play.label.res)
    }

    @Test
    fun `an android game downloaded but not installed offers to delete its download`() {
        val apk = game(isDownloaded = true, isAndroidApp = true).copy(needsInstall = true)

        val delete = rows(apk).single { it.id == GameOptionId.DELETE }

        assertEquals(R.string.library_quickmenu_delete_download, delete.label.res)
    }

    @Test
    fun `a hidden game offers show in place of hide`() {
        val rows = ids(rows(game(isHidden = true)))

        assertEquals(GameOptionId.SHOW, rows.last())
        assertFalse(rows.contains(GameOptionId.HIDE))
    }

    @Test
    fun `the menu opens on whichever of play and details confirm does not do`() {
        fun context(confirmAction: GameButtonAction) = libraryGameOptionsContext(
            LibraryUiState(quickMenuConfirmAction = confirmAction), game(isDownloaded = true), ServerState.ONLINE
        )
        val confirmPlays = context(GameButtonAction.PLAY)
        val confirmOpensDetails = context(GameButtonAction.DETAILS)

        val playsRows = buildGameOptions(confirmPlays)
        val detailsRows = buildGameOptions(confirmOpensDetails)

        assertEquals(GameOptionId.DETAILS, playsRows[gameOptionsOpeningFocus(playsRows, confirmPlays)].id)
        assertEquals(GameOptionId.PLAY, detailsRows[gameOptionsOpeningFocus(detailsRows, confirmOpensDetails)].id)
    }

    @Test
    fun `the library's own menu ends with filter and library settings`() {
        val rows = buildGameOptions(
            libraryGameOptionsContext(LibraryUiState(), game(), ServerState.ONLINE)
        )

        assertEquals(
            listOf(GameOptionId.HIDE, GameOptionId.FILTER, GameOptionId.LIBRARY_SETTINGS),
            ids(rows).takeLast(3)
        )
        assertEquals(
            listOf(GameOptionGroup.LIBRARY, GameOptionGroup.LIBRARY),
            rows.takeLast(2).map { it.group }
        )
    }
}
