package com.nendo.argosy.ui.screens.media

import com.nendo.argosy.ui.gamesview.GamesViewDirection
import com.nendo.argosy.ui.screens.media.delegates.MediaSearchDelegate
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class MediaSearchDelegateTest {

    private val film = MediaItemUi(itemId = "film", title = "Film", posterUrl = "", backdropUrl = "", thumbUrl = "")
    private val state = MutableStateFlow(MediaLibraryUiState())
    private val asked = mutableListOf<String>()

    private fun TestScope.opened() = MediaSearchDelegate(this, state) { query ->
        asked += query
        if (query.startsWith("fi")) listOf(film) else emptyList()
    }.apply { open() }

    private val search get() = checkNotNull(state.value.search)

    @Test
    fun `typing searches once it rests and leaves focus in the field`() = runTest {
        val delegate = opened()
        delegate.setDraft("f")
        advanceTimeBy(100)
        delegate.setDraft("fi")
        advanceUntilIdle()

        assertEquals(listOf("fi"), asked)
        assertEquals(listOf(film), search.items)
        assertTrue(search.onField)
        assertTrue(search.keyboardOpen)
    }

    @Test
    fun `closing the keyboard keeps the results, and down reaches them`() = runTest {
        val delegate = opened()
        delegate.setDraft("fi")
        delegate.closeKeyboard()
        advanceUntilIdle()

        assertEquals(listOf(film), search.items)
        assertTrue(delegate.move(GamesViewDirection.DOWN))
        assertFalse(search.onField)
    }

    @Test
    fun `submitting searches at once and moves onto the results`() = runTest {
        val delegate = opened()
        delegate.setDraft("fi")
        delegate.submit()
        advanceUntilIdle()

        assertEquals(listOf("fi"), asked)
        assertFalse(search.keyboardOpen)
        assertFalse(search.onField)
    }

    @Test
    fun `clearing the field clears the results`() = runTest {
        val delegate = opened()
        delegate.setDraft("fi")
        advanceUntilIdle()
        delegate.setDraft("")
        advanceUntilIdle()

        assertEquals(MediaSearchStatus.IDLE, search.status)
        assertTrue(search.items.isEmpty())
        assertTrue(search.keyboardOpen)
    }
}
