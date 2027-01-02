package com.nendo.argosy.ui.screens.audiobooks

import androidx.annotation.StringRes
import com.nendo.argosy.R
import com.nendo.argosy.data.model.AudiobookServer
import com.nendo.argosy.data.model.SortOption
import com.nendo.argosy.ui.common.serverName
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
    GENRE(R.string.books_filter_category_genre),
    SERVER(R.string.books_filter_category_server)
}

data class BookServerUi(val id: String, val name: String)

/**
 * The servers to choose between, which are none while there is only one. Accounts on the same server
 * are told apart by their user names.
 */
fun bookServersOf(servers: List<AudiobookServer>): List<BookServerUi> {
    if (servers.size < 2) return emptyList()
    val shared = servers.groupingBy { it.address }.eachCount().filterValues { it > 1 }.keys
    return servers.map { server ->
        val name = serverName(server.address)
        BookServerUi(server.id, if (server.address in shared) "${server.username}@$name" else name)
    }
}

data class BookFilters(
    val sort: BookSort = BookSort.TITLE,
    val descending: Boolean = sort.startsDescending,
    val show: BookShow = BookShow.ALL,
    val genres: Set<String> = emptySet(),
    val servers: Set<BookServerUi> = emptySet()
) {
    val activeCount: Int get() = BookFilterCategory.entries.count(::isActive)

    fun isActive(category: BookFilterCategory): Boolean = when (category) {
        BookFilterCategory.SORT -> sort != BookSort.TITLE || descending
        BookFilterCategory.SHOW -> show != BookShow.ALL
        BookFilterCategory.GENRE -> genres.isNotEmpty()
        BookFilterCategory.SERVER -> servers.isNotEmpty()
    }

    fun admits(book: BookUi): Boolean =
        show.admits(book) &&
            (genres.isEmpty() || book.genres.any { it in genres }) &&
            admitsServerOf(book)

    fun admitsServerOf(book: BookUi): Boolean = servers.isEmpty() || servers.any { it.id == book.key.serverId }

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
    val servers: List<BookServerUi> = emptyList(),
    val category: BookFilterCategory = BookFilterCategory.SORT,
    val optionIndex: Int = 0,
    override val inOptions: Boolean = false,
    val onClearAll: Boolean = false
) : FilterCursor<BookFilterPanel> {
    override val self: BookFilterPanel get() = this

    val categories: List<BookFilterCategory>
        get() = BookFilterCategory.entries.filter {
            when (it) {
                BookFilterCategory.SORT, BookFilterCategory.SHOW -> true
                BookFilterCategory.GENRE -> genres.isNotEmpty()
                BookFilterCategory.SERVER -> servers.isNotEmpty()
            }
        }

    val isMultiSelect: Boolean get() = category == BookFilterCategory.GENRE || category == BookFilterCategory.SERVER

    val showsClearAll: Boolean get() = filters.activeCount > 0

    override val isClearAllFocused: Boolean get() = onClearAll && !inOptions && showsClearAll

    override val currentStopCount: Int
        get() = when (category) {
            BookFilterCategory.SORT -> BookSort.entries.size
            BookFilterCategory.SHOW -> BookShow.entries.size
            BookFilterCategory.GENRE -> genres.size
            BookFilterCategory.SERVER -> servers.size
        }

    fun isSelected(index: Int): Boolean = when (category) {
        BookFilterCategory.SORT -> index == filters.sort.ordinal
        BookFilterCategory.SHOW -> index == filters.show.ordinal
        BookFilterCategory.GENRE -> genres.getOrNull(index) in filters.genres
        BookFilterCategory.SERVER -> servers.getOrNull(index) in filters.servers
    }

    fun withServers(servers: List<BookServerUi>): BookFilterPanel {
        val changed = copy(servers = servers, filters = filters.copy(servers = filters.servers intersect servers.toSet()))
        return if (category in changed.categories) changed else changed.withCategory(BookFilterCategory.SORT)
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
            BookFilterCategory.SERVER -> servers.getOrNull(optionIndex)?.let { server ->
                filters.copy(servers = if (server in filters.servers) filters.servers - server else filters.servers + server)
            }
        }
        return if (chosen == null) this else copy(filters = chosen)
    }

    fun categoryReset(): BookFilterPanel = copy(
        filters = when (category) {
            BookFilterCategory.SORT -> filters.copy(sort = BookSort.TITLE, descending = BookSort.TITLE.startsDescending)
            BookFilterCategory.SHOW -> filters.copy(show = BookShow.ALL)
            BookFilterCategory.GENRE -> filters.copy(genres = emptySet())
            BookFilterCategory.SERVER -> filters.copy(servers = emptySet())
        }
    )
}
