package com.nendo.argosy.ui.screens.audiobooks

import com.nendo.argosy.ui.gamesview.GamesViewDirection.DOWN
import com.nendo.argosy.ui.gamesview.GamesViewDirection.LEFT
import com.nendo.argosy.ui.gamesview.GamesViewDirection.RIGHT
import com.nendo.argosy.ui.gamesview.GamesViewDirection.UP
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class BooksUiStateTest {

    private val library = ('A'..'J').map { book("$it") }
    private val heard = listOf(book("C", position = 5.0), book("F", position = 5.0))

    private fun state(books: List<BookUi> = library, listening: List<BookUi> = heard, choice: BookChoice = BookChoice()) =
        BooksUiState(columns = 4).withListing(bookListingOf(BookShelves(books, listening), choice))

    private fun BooksUiState.press(vararg steps: com.nendo.argosy.ui.gamesview.GamesViewDirection): BooksUiState =
        steps.fold(this) { state, step -> state.moved(step) ?: state }

    private val BooksUiState.title: String? get() = (focusedTile as? BookTile.Book)?.book?.title

    @Test
    fun `the page opens on the book listened to last`() {
        assertEquals(BooksZone.LISTENING, state().zone)
        assertEquals("C", state().title)
        assertEquals(BooksZone.LIBRARY, state(listening = emptyList()).zone)
    }

    @Test
    fun `down goes to the library and up comes back to the same card`() {
        val onSecondCard = state().press(RIGHT)
        val inLibrary = onSecondCard.press(DOWN)

        assertEquals("F", onSecondCard.title)
        assertEquals("A", inLibrary.title)
        assertEquals("F", inLibrary.press(UP).title)
        assertEquals(BooksZone.HEADER, inLibrary.press(UP, UP).zone)
        assertEquals("F", inLibrary.press(UP, UP).title)
        assertEquals("F", inLibrary.press(UP, UP, DOWN).title)
    }

    @Test
    fun `left from the first column reaches the letters and right goes back to the books`() {
        val onLetters = state().press(DOWN, DOWN, LEFT)

        assertEquals(BooksZone.JUMP_LIST, onLetters.zone)
        assertEquals("F", onLetters.press(DOWN, RIGHT).title)
        assertNull(onLetters.moved(LEFT))
    }

    @Test
    fun `a refresh keeps focus on the same book`() {
        val onE = state().press(DOWN, DOWN)
        val refreshed = onE.withListing(bookListingOf(BookShelves(listOf(book("AA")) + library, heard), BookChoice()))

        assertEquals("E", onE.title)
        assertEquals("E", refreshed.title)
    }

    @Test
    fun `books that arrive before anything in the library was focused leave it at its top`() {
        val early = state(books = listOf(book("F")))
        val loaded = early.withListing(bookListingOf(BookShelves(library, heard), BookChoice()))

        assertEquals("A", loaded.press(DOWN).title)
    }

    @Test
    fun `finishing the last book in progress moves focus to the library`() {
        val finished = state().withListing(bookListingOf(BookShelves(library), BookChoice()))

        assertEquals(BooksZone.LIBRARY, finished.zone)
        assertEquals("A", finished.title)
    }

    @Test
    fun `leaving a series returns to it, and a new view starts at its top`() {
        val inSeries = listOf(book("One", series = "Ash"), book("Two", series = "Birch"), book("Three", series = "Cedar"))
        val series = BookChoice(BooksView.SERIES)
        val opened = state(inSeries, emptyList(), series.copy(groupName = "Birch"))
        val left = opened.copy(returnTo = BookTile.groupKey("Birch")).withListing(bookListingOf(BookShelves(inSeries), series))

        assertEquals("Birch", (left.focusedTile as BookTile.Group).group.name)
        assertNull(left.returnTo)
        assertEquals(0, left.withListing(bookListingOf(BookShelves(inSeries), BookChoice(BooksView.AUTHORS))).tileIndex)
    }

    @Test
    fun `filters changed from the library keep focus there`() {
        val inLibrary = state().press(DOWN, RIGHT)
        val resorted = inLibrary.withListing(
            bookListingOf(BookShelves(library, heard), BookChoice(filters = BookFilters(show = BookShow.NOT_STARTED)))
        )

        assertEquals(BooksZone.LIBRARY, resorted.zone)
    }

    @Test
    fun `the other screen describes the book in focus, and nothing when there is none`() {
        val onF = state().press(RIGHT)

        assertEquals(BookTile.Book(heard[1]), onF.showcaseSlot()?.state?.tile)
        assertNull(BooksUiState().showcaseSlot())
        assertNull(onF.copy(search = BookSearchUi()).showcaseSlot())
    }

    @Test
    fun `search moves between the field and its results`() {
        val searching = state().copy(search = BookSearchUi(draft = "a").withResults(library.take(5)))

        assertNull(searching.title)
        assertEquals("A", searching.press(DOWN).title)
        assertEquals("E", searching.press(DOWN, DOWN).title)
        assertNull(searching.press(DOWN, UP).title)
    }
}
