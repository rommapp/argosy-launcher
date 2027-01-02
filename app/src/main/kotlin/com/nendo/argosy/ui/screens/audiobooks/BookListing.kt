package com.nendo.argosy.ui.screens.audiobooks

import androidx.annotation.StringRes
import com.nendo.argosy.R
import com.nendo.argosy.data.model.ActiveSort
import com.nendo.argosy.data.model.SortableProps
import com.nendo.argosy.data.model.computeGenericSections
import java.text.Collator

private const val SECONDS_PER_MINUTE = 60
private val BETWEEN_AUTHORS = Regex(", (?!(?:Jr|Sr|II|III|IV|PhD|MD)\\b)")

/**
 * A way to look through the books. [LISTENING] is the landing page. It has the whole library under
 * the books in progress, except on the Classic bookcase, which keeps the library on a shelf of its
 * own, [BOOKS]. [tabRes] is the name that shelf goes by.
 */
enum class BooksView(@StringRes val labelRes: Int, @StringRes val tabRes: Int) {
    LISTENING(R.string.books_view_audiobooks, R.string.books_tab_listening),
    BOOKS(R.string.books_view_audiobooks, R.string.books_tab_books),
    SERIES(R.string.books_view_series, R.string.books_tab_series),
    AUTHORS(R.string.books_view_authors, R.string.books_tab_authors);

    val isGrouped: Boolean get() = this == SERIES || this == AUTHORS

    companion object {
        fun shown(onBookcase: Boolean): List<BooksView> = entries.filter { onBookcase || it != BOOKS }
    }
}

/**
 * What the page is asked to list: a view with its filters, and the series or author opened in it.
 */
data class BookChoice(
    val view: BooksView = BooksView.LISTENING,
    val groupName: String? = null,
    val filters: BookFilters = BookFilters()
)

data class BookSectionStart(val label: String, val index: Int)

/**
 * The answer to a [choice]. [sections] is where each group of the sort begins in [tiles], and
 * [isFilteredOut] marks books that are all hidden by the filters.
 */
data class BookListing(
    val choice: BookChoice = BookChoice(),
    val listening: List<BookUi> = emptyList(),
    val tiles: List<BookTile> = emptyList(),
    val sections: List<BookSectionStart> = emptyList(),
    val isFilteredOut: Boolean = false
)

internal fun bookListingOf(shelves: BookShelves, choice: BookChoice): BookListing {
    val admitted = shelves.books.filter(choice.filters::admits)
    val isFilteredOut = admitted.isEmpty() && shelves.books.isNotEmpty()
    if (!choice.view.isGrouped) {
        val (books, sections) = sortedBooks(admitted, choice.filters)
        val listening = shelves.listening.filter { choice.view == BooksView.LISTENING && choice.filters.admitsServerOf(it) }
        return BookListing(choice, listening, books.map(BookTile::Book), sections, isFilteredOut)
    }
    val groups = if (choice.view == BooksView.SERIES) seriesOf(admitted) else authorsOf(admitted)
    val tiles = if (choice.groupName == null) {
        groups.map(BookTile::Group)
    } else {
        groups.firstOrNull { it.name == choice.groupName }?.books.orEmpty().map(BookTile::Book)
    }
    return BookListing(choice, tiles = tiles, isFilteredOut = isFilteredOut)
}

private fun sortedBooks(books: List<BookUi>, filters: BookFilters): Pair<List<BookUi>, List<BookSectionStart>> {
    val falling = computeGenericSections(books, ActiveSort(filters.sort.option), BookSortProps(filters.sort))
    val sections = when {
        filters.descending -> falling
        filters.sort.isNumeric -> falling.reversed().map { it.copy(items = it.items.reversed()) }
        else -> falling.reversed()
    }
    var start = 0
    val starts = sections.map { section ->
        BookSectionStart(section.sidebarLabel, start).also { start += section.items.size }
    }
    return sections.flatMap { it.items } to starts
}

internal fun seriesOf(books: List<BookUi>): List<BookGroupUi> {
    val names = Collator.getInstance()
    return books.filter { it.seriesName != null }
        .groupBy { it.seriesName.orEmpty() }
        .map { (name, inSeries) -> BookGroupUi(name, inSeries.sortedWith(IN_SERIES)) }
        .sortedWith { one, other -> names.compare(one.name, other.name) }
}

internal fun authorsOf(books: List<BookUi>): List<BookGroupUi> {
    val names = Collator.getInstance()
    return books.flatMap { book -> book.authors.map { it to book } }
        .groupBy({ it.first }, { it.second })
        .map { (name, written) -> BookGroupUi(name, written.sortedWith(BY_AUTHOR)) }
        .sortedWith { one, other -> names.compare(one.lastNameFirst(), other.lastNameFirst()) }
}

private val BookUi.authors: List<String>
    get() = author?.split(BETWEEN_AUTHORS)?.map { it.trim() }?.filter { it.isNotEmpty() }.orEmpty()

private fun BookGroupUi.lastNameFirst(): String =
    books.firstOrNull { it.author == name }?.authorSort ?: "${name.substringAfterLast(' ')} $name"

private val IN_SERIES = compareBy<BookUi> { it.seriesSequence?.toDoubleOrNull() ?: Double.MAX_VALUE }
    .thenBy { it.year ?: Int.MAX_VALUE }
    .thenBy { it.sortTitle }

private val BY_AUTHOR = compareBy<BookUi> { it.year ?: Int.MAX_VALUE }.thenBy { it.sortTitle }

internal fun booksMatching(books: List<BookUi>, query: String): List<BookUi> {
    val wanted = query.trim()
    if (wanted.isEmpty()) return emptyList()
    return books.filter { book ->
        listOf(book.title, book.author, book.narrator, book.seriesName).any { it?.contains(wanted, ignoreCase = true) == true }
    }.sortedBy { book ->
        when {
            book.title.startsWith(wanted, ignoreCase = true) || book.sortTitle.startsWith(wanted, ignoreCase = true) -> 0
            book.title.contains(wanted, ignoreCase = true) -> 1
            else -> 2
        }
    }
}

private class BookSortProps(private val sort: BookSort) : SortableProps<BookUi> {
    override fun isInstalled(item: BookUi) = false
    override fun isFavorite(item: BookUi) = false
    override fun sortTitle(item: BookUi): String =
        if (sort == BookSort.AUTHOR) "${item.authorSort ?: item.author.orEmpty()} ${item.sortTitle}".trim() else item.sortTitle
    override fun rating(item: BookUi): Float? = null
    override fun userRating(item: BookUi) = 0
    override fun userDifficulty(item: BookUi) = 0
    override fun releaseYear(item: BookUi) = item.year
    override fun playCount(item: BookUi) = 0
    override fun playTimeMinutes(item: BookUi) = (item.durationSeconds / SECONDS_PER_MINUTE).toInt()
    override fun lastPlayedEpochMilli(item: BookUi): Long? = null
    override fun addedAtEpochMilli(item: BookUi) = item.addedAtMillis
}
