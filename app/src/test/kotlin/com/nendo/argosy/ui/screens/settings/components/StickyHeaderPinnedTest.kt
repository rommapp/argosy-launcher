package com.nendo.argosy.ui.screens.settings.components

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class StickyHeaderPinnedTest {

    private val headers = setOf(0, 5, 9)

    @Test
    fun anUnscrolledListPinsNothing() {
        assertFalse(stickyHeaderPinned(firstVisibleIndex = 0, firstVisibleOffset = 0, headerListIndices = headers))
    }

    @Test
    fun scrollingPastTheFirstHeaderPinsIt() {
        assertTrue(stickyHeaderPinned(firstVisibleIndex = 0, firstVisibleOffset = 12, headerListIndices = headers))
        assertTrue(stickyHeaderPinned(firstVisibleIndex = 3, firstVisibleOffset = 0, headerListIndices = headers))
        assertTrue(stickyHeaderPinned(firstVisibleIndex = 9, firstVisibleOffset = 4, headerListIndices = headers))
    }

    @Test
    fun rowsAboveTheFirstHeaderAreNeverMasked() {
        val lateHeaders = setOf(4, 8)
        assertFalse(stickyHeaderPinned(firstVisibleIndex = 2, firstVisibleOffset = 30, headerListIndices = lateHeaders))
        assertTrue(stickyHeaderPinned(firstVisibleIndex = 4, firstVisibleOffset = 30, headerListIndices = lateHeaders))
    }

    @Test
    fun aListWithoutHeadersPinsNothing() {
        assertFalse(stickyHeaderPinned(firstVisibleIndex = 6, firstVisibleOffset = 30, headerListIndices = emptySet()))
    }
}
