package com.nendo.argosy.ui.gameoptions

import com.nendo.argosy.R
import com.nendo.argosy.data.model.GameButtonAction
import com.nendo.argosy.data.preferences.MenuWrapMode
import com.nendo.argosy.ui.screens.collections.GameSetGameMenu
import com.nendo.argosy.ui.screens.stream.StreamOffer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GameOptionsTest {

    private fun context(
        host: GameOptionsHost = GameOptionsHost.HOME,
        game: GameOptionsGame = GameOptionsGame(isRommGame = true),
        confirmAction: GameButtonAction = GameButtonAction.PLAY,
        running: GameOptionsRunning? = null,
        stream: StreamOffer? = null,
        delete: GameOptionsDelete? = null,
        details: GameOptionsDetails? = if (host == GameOptionsHost.GAME_DETAILS) GameOptionsDetails() else null
    ) = GameOptionsContext(
        host = host,
        game = game,
        confirmAction = confirmAction,
        running = running,
        stream = stream,
        delete = delete,
        details = details
    )

    private fun ids(context: GameOptionsContext) = buildGameOptions(context).map { it.id }

    private val installed = GameOptionsGame(isRommGame = true, isDownloaded = true)
    private val deleteDownload = GameOptionsDelete(GameDeleteKind.DELETE_DOWNLOAD)

    @Test
    fun `a bare game on a list offers download, details and the rows every game has`() {
        assertEquals(
            listOf(
                GameOptionId.PLAY,
                GameOptionId.DETAILS,
                GameOptionId.FAVORITE,
                GameOptionId.ADD_TO_COLLECTION,
                GameOptionId.REFRESH_DATA,
                GameOptionId.HIDE
            ),
            ids(context())
        )
        assertEquals(R.string.library_quickmenu_download, buildGameOptions(context()).first().label.res)
    }

    @Test
    fun `a paused download resumes from a collection's menu`() {
        val menu = GameSetGameMenu(
            gameId = 1L,
            title = "Game",
            game = GameOptionsGame(isRommGame = true),
            confirmAction = GameButtonAction.PLAY,
            playRows = com.nendo.argosy.ui.screens.common.GamePlayRows(isDownloadPaused = true)
        )

        assertEquals(R.string.home_quick_actions_resume_download, menu.rows.first().label.res)
    }

    @Test
    fun `an installed game plays and can be deleted`() {
        val rows = buildGameOptions(context(game = installed, delete = deleteDownload))

        assertEquals(R.string.library_quickmenu_play, rows.first().label.res)
        assertEquals(GameOptionIcon.PLAY, rows.first().icon)
        val delete = rows.single { it.id == GameOptionId.DELETE }
        assertTrue(delete.isDanger)
        assertEquals(GameOptionGroup.REMOVE, delete.group)
    }

    @Test
    fun `a paused download resumes and an apk installs`() {
        val paused = buildGameOptions(context(game = GameOptionsGame(isRommGame = true, isDownloadPaused = true)))
        val apk = buildGameOptions(context(game = GameOptionsGame(isAndroidApp = true, needsInstall = true)))

        assertEquals(R.string.home_quick_actions_resume_download, paused.first().label.res)
        assertEquals(R.string.library_quickmenu_install, apk.first().label.res)
    }

    @Test
    fun `a running game leads with the running group, resume first and close last`() {
        val rows = buildGameOptions(
            context(game = installed, running = GameOptionsRunning(moveTargetScreens = listOf(2, 3)))
        )

        assertEquals(
            listOf(
                GameOptionId.RESUME,
                GameOptionId.MOVE_TO_DISPLAY,
                GameOptionId.MOVE_TO_DISPLAY,
                GameOptionId.CLOSE_GAME,
                GameOptionId.DETAILS
            ),
            rows.take(5).map { it.id }
        )
        assertTrue(rows.take(4).all { it.group == GameOptionGroup.RUNNING })
        assertEquals(listOf(0, 1), rows.filter { it.id == GameOptionId.MOVE_TO_DISPLAY }.map { it.slot })
        assertEquals(listOf(2, 3), rows.filter { it.id == GameOptionId.MOVE_TO_DISPLAY }.map { it.label.number })
        assertTrue(rows.single { it.id == GameOptionId.CLOSE_GAME }.isDanger)
        assertFalse(rows.any { it.id == GameOptionId.PLAY })
    }

    @Test
    fun `stream follows details unless it leads, where download takes the play row`() {
        val offer = StreamOffer(containerLabel = "Box", isLive = false)

        assertEquals(
            listOf(GameOptionId.PLAY, GameOptionId.DETAILS, GameOptionId.STREAM),
            ids(context(stream = offer)).take(3)
        )
        assertEquals(
            listOf(GameOptionId.STREAM, GameOptionId.DOWNLOAD, GameOptionId.DETAILS),
            ids(context(stream = offer.copy(leads = true))).take(3)
        )
        assertFalse(ids(context()).contains(GameOptionId.STREAM))
    }

    @Test
    fun `play on screen rows need a downloaded game and two screens`() {
        val two = context(game = installed).copy(playScreens = listOf(1, 2))

        assertEquals(2, ids(two).count { it == GameOptionId.PLAY_ON_DISPLAY })
        assertEquals(0, ids(two.copy(playScreens = listOf(1))).count { it == GameOptionId.PLAY_ON_DISPLAY })
        assertEquals(0, ids(two.copy(game = GameOptionsGame())).count { it == GameOptionId.PLAY_ON_DISPLAY })
    }

    @Test
    fun `resync is offered by the host and disabled with a reason while offline`() {
        val online = buildGameOptions(context().copy(resync = GameOptionsResync.ONLINE))
        val offline = buildGameOptions(context().copy(resync = GameOptionsResync.OFFLINE))

        assertTrue(online.single { it.id == GameOptionId.RESYNC_PLATFORM }.isEnabled)
        val row = offline.single { it.id == GameOptionId.RESYNC_PLATFORM }
        assertFalse(row.isEnabled)
        assertEquals(R.string.library_quickmenu_resync_platform_offline, row.disabledReasonRes)
        assertFalse(ids(context()).contains(GameOptionId.RESYNC_PLATFORM))
    }

    @Test
    fun `an android game on home can leave home and one on the library cannot`() {
        val android = GameOptionsGame(isAndroidApp = true, isDownloaded = true)
        val uninstall = GameOptionsDelete(GameDeleteKind.UNINSTALL)

        assertTrue(ids(context(game = android)).contains(GameOptionId.REMOVE_FROM_HOME))
        val library = buildGameOptions(context(host = GameOptionsHost.LIBRARY, game = android, delete = uninstall))
        assertFalse(library.any { it.id == GameOptionId.REMOVE_FROM_HOME })
        assertEquals(R.string.library_quickmenu_uninstall, library.single { it.id == GameOptionId.DELETE }.label.res)
        assertTrue(library.any { it.id == GameOptionId.REFRESH_DATA })
    }

    @Test
    fun `a steam game has no data to refresh and can leave the library when the host says so`() {
        val steam = GameOptionsGame(isSteamGame = true, canRemoveFromLibrary = true)
        val list = ids(context(host = GameOptionsHost.LIBRARY, game = steam))

        assertFalse(list.contains(GameOptionId.REFRESH_DATA))
        assertTrue(list.contains(GameOptionId.REMOVE_FROM_LIBRARY))

        val details = buildGameOptions(context(host = GameOptionsHost.GAME_DETAILS, game = steam))
        assertEquals(
            R.string.gamedetail_steam_launcher_auto,
            details.single { it.id == GameOptionId.CHANGE_STEAM_LAUNCHER }.value?.res
        )
        assertFalse(details.any { it.id == GameOptionId.SPEEDRUN_SPLITS })
    }

    @Test
    fun `Link Play is listed only when it is offered`() {
        fun offered(offersLinkPlay: Boolean) = ids(
            context(host = GameOptionsHost.GAME_DETAILS).copy(details = GameOptionsDetails(offersLinkPlay = offersLinkPlay))
        ).contains(GameOptionId.LINK_PLAY)

        assertTrue(offered(true))
        assertFalse(offered(false))
    }

    @Test
    fun `danger rows sit together and only edit home follows them`() {
        val game = installed.copy(canRemoveOriginal = true, canRemoveFromLibrary = true)
        val rows = buildGameOptions(context(game = game, delete = deleteDownload).copy(offersEditHome = true))
        val firstDanger = rows.indexOfFirst { it.isDanger }

        assertTrue(rows.drop(firstDanger).dropLast(1).all { it.isDanger && it.group == GameOptionGroup.REMOVE })
        assertEquals(GameOptionId.EDIT_HOME, rows.last().id)
        assertEquals(GameOptionGroup.HOME, rows.last().group)
        assertFalse(ids(context(host = GameOptionsHost.LIBRARY).copy(offersEditHome = true)).contains(GameOptionId.EDIT_HOME))
    }

    @Test
    fun `a hidden game is shown again without a danger row`() {
        val rows = buildGameOptions(context(host = GameOptionsHost.LIBRARY, game = GameOptionsGame(isHidden = true)))

        assertFalse(rows.single { it.id == GameOptionId.SHOW }.isDanger)
        assertFalse(rows.any { it.id == GameOptionId.HIDE })
    }

    @Test
    fun `the library adds to the home grid only when home is a custom grid`() {
        val library = context(host = GameOptionsHost.LIBRARY)

        assertTrue(ids(library.copy(offersAddToHomeGrid = true)).contains(GameOptionId.ADD_TO_HOME_GRID))
        assertFalse(ids(library).contains(GameOptionId.ADD_TO_HOME_GRID))
        assertFalse(ids(context().copy(offersAddToHomeGrid = true)).contains(GameOptionId.ADD_TO_HOME_GRID))
    }

    @Test
    fun `the quick menu offers its short set`() {
        val quick = context(host = GameOptionsHost.QUICK_MENU, game = installed)

        assertEquals(listOf(GameOptionId.PLAY, GameOptionId.DETAILS, GameOptionId.FAVORITE), ids(quick))
        assertEquals(GameOptionId.NOT_INTERESTED, ids(quick.copy(offersNotInterested = true)).last())
        assertEquals(
            listOf(GameOptionId.RESUME, GameOptionId.DETAILS, GameOptionId.FAVORITE),
            ids(quick.copy(running = GameOptionsRunning(canClose = false)))
        )
    }

    @Test
    fun `a collection game adds to collection, removes from it, then filters`() {
        val rows = buildGameOptions(
            context(host = GameOptionsHost.QUICK_MENU, game = installed).copy(
                offersAddToCollection = true,
                offersGameSetFilter = true,
                offersRemoveFromCollection = true
            )
        )

        assertEquals(
            listOf(
                GameOptionId.PLAY,
                GameOptionId.DETAILS,
                GameOptionId.FAVORITE,
                GameOptionId.ADD_TO_COLLECTION,
                GameOptionId.REMOVE_FROM_COLLECTION,
                GameOptionId.FILTER
            ),
            rows.map { it.id }
        )
        val remove = rows.single { it.id == GameOptionId.REMOVE_FROM_COLLECTION }
        assertTrue(remove.isDanger)
        assertEquals(GameOptionGroup.REMOVE, remove.group)
        assertEquals(GameOptionGroup.GAME_SET, rows.last().group)
    }

    @Test
    fun `a category game adds to collection and filters but never removes from a collection`() {
        val ids = ids(
            context(host = GameOptionsHost.QUICK_MENU, game = installed).copy(
                offersAddToCollection = true,
                offersGameSetFilter = true
            )
        )

        assertTrue(ids.contains(GameOptionId.ADD_TO_COLLECTION))
        assertFalse(ids.contains(GameOptionId.REMOVE_FROM_COLLECTION))
        assertEquals(GameOptionId.FILTER, ids.last())
    }

    @Test
    fun `the game set flags leave the library rows unchanged`() {
        val library = context(host = GameOptionsHost.LIBRARY)

        assertEquals(ids(library), ids(library.copy(offersAddToCollection = true, offersRefreshData = true)))
    }

    @Test
    fun `a collection refreshes the data of a server or android game and no other`() {
        fun menuIds(game: GameOptionsGame) =
            GameSetGameMenu(gameId = 1, title = "Game", game = game, confirmAction = GameButtonAction.PLAY)
                .rows.map { it.id }

        assertEquals(GameOptionId.REFRESH_DATA, menuIds(GameOptionsGame(isRommGame = true)).last())
        assertEquals(GameOptionId.REFRESH_DATA, menuIds(GameOptionsGame(isAndroidApp = true)).last())
        assertFalse(menuIds(GameOptionsGame(isSteamGame = true)).contains(GameOptionId.REFRESH_DATA))
    }

    @Test
    fun `game details leaves out play, details and favorite and groups its full set`() {
        val details = GameOptionsDetails(
            offersDownload = true,
            launchScreenCount = 2,
            launchScreenNumber = 2,
            isMultiDisc = true,
            hasVariants = true,
            canManageSaves = true,
            hasMusic = true,
            usesTitleId = true,
            hasFiles = true
        )
        val rows = buildGameOptions(
            context(host = GameOptionsHost.GAME_DETAILS, game = installed, delete = deleteDownload, details = details)
        )

        assertEquals(
            listOf(
                GameOptionId.DOWNLOAD,
                GameOptionId.LAUNCH_ON_DISPLAY,
                GameOptionId.SELECT_DISC,
                GameOptionId.SELECT_VARIANT,
                GameOptionId.MANAGE_SAVES,
                GameOptionId.RATINGS_STATUS,
                GameOptionId.ADD_TO_COLLECTION,
                GameOptionId.ARTWORK,
                GameOptionId.PLAY_MUSIC,
                GameOptionId.SPEEDRUN_SPLITS,
                GameOptionId.TITLE_ID,
                GameOptionId.FILES,
                GameOptionId.REFRESH_DATA,
                GameOptionId.DELETE,
                GameOptionId.HIDE
            ),
            rows.map { it.id }
        )
        assertEquals(rows.map { it.group }.distinct(), rows.map { it.group }.distinct().sortedBy { it.ordinal })
        val launch = rows.single { it.id == GameOptionId.LAUNCH_ON_DISPLAY }
        assertTrue(launch.isAdjustable)
        assertEquals(2, launch.value?.number)
        assertEquals(
            R.string.gamedetail_more_options_title_id_missing,
            rows.single { it.id == GameOptionId.TITLE_ID }.value?.res
        )
    }

    @Test
    fun `game details leads with the running group for a running game`() {
        val rows = buildGameOptions(
            context(
                host = GameOptionsHost.GAME_DETAILS,
                game = installed,
                running = GameOptionsRunning(moveTargetScreens = listOf(2))
            )
        )

        assertEquals(
            listOf(GameOptionId.RESUME, GameOptionId.MOVE_TO_DISPLAY, GameOptionId.CLOSE_GAME),
            rows.take(3).map { it.id }
        )
    }

    @Test
    fun `an unlink row names the launcher, falls back to a word and is no danger`() {
        val named = buildGameOptions(
            context(delete = GameOptionsDelete(GameDeleteKind.UNLINK_LAUNCHER, "Heroic"))
        ).single { it.id == GameOptionId.DELETE }
        val unnamed = buildGameOptions(
            context(delete = GameOptionsDelete(GameDeleteKind.UNLINK_LAUNCHER))
        ).single { it.id == GameOptionId.DELETE }

        assertFalse(named.isDanger)
        assertEquals("Heroic", named.label.text)
        assertNull(named.label.textRes)
        assertEquals(R.string.gamedetail_more_options_unlink_launcher_fallback, unnamed.label.textRes)
    }

    @Test
    fun `every host opens on the action confirm does not do`() {
        for (host in listOf(GameOptionsHost.HOME, GameOptionsHost.LIBRARY, GameOptionsHost.QUICK_MENU)) {
            val plays = context(host = host, game = installed, confirmAction = GameButtonAction.PLAY)
            val opens = context(host = host, game = installed, confirmAction = GameButtonAction.DETAILS)

            assertEquals(GameOptionId.DETAILS, openingRow(plays).id)
            assertEquals(GameOptionId.PLAY, openingRow(opens).id)
        }
    }

    @Test
    fun `a running game opens on details or on resume by the confirm setting`() {
        val running = GameOptionsRunning(moveTargetScreens = listOf(2))

        assertEquals(
            GameOptionId.DETAILS,
            openingRow(context(game = installed, running = running, confirmAction = GameButtonAction.PLAY)).id
        )
        assertEquals(
            GameOptionId.RESUME,
            openingRow(context(game = installed, running = running, confirmAction = GameButtonAction.DETAILS)).id
        )
    }

    @Test
    fun `a leading stream is the play row focus opens on`() {
        val offer = StreamOffer(containerLabel = "Box", isLive = false, leads = true)

        assertEquals(
            GameOptionId.STREAM,
            openingRow(context(stream = offer, confirmAction = GameButtonAction.DETAILS)).id
        )
    }

    @Test
    fun `game details opens on its first row whatever confirm does`() {
        val running = context(
            host = GameOptionsHost.GAME_DETAILS,
            game = installed,
            running = GameOptionsRunning(),
            confirmAction = GameButtonAction.PLAY
        )

        assertEquals(0, gameOptionsOpeningFocus(buildGameOptions(running), running))
        assertEquals(GameOptionId.RESUME, openingRow(running).id)
    }

    private fun openingRow(context: GameOptionsContext): GameOptionRow {
        val rows = buildGameOptions(context)
        return rows[gameOptionsOpeningFocus(rows, context)]
    }

    @Test
    fun `focus stops at either end with wrapping off`() {
        val rows = buildGameOptions(context())

        assertEquals(1, moveGameOptionsFocus(rows, 0, 1, MenuWrapMode.OFF))
        assertEquals(0, moveGameOptionsFocus(rows, 0, -1, MenuWrapMode.OFF))
        assertEquals(rows.lastIndex, moveGameOptionsFocus(rows, rows.lastIndex, 1, MenuWrapMode.OFF))
    }

    @Test
    fun `focus wraps over the built list on a fresh press`() {
        val rows = buildGameOptions(context())

        assertEquals(rows.lastIndex, moveGameOptionsFocus(rows, 0, -1, MenuWrapMode.HARD_STOP))
        assertEquals(0, moveGameOptionsFocus(rows, rows.lastIndex, 1, MenuWrapMode.HARD_STOP))
    }

    @Test
    fun `focus reaches the last row of every menu from the first`() {
        val menus = listOf(
            context(),
            context(game = installed, running = GameOptionsRunning(listOf(2, 3)), delete = deleteDownload),
            context(host = GameOptionsHost.GAME_DETAILS, game = installed, delete = deleteDownload)
        )
        for (menu in menus) {
            val rows = buildGameOptions(menu)
            var focus = 0
            repeat(rows.size) { focus = moveGameOptionsFocus(rows, focus, 1, MenuWrapMode.OFF) }

            assertEquals(rows.lastIndex, focus)
        }
    }

    @Test
    fun `focus steps over a disabled row in both directions`() {
        val rows = buildGameOptions(context().copy(resync = GameOptionsResync.OFFLINE))
        val disabled = rows.indexOfFirst { !it.isEnabled }

        assertEquals(disabled + 1, moveGameOptionsFocus(rows, disabled - 1, 1, MenuWrapMode.OFF))
        assertEquals(disabled - 1, moveGameOptionsFocus(rows, disabled + 1, -1, MenuWrapMode.OFF))
        assertEquals(disabled + 1, moveGameOptionsFocus(rows, disabled, 1, MenuWrapMode.OFF))
        assertEquals(disabled - 1, moveGameOptionsFocus(rows, disabled, -1, MenuWrapMode.OFF))
    }

    @Test
    fun `the drawn list holds one header above each group`() {
        val rows = buildGameOptions(context())

        assertEquals(1, gameOptionsListIndex(rows, 0))
        assertEquals(2, gameOptionsListIndex(rows, 1))
        assertEquals(4, gameOptionsListIndex(rows, 2))
        val groups = rows.map { it.group }.distinct().size
        assertEquals(rows.lastIndex + groups, gameOptionsListIndex(rows, rows.lastIndex))
    }

    @Test
    fun `the controller moves only while open and closes to no focus`() {
        val rows = buildGameOptions(context())
        val controller = GameOptionsController()

        assertFalse(controller.move(1, rows, MenuWrapMode.OFF))
        controller.open(1)
        assertEquals(GameOptionId.DETAILS, controller.focusedRow(rows)?.id)
        assertTrue(controller.move(1, rows, MenuWrapMode.OFF))
        assertEquals(2, controller.focusIndex.value)
        controller.close()
        assertNull(controller.focusIndex.value)
        assertNull(controller.focusedRow(rows))
    }
}
