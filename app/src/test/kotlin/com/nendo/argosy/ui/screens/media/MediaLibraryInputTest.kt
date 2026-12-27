package com.nendo.argosy.ui.screens.media

import com.nendo.argosy.data.model.GameButtonAction
import com.nendo.argosy.data.model.GameButtonView
import com.nendo.argosy.data.model.GameButtons
import com.nendo.argosy.data.preferences.UserPreferencesRepository
import com.nendo.argosy.ui.input.GamePress
import com.nendo.argosy.ui.input.GamepadEvent
import com.nendo.argosy.ui.input.InputResult
import com.nendo.argosy.ui.screens.media.delegates.MediaButtons
import com.nendo.argosy.ui.screens.media.delegates.MediaFilterDelegate
import com.nendo.argosy.ui.screens.media.delegates.MediaFilterMemory
import com.nendo.argosy.ui.screens.media.delegates.MediaSearchDelegate
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MediaLibraryInputTest {

    private val film = MediaItemUi(itemId = "film", title = "Film", posterUrl = "", backdropUrl = "", thumbUrl = "")
    private val library = MediaLibraryUi(libraryId = "films", name = "Films", itemCount = 1)
    private val state = MutableStateFlow(MediaLibraryUiState(libraries = listOf(library), items = listOf(film)))
    private val filter = MediaFilterDelegate(MediaFilterMemory()).apply { showLibrary("films") }
    private val search = mockk<MediaSearchDelegate>(relaxed = true)
    private val quickNavigation = MutableStateFlow(false)
    private var table = GameButtons()
    private val preferences = mockk<UserPreferencesRepository> { every { gameButtons } answers { table } }
    private val viewModel = mockk<MediaLibraryViewModel>(relaxed = true).also {
        every { it.uiState } returns state
        every { it.filter } returns filter
        every { it.search } returns search
        every { it.buttons } returns MediaButtons(preferences, mockk())
        every { it.quickNavigationEnabled } returns quickNavigation
        every { it.openFilter() } answers { filter.open() }
        every { it.enterContent() } answers {
            state.value = state.value.copy(zone = MediaLibraryZone.CONTENT)
            true
        }
    }
    private var left = 0
    private val opened = mutableListOf<String>()
    private val handler = MediaLibraryInputHandler(
        viewModel = viewModel,
        onExit = { left++ },
        onItemSelect = { opened += it },
        onPlay = {}
    )

    @Test
    fun `an open filter takes every press from the page behind it`() {
        val presses = listOf<() -> InputResult>(
            handler::onUp, handler::onDown, handler::onLeft, handler::onRight, handler::onSelect, handler::onLongConfirm,
            handler::onLongSelect, handler::onSecondaryAction, handler::onLongSecondaryAction, handler::onContextMenu,
            handler::onLongContextMenu, handler::onPrevSection, handler::onNextSection, handler::onPrevTrigger,
            handler::onNextTrigger, handler::onRightStickDown, handler::onRightStickClick
        )
        for (press in presses) {
            filter.open()
            assertTrue(press().handled)
        }

        verify(exactly = 0) {
            viewModel.move(any(), any())
            viewModel.openMenu()
            viewModel.toggleFavorite(any())
            viewModel.cycleTab(any())
            viewModel.jumpSection(any())
        }
        assertTrue(opened.isEmpty())
    }

    @Test
    fun `back closes the filter, then the search, then returns to the titles, then leaves`() {
        filter.open()
        handler.onBack()
        assertFalse(filter.state.value.isOpen)

        state.value = state.value.copy(search = MediaSearchUi())
        handler.onBack()
        verify(exactly = 1) { search.close() }

        state.value = state.value.copy(search = null, zone = MediaLibraryZone.HEADER)
        handler.onBack()
        assertEquals(MediaLibraryZone.CONTENT, state.value.zone)
        assertEquals(0, left)

        handler.onBack()
        assertEquals(1, left)
    }

    @Test
    fun `the triggers jump a letter and the bumpers change library, or the triggers do with quick navigation on`() {
        handler.onNextTrigger()
        handler.onNextSection()
        verify(exactly = 1) { viewModel.jumpSection(1) }
        verify(exactly = 1) { viewModel.cycleTab(1) }

        quickNavigation.value = true
        handler.onNextTrigger()
        assertFalse(handler.onNextSection().handled)
        verify(exactly = 2) { viewModel.cycleTab(1) }
    }

    @Test
    fun `the buttons do to a film what they do to a game`() {
        handler.onConfirm()
        verify(exactly = 1) { viewModel.play(film, any(), any()) }

        handler.onSecondaryAction()
        assertEquals(listOf("film"), opened)

        handler.onContextMenu()
        verify(exactly = 1) { viewModel.toggleFavorite(film) }

        handler.press(GamePress.HOLD_GAMEPAD)
        assertEquals(listOf("film", "film"), opened)

        handler.press(GamePress.TOUCH_LONG_PRESS)
        verify(exactly = 1) { viewModel.openMenu() }
    }

    @Test
    fun `search and filter can be put on a button and need no title`() {
        state.value = MediaLibraryUiState(libraries = listOf(library), isLoading = false)
        table = checkNotNull(
            GameButtons().withGlobal(GameButtons.X_PRESS, GameButtonAction.SEARCH)
                ?.withOverride(GameButtonView.MEDIA, GameButtons.Y_HOLD, GameButtonAction.FILTER)
        )

        handler.onContextMenu()
        verify(exactly = 1) { search.open() }

        assertTrue(handler.armsHold(GamepadEvent.SecondaryAction))
        handler.onLongSecondaryAction()
        assertTrue(filter.state.value.isOpen)
    }

    @Test
    fun `a button does nothing to a title while the search field has focus`() {
        state.value = state.value.copy(search = MediaSearchUi(items = listOf(film)))

        handler.onSecondaryAction()
        handler.onContextMenu()

        assertTrue(opened.isEmpty())
        verify(exactly = 0) { viewModel.toggleFavorite(any()) }
    }
}
