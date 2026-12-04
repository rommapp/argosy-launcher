package com.nendo.argosy.ui.screens.gamedetail

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MoreOptionsMatchGameTest {

    @Test
    fun `only a local-only game offers a different match`() {
        assertTrue(buildMoreOptions(MoreOptionsContext(isLocalOnly = true, isDownloaded = true)).contains(MoreOptionAction.MatchGame))
        assertFalse(buildMoreOptions(MoreOptionsContext(isRommGame = true, isDownloaded = true)).contains(MoreOptionAction.MatchGame))
        assertFalse(buildMoreOptions(MoreOptionsContext(isSteamGame = true)).contains(MoreOptionAction.MatchGame))
    }
}
