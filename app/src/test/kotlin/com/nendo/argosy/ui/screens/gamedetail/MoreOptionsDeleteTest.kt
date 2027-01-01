package com.nendo.argosy.ui.screens.gamedetail

import com.nendo.argosy.R
import com.nendo.argosy.ui.gameoptions.GameOptionId
import io.mockk.every
import io.mockk.mockk
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MoreOptionsDeleteTest {

    @Test
    fun `a built game with no dump offers no delete`() {
        val options = buildMoreOptions(
            MoreOptionsContext(isRommGame = true, isDownloaded = true, playableWithoutFile = true, platformSlug = "switch")
        )

        assertFalse(options.contains(MoreOptionAction.Delete))
    }

    @Test
    fun `a game with its local file offers delete`() {
        val options = buildMoreOptions(
            MoreOptionsContext(isRommGame = true, isDownloaded = true, playableWithoutFile = false, platformSlug = "switch")
        )

        assertTrue(options.contains(MoreOptionAction.Delete))
    }

    @Test
    fun `an android game waiting to be installed offers to delete its download`() {
        assertEquals(R.string.library_quickmenu_delete_download, androidDeleteLabel(GameDownloadStatus.NEEDS_INSTALL))
    }

    @Test
    fun `an android game that is not on the device offers no delete`() {
        val remote = MoreOptionsContext(isRommGame = true, isAndroidApp = true)

        assertFalse(buildMoreOptions(remote).contains(MoreOptionAction.Delete))
    }

    @Test
    fun `an installed android game offers to uninstall it`() {
        assertEquals(R.string.library_quickmenu_uninstall, androidDeleteLabel(GameDownloadStatus.DOWNLOADED))
    }

    private fun androidDeleteLabel(status: GameDownloadStatus): Int? {
        val android = mockk<GameDetailUi>(relaxed = true) {
            every { isAndroidApp } returns true
            every { managingLauncherName } returns null
        }
        val context = GameDetailUiState(game = android, downloadStatus = status).moreOptionsContext(hasSteamBackups = false)
        return moreOptionRows(context).single { it.id == GameOptionId.DELETE }.label.res
    }

    @Test
    fun `an emulated game offers its own settings before it is downloaded, a Steam or Android one never`() {
        fun offers(isSteam: Boolean, isAndroid: Boolean, status: GameDownloadStatus): Boolean {
            val game = mockk<GameDetailUi>(relaxed = true) {
                every { isSteamGame } returns isSteam
                every { isAndroidApp } returns isAndroid
            }
            return GameDetailUiState(game = game, downloadStatus = status).offersPerGameSettings
        }

        GameDownloadStatus.entries.forEach { status ->
            assertEquals("$status", true, offers(isSteam = false, isAndroid = false, status = status))
            assertFalse("$status", offers(isSteam = true, isAndroid = false, status = status))
            assertFalse("$status", offers(isSteam = false, isAndroid = true, status = status))
        }
    }

    @Test
    fun `only an Android app that isn't from RomM can be renamed`() {
        fun offers(context: MoreOptionsContext) = buildMoreOptions(context).contains(MoreOptionAction.Rename)

        assertEquals(true, offers(MoreOptionsContext(isAndroidApp = true)))
        assertFalse(offers(MoreOptionsContext(isAndroidApp = true, isRommGame = true)))
        assertFalse(offers(MoreOptionsContext(isRommGame = true)))
        assertFalse(offers(MoreOptionsContext(isSteamGame = true)))
    }

    @Test
    fun `a game that is not downloaded offers no delete`() {
        assertFalse(buildMoreOptions(MoreOptionsContext(isRommGame = true)).contains(MoreOptionAction.Delete))
    }
}
