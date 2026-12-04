package com.nendo.argosy.ui.navigation

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NavRingMergeTest {

    private val home = NavRing.token(Screen.Home.route)
    private val library = NavRing.token(Screen.Library.route)
    private val saveSync = NavRing.token(Screen.SaveSync.route)
    private val downloads = NavRing.token(Screen.Downloads.route)
    private val settings = NavRing.token(Screen.Settings.route)

    private val stored = listOf(home, saveSync, library, downloads, settings)
    private val hidden = setOf(saveSync)

    @Test
    fun `a hidden page is left out of the visible ring and the editor rows`() {
        assertEquals(listOf(home, library, downloads, settings), NavRing.visible(stored, hidden))
        assertFalse(saveSync in NavRing.rows(stored, hidden))
    }

    @Test
    fun `an edit on the visible ring keeps the hidden page enabled`() {
        val edited = listOf(home, downloads, library, settings)

        val merged = NavRing.merge(edited, stored, hidden)

        assertEquals(listOf(home, downloads, library, settings, saveSync), merged)
    }

    @Test
    fun `the hidden page comes back once nothing hides it`() {
        val merged = NavRing.merge(NavRing.visible(stored, hidden), stored, hidden)

        assertTrue(saveSync in NavRing.visible(merged, emptySet()))
        assertTrue(saveSync in NavRing.rows(merged, emptySet()).take(merged.size))
    }

    @Test
    fun `a reorder on the visible list lands in the stored order`() {
        val visible = NavRing.visible(stored, hidden)
        val reordered = visible.toMutableList().apply { add(0, removeAt(indexOf(downloads))) }

        val merged = NavRing.merge(reordered, stored, hidden)

        assertEquals(listOf(downloads, home, library, settings), NavRing.visible(merged, hidden))
        assertEquals(saveSync, merged.last())
    }

    @Test
    fun `with nothing hidden merge is the edited ring`() {
        val edited = listOf(home, library, settings)

        assertEquals(edited, NavRing.merge(edited, stored, emptySet()))
    }

    @Test
    fun `a page that was never enabled and is hidden stays out of the merge`() {
        val ring = listOf(home, library, settings)

        assertEquals(ring, NavRing.merge(ring, ring, setOf(saveSync)))
    }
}
