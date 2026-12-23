package com.nendo.argosy.ui.screens.media

import com.nendo.argosy.ui.input.InputResult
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
    private val viewModel = mockk<MediaLibraryViewModel>(relaxed = true).also {
        every { it.uiState } returns state
        every { it.filter } returns filter
        every { it.search } returns search
        every { it.quickNavigationEnabled } returns quickNavigation
        every { it.openFilter() } answers { filter.open() }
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
        handler.onContextMenu()
        assertTrue(filter.state.value.isOpen)

        val presses = listOf<() -> InputResult>(
            handler::onUp, handler::onDown, handler::onLeft, handler::onRight, handler::onSelect, handler::onLongConfirm,
            handler::onLongSelect, handler::onSecondaryAction, handler::onPrevSection, handler::onNextSection,
            handler::onPrevTrigger, handler::onNextTrigger, handler::onRightStickDown, handler::onRightStickClick
        )
        for (press in presses) {
            filter.open()
            assertTrue(press().handled)
        }

        verify(exactly = 0) {
            viewModel.move(any())
            viewModel.openMenu()
            viewModel.cycleTab(any())
            viewModel.jumpSection(any())
        }
        assertTrue(opened.isEmpty())
    }

    @Test
    fun `back closes the filter, then the search, then the page`() {
        handler.onContextMenu()
        handler.onBack()
        assertFalse(filter.state.value.isOpen)
        assertEquals(0, left)

        state.value = state.value.copy(search = MediaSearchUi())
        handler.onBack()
        verify(exactly = 1) { search.close() }
        assertEquals(0, left)

        state.value = state.value.copy(search = null)
        handler.onBack()
        assertEquals(1, left)
    }

    @Test
    fun `the triggers jump a letter and the bumpers change tabs, or the triggers do with quick navigation on`() {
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
    fun `the details button works on a title and not in the search field`() {
        handler.onSecondaryAction()
        state.value = state.value.copy(search = MediaSearchUi(items = listOf(film)))
        handler.onSecondaryAction()

        assertEquals(listOf("film"), opened)
    }
}
