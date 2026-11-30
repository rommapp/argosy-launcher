package com.nendo.argosy.ui.screens.home.delegates

import com.nendo.argosy.ui.screens.home.HomeGameUi
import io.mockk.mockk
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HomeGameMenuPeanutsDeleteTest {

    private val delegate = HomeGameMenuDelegate(
        context = mockk(relaxed = true),
        gameActions = mockk(relaxed = true),
        gameRepository = mockk(relaxed = true),
        soundManager = mockk(relaxed = true),
        notificationManager = mockk(relaxed = true)
    )

    private fun game(playableWithoutFile: Boolean) = HomeGameUi(
        id = 1,
        title = "Game",
        platformId = 7,
        platformSlug = "switch",
        platformDisplayName = "Switch",
        platformShortName = "Switch",
        coverPath = null,
        backgroundPath = null,
        developer = null,
        releaseYear = null,
        genre = null,
        isFavorite = false,
        isDownloaded = true,
        playableWithoutFile = playableWithoutFile,
        isRommGame = true
    )

    private fun actions(game: HomeGameUi) =
        (0 until 12).map { delegate.resolveMenuAction(it, game, isPlatformRow = false) }

    @Test
    fun `a built game with no dump plays but never resolves to delete`() {
        val built = game(playableWithoutFile = true)

        assertEquals(GameMenuAction.Play(1, false, true), delegate.resolveMenuAction(0, built, isPlatformRow = false))
        assertFalse(actions(built).any { it is GameMenuAction.Delete })
    }

    @Test
    fun `the focus range of a built game with no dump ends on hide`() {
        val built = game(playableWithoutFile = true)
        delegate.moveGameMenuFocus(20, built, isPlatformRow = false)
        val lastIndex = delegate.state.value.gameMenuFocusIndex

        assertEquals(GameMenuAction.Hide(1), delegate.resolveMenuAction(lastIndex, built, isPlatformRow = false))
        assertEquals(
            GameMenuAction.Refresh(1, false),
            delegate.resolveMenuAction(lastIndex - 1, built, isPlatformRow = false)
        )
    }

    @Test
    fun `a game with its dump resolves to delete`() {
        assertTrue(actions(game(playableWithoutFile = false)).any { it is GameMenuAction.Delete })
    }
}
