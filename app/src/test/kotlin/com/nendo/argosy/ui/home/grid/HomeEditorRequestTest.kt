package com.nendo.argosy.ui.home.grid

import com.nendo.argosy.ui.components.EditorLevel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class HomeEditorRequestTest {

    private val request = HomeEditorRequest()

    private class Home(val showing: MutableStateFlow<Boolean>, val customGrid: MutableStateFlow<Boolean>) {
        val opened = mutableListOf<EditorLevel>()
    }

    private fun TestScope.home(showing: Boolean, customGrid: Boolean = true): Home {
        val home = Home(MutableStateFlow(showing), MutableStateFlow(customGrid))
        request.claims(home.showing, home.customGrid)
            .onEach { home.opened += it }
            .launchIn(backgroundScope)
        return home
    }

    @Test
    fun `nothing is pending until a level is requested`() {
        assertNull(request.pending.value)
        assertNull(request.consume())
    }

    @Test
    fun `a request is handed out exactly once`() {
        request.request(EditorLevel.TILE)

        request.consume()

        assertNull(request.consume())
        assertNull(request.pending.value)
    }

    @Test
    fun `a later request replaces one not yet consumed`() {
        request.request(EditorLevel.ALL)
        request.request(EditorLevel.TILE)

        assertEquals(EditorLevel.TILE, request.consume())
        assertNull(request.consume())
    }

    @Test
    fun `the showing Home takes the request and a hidden Home does not`() = runTest(UnconfinedTestDispatcher()) {
        val hidden = home(showing = false)
        val shown = home(showing = true)

        request.request(EditorLevel.ALL)

        assertEquals(listOf(EditorLevel.ALL), shown.opened)
        assertEquals(emptyList<EditorLevel>(), hidden.opened)
        assertNull(request.pending.value)
    }

    @Test
    fun `a hidden Home registered last still leaves the request to the showing one`() =
        runTest(UnconfinedTestDispatcher()) {
            val shown = home(showing = true)
            val hidden = home(showing = false)

            request.request(EditorLevel.TILE)

            assertEquals(listOf(EditorLevel.TILE), shown.opened)
            assertEquals(emptyList<EditorLevel>(), hidden.opened)
        }

    @Test
    fun `a request made while no Home shows waits for the Home that comes back`() =
        runTest(UnconfinedTestDispatcher()) {
            val returning = home(showing = false)
            val elsewhere = home(showing = false)

            request.request(EditorLevel.ALL)
            assertEquals(EditorLevel.ALL, request.pending.value)

            returning.showing.value = true

            assertEquals(listOf(EditorLevel.ALL), returning.opened)
            assertEquals(emptyList<EditorLevel>(), elsewhere.opened)
            elsewhere.showing.value = true
            assertEquals(emptyList<EditorLevel>(), elsewhere.opened)
        }

    @Test
    fun `a showing Home off the custom grid waits until the grid is its layout`() =
        runTest(UnconfinedTestDispatcher()) {
            val home = home(showing = true, customGrid = false)

            request.request(EditorLevel.ALL)
            assertEquals(emptyList<EditorLevel>(), home.opened)

            home.customGrid.value = true

            assertEquals(listOf(EditorLevel.ALL), home.opened)
        }

    @Test
    fun `a Home that stops showing takes nothing until it shows again`() = runTest(UnconfinedTestDispatcher()) {
        val home = home(showing = true)
        home.showing.value = false

        request.request(EditorLevel.TILE)
        assertEquals(emptyList<EditorLevel>(), home.opened)

        home.showing.value = true

        assertEquals(listOf(EditorLevel.TILE), home.opened)
    }
}
