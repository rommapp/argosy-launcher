package com.nendo.argosy.ui.screens.audiobooks.retro

import com.nendo.argosy.ui.gamesview.GamesViewDirection
import com.nendo.argosy.ui.gamesview.GamesViewDirection.DOWN
import com.nendo.argosy.ui.gamesview.GamesViewDirection.LEFT
import com.nendo.argosy.ui.gamesview.GamesViewDirection.RIGHT
import com.nendo.argosy.ui.gamesview.GamesViewDirection.UP
import com.nendo.argosy.ui.screens.audiobooks.BookChoice
import com.nendo.argosy.ui.screens.audiobooks.BookShelves
import com.nendo.argosy.ui.screens.audiobooks.BookTile
import com.nendo.argosy.ui.screens.audiobooks.BookUi
import com.nendo.argosy.ui.screens.audiobooks.BooksHeaderButton
import com.nendo.argosy.ui.screens.audiobooks.BooksUiState
import com.nendo.argosy.ui.screens.audiobooks.BooksView
import com.nendo.argosy.ui.screens.audiobooks.BooksZone
import com.nendo.argosy.ui.screens.audiobooks.book
import com.nendo.argosy.ui.screens.audiobooks.bookListingOf
import com.nendo.argosy.ui.screens.music.retro.RetroShelfLayout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BookcaseTest {

    private val library = ('A'..'J').map { book("$it") }
    private val heard = listOf(book("C", position = 5.0), book("F", position = 5.0))
    private val screens = listOf(640 to 340, 640 to 287, 480 to 287, 413 to 287, 640 to 267, 360 to 300, 360 to 727)

    private fun bookcase(view: BooksView = BooksView.LISTENING, listening: List<BookUi> = heard) =
        BooksUiState(isBookcase = true, choice = BookChoice(view))
            .withListing(bookListingOf(BookShelves(library, listening), BookChoice(view)))

    private fun BooksUiState.press(vararg steps: GamesViewDirection): BooksUiState =
        steps.fold(this) { state, step -> state.moved(step) ?: state }

    private val BooksUiState.title: String? get() = (focusedTile as? BookTile.Book)?.book?.title

    @Test
    fun `the first shelf has the books in progress only`() {
        assertEquals("C", bookcase().title)
        assertEquals("F", bookcase().press(RIGHT, RIGHT, RIGHT).title)
        assertNull(bookcase().press(RIGHT).moved(RIGHT))
        assertNull(bookcase().moved(DOWN))
    }

    @Test
    fun `the shelf of every book is its own, and only in Classic`() {
        assertEquals("C", bookcase(BooksView.BOOKS).press(RIGHT, RIGHT).title)
        assertTrue(bookcase(BooksView.BOOKS).listening.isEmpty())
        assertTrue(BooksView.BOOKS in bookcase().views)
        assertFalse(BooksView.BOOKS in BooksUiState().views)
    }

    @Test
    fun `up goes to the tabs, where left and right change the shelf and then reach the buttons`() {
        val onTabs = bookcase().press(UP)
        assertEquals(BooksZone.HEADER, onTabs.zone)
        assertEquals("C", onTabs.title)
        assertNull(onTabs.moved(LEFT))
        assertEquals(BooksView.BOOKS, onTabs.press(RIGHT).choice.view)

        val onAuthors = bookcase(BooksView.AUTHORS).press(UP)
        val onFilter = onAuthors.press(RIGHT)
        assertEquals(BooksHeaderButton.FILTER, onFilter.headerButton)
        assertEquals(BooksView.AUTHORS, onFilter.choice.view)
        assertEquals(BooksHeaderButton.SEARCH, onFilter.press(RIGHT).headerButton)
        assertEquals(BooksHeaderButton.SWITCHER, onFilter.press(LEFT).headerButton)
        assertEquals(BooksZone.LIBRARY, onFilter.press(DOWN).zone)
    }

    @Test
    fun `an empty shelf keeps focus on the tabs`() {
        val empty = bookcase(listening = emptyList()).press(UP)

        assertNull(empty.focusedTile)
        assertNull(empty.moved(DOWN))
        assertEquals(BooksView.BOOKS, empty.press(RIGHT).choice.view)
    }

    @Test
    fun `books stand beside the one facing forward without touching it or each other`() {
        val tiles = library.map(BookTile::Book)
        for ((width, height) in screens) for (square in listOf(true, false)) for (covers in listOf(true, false)) {
            val layout = BookcaseLayout(RetroShelfLayout(width, height), square)
            val stands = layout.beside(tiles, focus = 4, showsCovers = covers).sortedBy { it.left }
            val (before, after) = stands.partition { it.index < 4 }

            assertTrue(before.last().left + before.last().width <= layout.frontLeft)
            assertTrue(after.first().left >= layout.frontLeft + layout.covers.front.width + PAGES_DEPTH)
            stands.zipWithNext { one, next -> assertTrue(next.index > one.index && next.left >= one.left + one.width) }
            assertTrue(layout.frontTop > 24)
        }
    }

    @Test
    fun `longer books are thicker, up to a point`() {
        val layout = BookcaseLayout(RetroShelfLayout(640, 340), square = false)
        val (short, long, endless) = listOf(1.0, 12.0, 90.0).map { layout.spineWidth(book("A", hours = it)) }

        assertTrue(short < long)
        assertTrue(long < endless)
        assertEquals(endless, layout.spineWidth(book("A", hours = 200.0)))
    }

    @Test
    fun `a spine leaves out the article`() {
        assertEquals("Time Machine", spineTitle(book("The Time Machine", sortTitle = "Time Machine, The")))
        assertEquals("Study in Scarlet", spineTitle(book("A Study in Scarlet")))
        assertEquals("Anthem", spineTitle(book("Anthem")))
    }

    @Test
    fun `a book's page fits its windows and its cover on every screen`() {
        for ((width, height) in screens) for (square in listOf(true, false)) {
            val layout = RetroBookLayout(width, height, square)
            val windows = listOf(layout.info, layout.player, layout.chapters)

            windows.forEach { assertTrue(it.x + it.width <= width && it.y + it.height <= height) }
            assertTrue(layout.player.y + layout.player.height <= layout.chapters.y)
            assertTrue(layout.chapters.height >= 75)
            assertTrue(layout.textWidth >= 90)
            assertTrue(layout.coverLeft >= 0 && INFO_PAD + layout.cover.height <= layout.info.height)
            if (layout.isStacked) assertTrue(layout.textLeft >= layout.coverLeft + layout.cover.width)
        }
    }
}
