package com.nendo.argosy.ui.screens.home.delegates

import com.nendo.argosy.ui.screens.home.HomeGameUi
import io.mockk.mockk
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HomeGameMenuResyncTest {

    private val delegate = HomeGameMenuDelegate(
        context = mockk(relaxed = true),
        gameActions = mockk(relaxed = true),
        gameRepository = mockk(relaxed = true),
        soundManager = mockk(relaxed = true),
        notificationManager = mockk(relaxed = true)
    )

    private val game = HomeGameUi(
        id = 1,
        title = "Rockman X4",
        platformId = 7,
        platformSlug = "saturn",
        platformDisplayName = "Saturn",
        platformShortName = "Saturn",
        coverPath = null,
        backgroundPath = null,
        developer = null,
        releaseYear = null,
        genre = null,
        isFavorite = false,
        isDownloaded = false,
        isRommGame = false
    )

    private fun actions(serverConfigured: Boolean) = (0 until 12).map {
        delegate.resolveMenuAction(it, game, isPlatformRow = true, serverConfigured = serverConfigured)
    }

    @Test
    fun `a platform row offers resync platform with a configured server`() {
        assertTrue(actions(serverConfigured = true).any { it is GameMenuAction.ResyncPlatform })
    }

    @Test
    fun `a platform row never offers resync platform without a server`() {
        assertFalse(actions(serverConfigured = false).any { it is GameMenuAction.ResyncPlatform })
    }

    @Test
    fun `focus stops one row earlier without a server`() {
        delegate.moveGameMenuFocus(20, game, isPlatformRow = true, serverConfigured = true)
        val withServer = delegate.state.value.gameMenuFocusIndex
        delegate.moveGameMenuFocus(-20, game, isPlatformRow = true, serverConfigured = true)

        delegate.moveGameMenuFocus(20, game, isPlatformRow = true, serverConfigured = false)
        val withoutServer = delegate.state.value.gameMenuFocusIndex

        assertEquals(withServer - 1, withoutServer)
    }
}
