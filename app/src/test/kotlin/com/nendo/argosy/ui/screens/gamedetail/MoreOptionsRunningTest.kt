package com.nendo.argosy.ui.screens.gamedetail

import com.nendo.argosy.ui.gameoptions.GameOptionId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class MoreOptionsRunningTest {

    @Test
    fun `a running game leads with resume, move to display and close`() {
        val options = buildMoreOptions(
            MoreOptionsContext(isRommGame = true, isDownloaded = true, isRunning = true, moveTargetScreens = listOf(2))
        )

        assertEquals(
            listOf(MoreOptionAction.Resume, MoreOptionAction.MoveToDisplay(0), MoreOptionAction.CloseGame),
            options.take(3)
        )
    }

    @Test
    fun `a game that is not running has no running rows`() {
        val options = buildMoreOptions(
            MoreOptionsContext(isRommGame = true, isDownloaded = true, moveTargetScreens = listOf(2))
        )

        assertFalse(options.contains(MoreOptionAction.Resume))
        assertFalse(options.contains(MoreOptionAction.CloseGame))
    }

    @Test
    fun `every row of the menu maps to an action`() {
        val rows = moreOptionRows(
            MoreOptionsContext(
                isRommGame = true,
                isDownloaded = true,
                isRunning = true,
                moveTargetScreens = listOf(2),
                isMultiDisc = true,
                hasVariants = true,
                hasSiblingGroup = true,
                canManageSaves = true,
                hasSteamBackups = true,
                hasMusic = true,
                hasManageableFiles = true,
                launchDisplayCount = 2,
                offersDownload = true,
                canRemoveOriginal = true,
                canRemoveFromLibrary = true,
                platformSlug = "switch",
                offersStartOptions = true,
                offersSyncSaves = true,
                visibleToFriends = true,
                offersPerGameSettings = true
            )
        )

        assertEquals(emptyList<GameOptionId>(), rows.filter { it.moreOptionAction() == null }.map { it.id })
    }

    @Test
    fun `a hidden game and a visible one both toggle hide`() {
        val hidden = buildMoreOptions(MoreOptionsContext(isRommGame = true, isHidden = true))
        val visible = buildMoreOptions(MoreOptionsContext(isRommGame = true))

        assertEquals(MoreOptionAction.ToggleHide, hidden.last())
        assertEquals(MoreOptionAction.ToggleHide, visible.last())
    }
}
