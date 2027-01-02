package com.nendo.argosy.ui.screens.audiobooks

import androidx.annotation.StringRes
import com.nendo.argosy.R
import com.nendo.argosy.data.model.SortOption
import com.nendo.argosy.ui.components.filter.FilterCursor

/**
 * How the library is ordered. [option] decides the groups its jump list names, and [isNumeric]
 * orders turn around inside each group too.
 */
enum class BookSort(
    @StringRes val labelRes: Int,
    val option: SortOption,
    val isNumeric: Boolean,
    val startsDescending: Boolean = false
) {
    TITLE(R.string.books_filter_sort_title, SortOption.TITLE, isNumeric = false),
    AUTHOR(R.string.books_filter_sort_author, SortOption.TITLE, isNumeric = false),
    LENGTH(R.string.books_filter_sort_length, SortOption.PLAY_TIME, isNumeric = true),
    YEAR(R.string.books_filter_sort_year, SortOption.RELEASE_YEAR, isNumeric = true, startsDescending = true),
    ADDED(R.string.books_filter_sort_added, SortOption.RECENTLY_ADDED, isNumeric = true, startsDescending = true)
}

enum class BookShow(@StringRes val labelRes: Int) {
    ALL(R.string.books_filter_show_all),
    NOT_STARTED(R.string.books_filter_show_not_started),
    STARTED(R.string.books_filter_show_started),
    FINISHED(R.string.books_filter_show_finished),
    DOWNLOADED(R.string.books_filter_show_downloaded);

    fun admits(book: BookUi): Boolean = when (this) {
        ALL -> true
        NOT_STARTED -> !book.isStarted && !book.isFinished
        STARTED -> book.isStarted
        FINISHED -> book.isFinished
        DOWNLOADED -> book.isOnDevice
    }
}

enum class BookFilterCategory(@StringRes val labelRes: Int) {
    SORT(R.string.books_filter_category_sort),
    SHOW(R.string.books_filter_category_show),
    GENRE(R.string.books_filter_category_genre)
}

data class BookFilters(
    val sort: BookSort = BookSort.TITLE,
    val descending: Boolean = sort.startsDescending,
    val show: BookShow = BookShow.ALL,
    val genres: Set<String> = emptySet()
) {
    val activeCount: Int get() = BookFilterCategory.entries.count(::isActive)

    fun isActive(category: BookFilterCategory): Boolean = when (category) {
        BookFilterCategory.SORT -> sort != BookSort.TITLE || descending
        BookFilterCategory.SHOW -> show != BookShow.ALL
        BookFilterCategory.GENRE -> genres.isNotEmpty()
    }

    fun admits(book: BookUi): Boolean =
        show.admits(book) && (genres.isEmpty() || book.genres.any { it in genres })

    /**
     * These filters ordered by [sort], or the other way around when they are already.
     */
    fun sortedBy(sort: BookSort): BookFilters =
        copy(sort = sort, descending = if (sort == this.sort) !descending else sort.startsDescending)
}

fun bookGenresOf(books: List<BookUi>): List<String> =
    books.flatMapTo(sortedSetOf(String.CASE_INSENSITIVE_ORDER)) { it.genres }.toList()

/**
 * The Audiobooks page's filter drawer: its cursor and the filters it edits.
 */
data class BookFilterPanel(
    val filters: BookFilters = BookFilters(),
    val genres: List<String> = emptyList(),
    val category: BookFilterCategory = BookFilterCategory.SORT,
    val optionIndex: Int = 0,
    override val inOptions: Boolean = false,
    val onClearAll: Boolean = false
) : FilterCursor<BookFilterPanel> {
    override val self: BookFilterPanel get() = this

    val categories: List<BookFilterCategory>
        get() = BookFilterCategory.entries.filter { it != BookFilterCategory.GENRE || genres.isNotEmpty() }

    val isMultiSelect: Boolean get() = category == BookFilterCategory.GENRE

    val showsClearAll: Boolean get() = filters.activeCount > 0

    override val isClearAllFocused: Boolean get() = onClearAll && !inOptions && showsClearAll

    override val currentStopCount: Int
        get() = when (category) {
            BookFilterCategory.SORT -> BookSort.entries.size
            BookFilterCategory.SHOW -> BookShow.entries.size
            BookFilterCategory.GENRE -> genres.size
        }

    fun isSelected(index: Int): Boolean = when (category) {
        BookFilterCategory.SORT -> index == filters.sort.ordinal
        BookFilterCategory.SHOW -> index == filters.show.ordinal
        BookFilterCategory.GENRE -> genres.getOrNull(index) in filters.genres
    }

    fun withCategory(category: BookFilterCategory): BookFilterPanel {
        val moved = copy(category = category, onClearAll = false)
        val chosen = if (moved.isMultiSelect) 0 else (0 until moved.currentStopCount).firstOrNull(moved::isSelected)
        return moved.copy(optionIndex = chosen ?: 0)
    }

    override fun withFocus(inOptions: Boolean, onClearAll: Boolean): BookFilterPanel =
        copy(inOptions = inOptions, onClearAll = onClearAll)

    override fun movedOption(delta: Int): BookFilterPanel =
        copy(optionIndex = (optionIndex + delta).coerceIn(0, (currentStopCount - 1).coerceAtLeast(0)))

    override fun movedCategory(delta: Int): BookFilterPanel {
        val at = categories.indexOf(category)
        if (delta > 0 && at == categories.lastIndex && showsClearAll) return copy(onClearAll = true)
        return withCategory(categories[(at + delta).coerceIn(0, categories.lastIndex)])
    }

    fun confirmed(): BookFilterPanel {
        val chosen = when (category) {
            BookFilterCategory.SORT -> BookSort.entries.getOrNull(optionIndex)?.let(filters::sortedBy)
            BookFilterCategory.SHOW -> BookShow.entries.getOrNull(optionIndex)?.let { filters.copy(show = it) }
            BookFilterCategory.GENRE -> genres.getOrNull(optionIndex)?.let { genre ->
                filters.copy(genres = if (genre in filters.genres) filters.genres - genre else filters.genres + genre)
            }
        }
        return if (chosen == null) this else copy(filters = chosen)
    }

    fun categoryReset(): BookFilterPanel = copy(
        filters = when (category) {
            BookFilterCategory.SORT -> BookFilters(show = filters.show, genres = filters.genres)
            BookFilterCategory.SHOW -> filters.copy(show = BookShow.ALL)
            BookFilterCategory.GENRE -> filters.copy(genres = emptySet())
        }
    )
}
