package com.nendo.argosy.ui.screens.gamedetail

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
    fun `a game that is not downloaded offers no delete`() {
        assertFalse(buildMoreOptions(MoreOptionsContext(isRommGame = true)).contains(MoreOptionAction.Delete))
    }
}
