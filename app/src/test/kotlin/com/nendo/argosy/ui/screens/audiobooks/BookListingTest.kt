package com.nendo.argosy.ui.screens.audiobooks

import com.nendo.argosy.data.local.entity.AudiobookEntity
import com.nendo.argosy.data.local.entity.AudiobookProgressEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.time.Instant

class BookListingTest {

    private fun titles(books: List<BookUi>, choice: BookChoice = BookChoice()): List<String> =
        bookListingOf(BookShelves(books), choice).tiles.map { tile ->
            when (tile) {
                is BookTile.Book -> tile.book.title
                is BookTile.Group -> tile.group.name
            }
        }

    private fun sorted(books: List<BookUi>, vararg presses: BookSort): List<String> =
        titles(books, BookChoice(filters = presses.fold(BookFilters()) { filters, sort -> filters.sortedBy(sort) }))

    @Test
    fun `books are listed by sort title with a jump label per letter`() {
        val books = listOf(book("The Moon", sortTitle = "Moon, The"), book("Ash"), book("Apple"), book("1984"))
        val listing = bookListingOf(BookShelves(books), BookChoice())

        assertEquals(listOf("1984", "Apple", "Ash", "The Moon"), titles(books))
        assertEquals(listOf("#", "A", "M"), listing.sections.map { it.label })
        assertEquals(listOf(0, 1, 3), listing.sections.map { it.index })
    }

    @Test
    fun `length goes shortest first and turns around when picked again`() {
        val books = listOf(book("Mid", hours = 12.0), book("Long", hours = 19.0), book("Short", hours = 2.0), book("Mid 2", hours = 15.0))

        assertEquals(listOf("Short", "Mid", "Mid 2", "Long"), sorted(books, BookSort.LENGTH))
        assertEquals(listOf("Long", "Mid 2", "Mid", "Short"), sorted(books, BookSort.LENGTH, BookSort.LENGTH))
    }

    @Test
    fun `newest year comes first`() {
        val books = listOf(book("Old", year = 1897), book("New", year = 2021), book("Newer", year = 2023))

        assertEquals(listOf("Newer", "New", "Old"), sorted(books, BookSort.YEAR))
    }

    @Test
    fun `authors sort by last name`() {
        val books = listOf(
            book("B", author = "Zoe Ames", authorSort = "Ames, Zoe"),
            book("A", author = "Ann Zed", authorSort = "Zed, Ann")
        )

        assertEquals(listOf("B", "A"), sorted(books, BookSort.AUTHOR))
        assertEquals(listOf("Zoe Ames", "Ann Zed"), titles(books, BookChoice(BooksView.AUTHORS)))
    }

    @Test
    fun `a book by two people is under both, and a Jr stays with the name`() {
        val books = listOf(book("Both", author = "Terry Hill, Neil Marsh"), book("Dream", author = "Martin King, Jr."))

        assertEquals(listOf("Terry Hill", "Martin King, Jr.", "Neil Marsh").toSet(), titles(books, BookChoice(BooksView.AUTHORS)).toSet())
    }

    @Test
    fun `a series lists its books in order, ten after nine`() {
        val books = listOf(
            book("Ten", series = "Night", sequence = "10"), book("Nine", series = "Night", sequence = "9"),
            book("Half", series = "Night", sequence = "1.5"), book("Alone")
        )

        assertEquals(listOf("Night"), titles(books, BookChoice(BooksView.SERIES)))
        assertEquals(listOf("Half", "Nine", "Ten"), titles(books, BookChoice(BooksView.SERIES, groupName = "Night")))
    }

    @Test
    fun `filters hide books, and hiding all of them is told apart from having none`() {
        val books = listOf(
            book("New", genres = listOf("Horror")), book("Going", position = 60.0), book("Done", isFinished = true)
        )
        fun shown(filters: BookFilters) = bookListingOf(BookShelves(books), BookChoice(filters = filters))

        assertEquals(1, shown(BookFilters(show = BookShow.NOT_STARTED)).tiles.size)
        assertEquals(1, shown(BookFilters(show = BookShow.STARTED)).tiles.size)
        assertEquals(1, shown(BookFilters(show = BookShow.FINISHED)).tiles.size)
        assertTrue(shown(BookFilters(genres = setOf("Romance"))).isFilteredOut)
        assertFalse(bookListingOf(BookShelves(), BookChoice()).isFilteredOut)
    }

    @Test
    fun `search finds titles, authors, narrators and series, titles that start with it first`() {
        val books = listOf(
            book("Under the Sun", author = "Ann Lee"), book("Plain", narrator = "Sunny Day"),
            book("The Sun Rises", sortTitle = "Sun Rises, The"), book("Moon")
        )

        assertEquals(listOf("The Sun Rises", "Under the Sun", "Plain"), booksMatching(books, " sun ").map { it.title })
        assertTrue(booksMatching(books, "  ").isEmpty())
    }

    @Test
    fun `listening holds started books, the latest first, without hidden or finished ones`() {
        fun entity(id: String) = AudiobookEntity(
            serverId = "s", itemId = id, libraryId = "l", mediaId = null, title = id, sortTitle = id, subtitle = null,
            author = null, authorSort = null, narrator = null, seriesName = null, seriesSequence = null,
            description = null, genres = null, publishedYear = null, language = null, durationSeconds = 100.0,
            sizeBytes = null, addedAt = null, updatedAt = null
        )
        fun progress(id: String, at: Long, finished: Boolean = false, hidden: Boolean = false) = AudiobookProgressEntity(
            "s", id, currentTimeSeconds = 10.0, isFinished = finished, isHidden = hidden, lastUpdate = Instant.ofEpochMilli(at)
        )

        val shelves = bookShelvesOf(
            library = listOf("a", "b", "c", "d", "e").map(::entity),
            progress = listOf(progress("a", 1), progress("b", 9), progress("c", 5, finished = true), progress("d", 7, hidden = true)),
            onDevice = mapOf(BookKey("s", "b") to File("device")),
            coverUrl = { book, folder -> "${folder ?: "cover"}/${book.itemId}" }
        )

        assertEquals(listOf("b", "a"), shelves.listening.map { it.title })
        assertEquals(5, shelves.books.size)
        assertEquals("cover/e", shelves.books.last().coverUrl)
        assertEquals("device/b", shelves.listening.first().coverUrl)
        assertEquals(listOf("b"), shelves.books.filter(BookShow.DOWNLOADED::admits).map { it.title })
    }
}
