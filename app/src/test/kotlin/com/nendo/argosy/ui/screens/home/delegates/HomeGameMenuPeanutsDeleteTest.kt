package com.nendo.argosy.ui.screens.home.delegates

import com.nendo.argosy.R
import com.nendo.argosy.ui.gameoptions.GameOptionId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class HomeGameMenuPeanutsDeleteTest {

    private fun rows(playableWithoutFile: Boolean, isUserLibrary: Boolean = false) =
        homeGame(isDownloaded = true, playableWithoutFile = playableWithoutFile, isUserLibrary = isUserLibrary)
            .let { homeOptionRows(homeMenuState(it), it) }

    @Test
    fun `a built game with no dump plays but never offers delete`() {
        val rows = rows(playableWithoutFile = true)

        assertEquals(GameOptionId.PLAY, rows.first().id)
        assertEquals(R.string.library_quickmenu_play, rows.first().label.res)
        assertFalse(rows.any { it.id == GameOptionId.DELETE })
    }

    @Test
    fun `the menu of a built game with no dump ends on refresh, hide and home settings`() {
        val ids = rows(playableWithoutFile = true).map { it.id }

        assertEquals(
            listOf(GameOptionId.REFRESH_DATA, GameOptionId.HIDE, GameOptionId.HOME_SETTINGS),
            ids.takeLast(3)
        )
    }

    @Test
    fun `a game with its dump offers delete download, and a local game delete game`() {
        val download = rows(playableWithoutFile = false).single { it.id == GameOptionId.DELETE }
        val local = rows(playableWithoutFile = false, isUserLibrary = true).single { it.id == GameOptionId.DELETE }

        assertEquals(R.string.library_quickmenu_delete_download, download.label.res)
        assertEquals(R.string.library_quickmenu_delete_local_game, local.label.res)
    }

    @Test
    fun `an apk waiting to be installed can be deleted`() {
        val apk = homeGame(isAndroidApp = true, isRommGame = false, needsInstall = true)
        val ids = homeOptionRows(homeMenuState(apk), apk).map { it.id }

        assertEquals(
            listOf(
                GameOptionId.DELETE,
                GameOptionId.REMOVE_FROM_HOME,
                GameOptionId.HIDE,
                GameOptionId.HOME_SETTINGS
            ),
            ids.takeLast(4)
        )
    }
}
