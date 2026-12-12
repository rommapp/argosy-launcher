package com.nendo.argosy.ui.screens.collections

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CollectionsFocusTest {

    private val tabs = listOf(CollectionsTab.YOURS, CollectionsTab.GENRES, CollectionsTab.GAME_MODES)

    private val threeRows = CollectionsSectionShape(rowCount = 3)

    @Test
    fun `down and up walk the rows and stop at the last one`() {
        val focus = CollectionsFocus(index = 1)

        assertEquals(2, focus.moved(0, 1, threeRows, tabs)?.index)
        assertEquals(0, focus.moved(0, -1, threeRows, tabs)?.index)
        assertNull(focus.copy(index = 2).moved(0, 1, threeRows, tabs))
    }

    @Test
    fun `up from the first row moves onto the strip and down returns to the rows`() {
        val onStrip = CollectionsFocus().moved(0, -1, threeRows, tabs)

        assertEquals(CollectionsFocus(onStrip = true), onStrip)
        assertEquals(CollectionsFocus(onStrip = false), onStrip?.moved(0, 1, threeRows, tabs))
    }

    @Test
    fun `up from the strip reaches the View button and only down leaves it`() {
        val strip = CollectionsFocus(tab = CollectionsTab.GENRES, onStrip = true)

        val view = strip.moved(0, -1, threeRows, tabs)!!

        assertEquals(strip.copy(onViewButton = true), view)
        assertEquals(strip, view.moved(0, 1, threeRows, tabs))
        assertNull(view.moved(0, -1, threeRows, tabs))
        assertNull(view.moved(1, 0, threeRows, tabs))
        assertNull(view.moved(-1, 0, threeRows, tabs))
        assertEquals(view.copy(tab = CollectionsTab.GAME_MODES), view.stepped(1, tabs))
    }

    @Test
    fun `left and right move along the strip and stop at its ends`() {
        val strip = CollectionsFocus(tab = CollectionsTab.GENRES, onStrip = true)

        assertEquals(CollectionsTab.GAME_MODES, strip.moved(1, 0, threeRows, tabs)?.tab)
        assertEquals(CollectionsTab.YOURS, strip.moved(-1, 0, threeRows, tabs)?.tab)
        assertNull(strip.copy(tab = CollectionsTab.GAME_MODES).moved(1, 0, threeRows, tabs))
        assertNull(strip.copy(tab = CollectionsTab.YOURS).moved(-1, 0, threeRows, tabs))
    }

    @Test
    fun `left and right do nothing on a shelf with no covers and no jump list`() {
        assertNull(CollectionsFocus(index = 1).moved(1, 0, threeRows, tabs))
        assertNull(CollectionsFocus(index = 1).moved(-1, 0, threeRows, tabs))
    }

    @Test
    fun `the strip of an empty section does not hand focus down`() {
        val strip = CollectionsFocus(tab = CollectionsTab.GENRES, onStrip = true)

        assertNull(strip.moved(0, 1, CollectionsSectionShape(rowCount = 0), tabs))
    }

    @Test
    fun `a shoulder step wraps around the sections and keeps focus where it was`() {
        val rows = CollectionsFocus(tab = CollectionsTab.GAME_MODES, index = 4)
        val strip = CollectionsFocus(tab = CollectionsTab.YOURS, onStrip = true)

        assertEquals(CollectionsFocus(tab = CollectionsTab.YOURS), rows.stepped(1, tabs))
        assertEquals(CollectionsFocus(tab = CollectionsTab.GAME_MODES, onStrip = true), strip.stepped(-1, tabs))
    }

    @Test
    fun `right enters the covers of the open shelf and walks them to the last one`() {
        val section = CollectionsSectionShape(rowCount = 3, coverCount = 2)
        val shelf = CollectionsFocus(index = 1)

        val first = shelf.moved(1, 0, section, tabs)
        val second = first?.moved(1, 0, section, tabs)

        assertEquals(CollectionsFocus(index = 1, cover = 0), first)
        assertEquals(CollectionsFocus(index = 1, cover = 1), second)
        assertNull(second?.moved(1, 0, section, tabs))
    }

    @Test
    fun `left walks back along the covers and returns to the shelf from the first`() {
        val section = CollectionsSectionShape(rowCount = 3, coverCount = 2)
        val second = CollectionsFocus(index = 1, cover = 1)

        val first = second.moved(-1, 0, section, tabs)

        assertEquals(CollectionsFocus(index = 1, cover = 0), first)
        assertEquals(CollectionsFocus(index = 1), first?.moved(-1, 0, section, tabs))
    }

    @Test
    fun `up and down from a cover land on the neighbouring shelf`() {
        val section = CollectionsSectionShape(rowCount = 3, coverCount = 4)
        val cover = CollectionsFocus(index = 1, cover = 2)

        assertEquals(CollectionsFocus(index = 2), cover.moved(0, 1, section, tabs))
        assertEquals(CollectionsFocus(index = 0), cover.moved(0, -1, section, tabs))
        assertEquals(CollectionsFocus(onStrip = true), cover.copy(index = 0).moved(0, -1, section, tabs))
    }

    @Test
    fun `left from a shelf reaches the jump list only where the section has one`() {
        val withJumps = CollectionsSectionShape(rowCount = 6, jumpStarts = listOf(0, 2, 5))
        val shelf = CollectionsFocus(tab = CollectionsTab.GENRES, index = 3)

        assertEquals(shelf.copy(onJumpList = true), shelf.moved(-1, 0, withJumps, tabs))
        assertNull(shelf.moved(-1, 0, CollectionsSectionShape(rowCount = 6), tabs))
    }

    @Test
    fun `the jump list steps a label at a time and right returns to the shelves`() {
        val section = CollectionsSectionShape(rowCount = 6, jumpStarts = listOf(0, 2, 5))
        val jump = CollectionsFocus(tab = CollectionsTab.GENRES, index = 2, onJumpList = true)

        assertEquals(5, jump.moved(0, 1, section, tabs)?.index)
        assertEquals(0, jump.moved(0, -1, section, tabs)?.index)
        assertNull(jump.copy(index = 5).moved(0, 1, section, tabs))
        assertNull(jump.copy(index = 0).moved(0, -1, section, tabs))
        assertEquals(jump.copy(onJumpList = false), jump.moved(1, 0, section, tabs))
        assertNull(jump.moved(-1, 0, section, tabs))
    }

    @Test
    fun `a jump back from inside a label lands on that label's first shelf`() {
        val starts = listOf(0, 2, 5)

        assertEquals(2, shelfJumpTarget(index = 4, delta = -1, jumpStarts = starts))
        assertEquals(0, shelfJumpTarget(index = 2, delta = -1, jumpStarts = starts))
        assertEquals(5, shelfJumpTarget(index = 4, delta = 1, jumpStarts = starts))
        assertNull(shelfJumpTarget(index = 5, delta = 1, jumpStarts = starts))
        assertNull(shelfJumpTarget(index = 1, delta = 1, jumpStarts = emptyList()))
    }

    @Test
    fun `a category shelf shows play time only while open and a collection always does`() {
        assertEquals(true, shelfShowsPlayTime(isCollection = true, open = false))
        assertEquals(true, shelfShowsPlayTime(isCollection = true, open = true))
        assertEquals(false, shelfShowsPlayTime(isCollection = false, open = false))
        assertEquals(true, shelfShowsPlayTime(isCollection = false, open = true))
    }

    @Test
    fun `jump labels are the first letter, with one label for everything else`() {
        assertEquals("A", shelfJumpLabel("action"))
        assertEquals("A", shelfJumpLabel("  Adventure"))
        assertEquals(SHELF_JUMP_OTHER, shelfJumpLabel("2D Fighting"))
        assertEquals(SHELF_JUMP_OTHER, shelfJumpLabel(""))
    }

    @Test
    fun `jump starts keep the first shelf of each label and never repeat one`() {
        val starts = shelfJumpStarts(listOf("2D Fighting", "Action", "Adventure", "Board", "arcade"))

        assertEquals(
            listOf(ShelfJumpStart(SHELF_JUMP_OTHER, 0), ShelfJumpStart("A", 1), ShelfJumpStart("B", 3)),
            starts
        )
    }
}
