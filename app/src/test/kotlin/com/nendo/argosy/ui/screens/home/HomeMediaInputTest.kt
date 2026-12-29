package com.nendo.argosy.ui.screens.home

import com.nendo.argosy.domain.model.HomeSections
import com.nendo.argosy.ui.screens.home.delegates.HomeInputActions
import com.nendo.argosy.ui.screens.home.delegates.HomeInputHandler
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertTrue
import org.junit.Test

class HomeMediaInputTest {

    private val film = HomeMediaUi(
        itemId = "film",
        title = "Film",
        subtitle = null,
        posterUrl = "",
        resumeTicks = 100
    )

    private fun handler(row: HomeRow): Pair<HomeInputHandler, HomeInputActions> {
        val state = HomeUiState(
            currentRow = row,
            continueWatchingMedia = listOf(film),
            favoriteMedia = listOf(film),
            sections = HomeSections(hidden = emptySet()),
            isMediaSignedIn = true
        )
        check(state.focusedMedia == film) { "$row holds no film" }
        val actions = mockk<HomeInputActions>(relaxed = true)
        every { actions.uiState } returns MutableStateFlow(state)
        return HomeInputHandler(actions, isDefaultView = true, onGameSelect = {}, onNavigateToDefault = {}, onDrawerToggle = {}) to actions
    }

    @Test
    fun `the top face button opens a film's details in every row, Favorites included`() {
        for (row in listOf(HomeRow.ContinueWatching, HomeRow.Favorites)) {
            val (handler, actions) = handler(row)

            assertTrue(handler.onSecondaryAction().handled)

            verify(exactly = 1) { actions.openFocusedMediaDetail() }
            verify(exactly = 0) { actions.openMediaMenu() }
        }
    }

    @Test
    fun `holding confirm opens a film's menu`() {
        val (handler, actions) = handler(HomeRow.ContinueWatching)

        handler.onLongConfirm()

        verify(exactly = 1) { actions.openMediaMenu() }
        verify(exactly = 0) { actions.confirmFocusedMedia() }
    }

    @Test
    fun `Select opens a film's menu`() {
        val (handler, actions) = handler(HomeRow.ContinueWatching)
        every { actions.pressSelect(any()) } answers { firstArg<() -> Unit>().invoke() }

        handler.onSelect()

        verify(exactly = 1) { actions.openMediaMenu() }
    }

    @Test
    fun `the left face button leaves a film alone, as on the media page`() {
        val (handler, actions) = handler(HomeRow.ContinueWatching)

        assertTrue(handler.onContextMenu().handled)

        verify(exactly = 0) { actions.openFocusedMediaDetail() }
    }
}
