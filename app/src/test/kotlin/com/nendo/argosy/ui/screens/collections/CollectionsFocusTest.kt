package com.nendo.argosy.ui.screens.collections

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CollectionsFocusTest {

    private val tabs = listOf(CollectionsTab.YOURS, CollectionsTab.GENRES, CollectionsTab.GAME_MODES)

    @Test
    fun `down and up walk the rows and stop at the last one`() {
        val focus = CollectionsFocus(index = 1)

        assertEquals(2, focus.moved(0, 1, rowCount = 3, tabs = tabs)?.index)
        assertEquals(0, focus.moved(0, -1, rowCount = 3, tabs = tabs)?.index)
        assertNull(focus.copy(index = 2).moved(0, 1, rowCount = 3, tabs = tabs))
    }

    @Test
    fun `up from the first row moves onto the strip and down returns to the rows`() {
        val onStrip = CollectionsFocus().moved(0, -1, rowCount = 3, tabs = tabs)

        assertEquals(CollectionsFocus(onStrip = true), onStrip)
        assertEquals(CollectionsFocus(onStrip = false), onStrip?.moved(0, 1, rowCount = 3, tabs = tabs))
    }

    @Test
    fun `left and right move along the strip and stop at its ends`() {
        val strip = CollectionsFocus(tab = CollectionsTab.GENRES, onStrip = true)

        assertEquals(CollectionsTab.GAME_MODES, strip.moved(1, 0, rowCount = 3, tabs = tabs)?.tab)
        assertEquals(CollectionsTab.YOURS, strip.moved(-1, 0, rowCount = 3, tabs = tabs)?.tab)
        assertNull(strip.copy(tab = CollectionsTab.GAME_MODES).moved(1, 0, rowCount = 3, tabs = tabs))
        assertNull(strip.copy(tab = CollectionsTab.YOURS).moved(-1, 0, rowCount = 3, tabs = tabs))
    }

    @Test
    fun `left and right do nothing on the rows`() {
        assertNull(CollectionsFocus(index = 1).moved(1, 0, rowCount = 3, tabs = tabs))
        assertNull(CollectionsFocus(index = 1).moved(-1, 0, rowCount = 3, tabs = tabs))
    }

    @Test
    fun `the strip of an empty section does not hand focus down`() {
        val strip = CollectionsFocus(tab = CollectionsTab.GENRES, onStrip = true)

        assertNull(strip.moved(0, 1, rowCount = 0, tabs = tabs))
    }

    @Test
    fun `a shoulder step wraps around the sections and keeps focus where it was`() {
        val rows = CollectionsFocus(tab = CollectionsTab.GAME_MODES, index = 4)
        val strip = CollectionsFocus(tab = CollectionsTab.YOURS, onStrip = true)

        assertEquals(CollectionsFocus(tab = CollectionsTab.YOURS), rows.stepped(1, tabs))
        assertEquals(CollectionsFocus(tab = CollectionsTab.GAME_MODES, onStrip = true), strip.stepped(-1, tabs))
    }
}
