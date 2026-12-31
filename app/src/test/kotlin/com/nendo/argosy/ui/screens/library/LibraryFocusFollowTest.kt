package com.nendo.argosy.ui.screens.library

import org.junit.Assert.assertEquals
import org.junit.Test

class LibraryFocusFollowTest {

    private val shelf = listOf(1L, 2L, 3L, 4L)

    @Test
    fun `the cursor stays on a game its download moved to the front`() {
        assertEquals(0, focusAfterChange(shelf, 2, listOf(3L, 1L, 2L, 4L), sameView = true))
    }

    @Test
    fun `the cursor stays on its game when another one moves past it`() {
        assertEquals(2, focusAfterChange(shelf, 1, listOf(4L, 1L, 2L, 3L), sameView = true))
        assertEquals(0, focusAfterChange(shelf, 1, listOf(2L, 3L, 4L, 1L), sameView = true))
    }

    @Test
    fun `a game that is gone leaves the cursor in its place`() {
        assertEquals(1, focusAfterChange(shelf, 1, listOf(1L, 3L, 4L), sameView = true))
        assertEquals(1, focusAfterChange(shelf, 3, listOf(1L, 2L), sameView = true))
    }

    @Test
    fun `another view doesn't look for the old game`() {
        assertEquals(0, focusAfterChange(shelf, 0, listOf(5L, 6L, 1L), sameView = false))
        assertEquals(0, focusAfterChange(emptyList(), 3, shelf, sameView = true))
        assertEquals(0, focusAfterChange(shelf, 3, emptyList(), sameView = true))
    }
}
