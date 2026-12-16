package com.nendo.argosy.ui.quickmenu

import com.nendo.argosy.core.input.SoundType
import com.nendo.argosy.ui.input.InputResult
import com.nendo.argosy.ui.screens.common.PlayGameRoute
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.Instant

class QuickMenuInputHandlerTest {

    private val uiState = MutableStateFlow(QuickMenuUiState())
    private val viewModel = mockk<QuickMenuViewModel>(relaxed = true) {
        every { uiState } returns this@QuickMenuInputHandlerTest.uiState
    }
    private val handler = QuickMenuInputHandler(
        viewModel = viewModel,
        onGameSelect = {},
        onGamePlay = PlayGameRoute { _, _ -> },
        onOpenSearch = {},
        onDismiss = {}
    )

    private val game = QuickMenuGameUi(
        id = 7,
        title = "Game",
        platformId = 1,
        platformSlug = "snes",
        platformName = "SNES",
        coverPath = null,
        backdropPath = null,
        backdropIsScreenshotOrArt = false,
        year = null,
        developer = null,
        genre = null,
        rating = null,
        description = null,
        isDownloaded = true,
        needsInstall = false,
        isFavorite = false,
        playTimeMinutes = 0,
        lastPlayed = null,
        addedAt = Instant.EPOCH
    )

    private fun showing(orb: QuickMenuOrb, random: RandomState = RandomState().withRoll(game)) {
        uiState.value = QuickMenuUiState(
            isVisible = true,
            selectedOrb = orb,
            random = random,
            recent = RecentState(rows = listOf(RecentRowUi(game, RecentGroup.TODAY, isRunning = false)))
        )
    }

    @Test
    fun `X on random rolls again from every stop and never favorites`() {
        for (stop in RandomStop.entries) {
            showing(QuickMenuOrb.RANDOM, RandomState().withRoll(game).focusing(stop))
            assertEquals(InputResult.handled(SoundType.TOGGLE), handler.onContextMenu())
        }
        verify(exactly = RandomStop.entries.size) { viewModel.rollAgain() }
        verify(exactly = 0) { viewModel.toggleFavorite(any()) }
    }

    @Test
    fun `X on random does nothing while the pool is empty`() {
        showing(QuickMenuOrb.RANDOM, RandomState().withRoll(null))
        assertEquals(InputResult.handled(SoundType.BOUNDARY), handler.onContextMenu())
        verify(exactly = 0) { viewModel.rollAgain() }
    }

    @Test
    fun `X on a list still runs the player's game button`() {
        showing(QuickMenuOrb.RECENT)
        handler.onContextMenu()
        verify(exactly = 1) { viewModel.toggleFavorite(7) }
        verify(exactly = 0) { viewModel.rollAgain() }
    }
}
