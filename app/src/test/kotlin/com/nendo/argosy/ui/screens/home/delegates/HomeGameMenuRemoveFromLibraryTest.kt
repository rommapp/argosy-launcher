package com.nendo.argosy.ui.screens.home.delegates

import com.nendo.argosy.R
import com.nendo.argosy.ui.common.RunningGameUi
import com.nendo.argosy.ui.components.AppLaunchTarget
import com.nendo.argosy.ui.gameoptions.GameOptionId
import com.nendo.argosy.ui.gameoptions.GameOptionRow
import com.nendo.argosy.ui.screens.home.HomeGameUi
import com.nendo.argosy.ui.screens.home.HomeGameOptionActions
import com.nendo.argosy.ui.screens.home.HomeUiState
import com.nendo.argosy.ui.screens.home.homeGameOptionHandlers
import com.nendo.argosy.ui.screens.running.RunningMoveTarget
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class HomeGameMenuRemoveFromLibraryTest {

    private val calls = mutableListOf<String>()

    private val actions = HomeGameOptionActions(
        closeMenu = { calls += "close" },
        play = { calls += "play" },
        download = { calls += "download" },
        stream = { calls += "stream" },
        playOnDisplay = { _, displayId -> calls += "playOn:$displayId" },
        moveRunningGame = { running, target, _ -> calls += "move:${running.taskId}:${target.displayId}" },
        closeRunningGame = { running, _ -> calls += "closeGame:${running?.taskId}" },
        openDetails = { _, siblings -> calls += "details:$siblings" },
        toggleFavorite = { calls += "favorite" },
        addToCollection = { calls += "collection" },
        openActiveVariant = { calls += "variant" },
        refreshData = { calls += "refresh" },
        resyncPlatform = { platformId, _ -> calls += "resync:$platformId" },
        delete = { calls += "delete" },
        removeOriginal = { calls += "removeOriginal" },
        removeFromHome = { calls += "removeFromHome" },
        removeFromLibrary = { calls += "removeFromLibrary" },
        hide = { calls += "hide" },
        editHome = { calls += "editHome" },
        homeSettings = { calls += "homeSettings" }
    )

    private fun run(state: HomeUiState, id: GameOptionId, slot: Int = 0): List<String> {
        calls.clear()
        val game = requireNotNull(state.focusedGame)
        val row: GameOptionRow = homeOptionRows(state, game).first { it.id == id && it.slot == slot }
        homeGameOptionHandlers(state, game, actions).run(row)
        return calls.toList()
    }

    @Test
    fun `a removable game offers remove from library just before hide`() {
        val removable = homeGame(canRemoveFromLibrary = true)
        val ids = homeOptionRows(homeMenuState(removable), removable).map { it.id }

        assertEquals(
            listOf(GameOptionId.REMOVE_FROM_LIBRARY, GameOptionId.HIDE, GameOptionId.HOME_SETTINGS),
            ids.takeLast(3)
        )
        val plain = homeGame()
        assertFalse(homeOptionRows(homeMenuState(plain), plain).any { it.id == GameOptionId.REMOVE_FROM_LIBRARY })
    }

    @Test
    fun `rows close the menu and then call their own action`() {
        val game = homeGame(isDownloaded = true, canRemoveFromLibrary = true)
        val state = homeMenuState(game)

        assertEquals(listOf("close", "play"), run(state, GameOptionId.PLAY))
        assertEquals(listOf("close", "details:[1]"), run(state, GameOptionId.DETAILS))
        assertEquals(listOf("close", "collection"), run(state, GameOptionId.ADD_TO_COLLECTION))
        assertEquals(listOf("close", "delete"), run(state, GameOptionId.DELETE))
        assertEquals(listOf("close", "removeFromLibrary"), run(state, GameOptionId.REMOVE_FROM_LIBRARY))
        assertEquals(listOf("close", "hide"), run(state, GameOptionId.HIDE))
    }

    @Test
    fun `an installed Android app offers uninstall and a game file offers delete`() {
        val app = homeGame(isDownloaded = true).copy(isAndroidApp = true, packageName = "com.example.game")
        val deleteKinds = { game: HomeGameUi ->
            homeOptionRows(homeMenuState(game), game).filter { it.id == GameOptionId.DELETE }.map { it.label.res }
        }

        assertEquals(listOf<Int?>(R.string.library_quickmenu_uninstall), deleteKinds(app))
        assertEquals(listOf<Int?>(R.string.library_quickmenu_delete_download), deleteKinds(homeGame(isDownloaded = true)))
        assertEquals(emptyList<Int?>(), deleteKinds(app.copy(isDownloaded = false)))
    }

    @Test
    fun `a steam game linked to a launcher unlinks in place of deleting`() {
        val linked = homeGame(isDownloaded = true).copy(isSteamGame = true, managingLauncherName = "GameNative")

        val delete = homeOptionRows(homeMenuState(linked), linked).single { it.id == GameOptionId.DELETE }

        assertEquals(R.string.gamedetail_more_options_unlink_from_launcher, delete.label.res)
    }

    @Test
    fun `an Android game downloaded but not installed offers to delete its download`() {
        val apk = homeGame(isDownloaded = true, isAndroidApp = true, needsInstall = true)

        val delete = homeOptionRows(homeMenuState(apk), apk).single { it.id == GameOptionId.DELETE }

        assertEquals(R.string.library_quickmenu_delete_download, delete.label.res)
    }

    @Test
    fun `favorite and refresh leave the menu open`() {
        val game = homeGame()
        val state = homeMenuState(game)

        assertEquals(listOf("favorite"), run(state, GameOptionId.FAVORITE))
        assertEquals(listOf("refresh"), run(state, GameOptionId.REFRESH_DATA))
    }

    @Test
    fun `a running game resumes, moves to the chosen display and closes after the menu is gone`() {
        val game = homeGame(isDownloaded = true)
        val running = RunningGameUi(
            gameId = 1,
            variantFileId = null,
            taskId = 9,
            slotIndex = null,
            displayId = 0,
            emulatorPackage = "pkg",
            playedThisRunMs = 0,
            isClosing = false,
            order = 0
        )
        val state = homeMenuState(game).copy(
            gameMenuRunning = running,
            gameMenuMoveTargets = listOf(
                RunningMoveTarget(displayId = 4, screenNumber = 2, swapsRoles = false),
                RunningMoveTarget(displayId = 5, screenNumber = 3, swapsRoles = false)
            )
        )

        assertEquals(listOf("close", "play"), run(state, GameOptionId.RESUME))
        assertEquals(listOf("close", "move:9:5"), run(state, GameOptionId.MOVE_TO_DISPLAY, slot = 1))
        assertEquals(listOf("close", "closeGame:9"), run(state, GameOptionId.CLOSE_GAME))
    }

    @Test
    fun `play on screen starts the game on that row's display`() {
        val game = homeGame(isDownloaded = true)
        val state = homeMenuState(game).copy(
            gameMenuDisplays = listOf(AppLaunchTarget(displayId = 0, number = 1), AppLaunchTarget(displayId = 7, number = 2))
        )

        assertEquals(listOf("close", "playOn:7"), run(state, GameOptionId.PLAY_ON_DISPLAY, slot = 1))
    }
}
