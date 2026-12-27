package com.nendo.argosy.ui.screens.media

import androidx.annotation.StringRes
import androidx.compose.ui.graphics.Color
import com.nendo.argosy.R
import com.nendo.argosy.data.repository.MediaTransferProgress
import com.nendo.argosy.ui.gamesview.GAMES_VIEW_MIN_JUMP_LABELS
import com.nendo.argosy.ui.gamesview.GamesViewDensity
import com.nendo.argosy.ui.gamesview.GamesViewDirection
import com.nendo.argosy.ui.gamesview.gamesViewLaneMove

sealed interface MediaLibraryTab {
    val key: String

    data object UpNext : MediaLibraryTab {
        override val key: String get() = UP_NEXT_TAB_KEY
    }

    data class Library(val library: MediaLibraryUi) : MediaLibraryTab {
        override val key: String get() = library.libraryId
    }
}

enum class MediaLibraryView { UP_NEXT, POSTERS }

enum class MediaLibraryZone { HEADER, JUMP_LIST, CONTENT }

enum class MediaHeaderButton { SWITCHER, FILTER, SEARCH }

/**
 * How large a library's posters are and whether titles sit under them, as set for Home's Auto Grid.
 * [namesFocused] is false where the page names the focused title itself.
 */
data class MediaGridLook(
    val density: GamesViewDensity = GamesViewDensity.LARGE,
    val showTitles: Boolean = true,
    val namesFocused: Boolean = true
)

/**
 * A kind of row on the landing page. [isWide] rows show episode stills, the others posters, and
 * [showsCount] marks the ones that list everything they stand for. A genre row has no label of its
 * own.
 */
enum class MediaShelfKind(
    @StringRes val labelRes: Int?,
    val isWide: Boolean = false,
    val showsCount: Boolean = false
) {
    CONTINUE_WATCHING(R.string.media_library_shelf_continue_watching, isWide = true, showsCount = true),
    NEXT_UP(R.string.media_library_shelf_next_up, isWide = true, showsCount = true),
    FAVORITES(R.string.media_library_shelf_favorites, showsCount = true),
    GENRE(null),
    RECENTLY_ADDED(R.string.media_library_shelf_recently_added),
    HIGHLY_RATED(R.string.media_library_shelf_highly_rated),
    SHORT_FILMS(R.string.media_library_shelf_short_films),
    WATCH_AGAIN(R.string.media_library_shelf_watch_again)
}

data class MediaShelfUi(
    val kind: MediaShelfKind,
    val items: List<MediaItemUi>,
    val focusedIndex: Int = 0,
    val genre: String? = null
) {
    val key: String get() = kind.name + genre.orEmpty()

    val focusedItem: MediaItemUi? get() = items.getOrNull(focusedIndex)

    /**
     * The row after one step sideways, or null when it can't move. Past either end it comes around
     * to the other one if [loops].
     */
    fun stepped(delta: Int, loops: Boolean): MediaShelfUi? {
        val target = focusedIndex + delta
        return when {
            target in items.indices -> copy(focusedIndex = target)
            loops && items.size > 1 -> copy(focusedIndex = target.mod(items.size))
            else -> null
        }
    }

    /**
     * This row with focus where [previous] had it: at its start, or on the same title.
     */
    fun focusedLike(previous: MediaShelfUi?): MediaShelfUi {
        if (previous == null || previous.focusedIndex == 0) return this
        val same = items.indexOfFirst { it.itemId == previous.focusedItem?.itemId }
        return copy(focusedIndex = if (same >= 0) same else previous.focusedIndex.coerceIn(0, items.lastIndex))
    }
}

enum class MediaSearchStatus { IDLE, LOADING, READY }

/**
 * Search inside the media library. [query] is what [items] answers, and [draft] what the field
 * holds.
 */
data class MediaSearchUi(
    val draft: String = "",
    val query: String = "",
    val status: MediaSearchStatus = MediaSearchStatus.IDLE,
    val items: List<MediaItemUi> = emptyList(),
    val focusedIndex: Int = 0,
    val onField: Boolean = true,
    val keyboardOpen: Boolean = true
) {
    val focusedItem: MediaItemUi? get() = items.getOrNull(focusedIndex)

    /**
     * The state after one d-pad step over results laid [columns] across, or null when the step
     * moves nothing.
     */
    fun moved(direction: GamesViewDirection, columns: Int): MediaSearchUi? {
        if (onField) {
            return copy(onField = false).takeIf { direction == GamesViewDirection.DOWN && items.isNotEmpty() }
        }
        val target = gamesViewLaneMove(focusedIndex, items.size, columns, direction, horizontal = false)
        return when {
            target != null -> copy(focusedIndex = target)
            direction == GamesViewDirection.UP -> copy(onField = true)
            else -> null
        }
    }
}

/**
 * The media library. [selectedTabKey] is null until the player picks a library, which shows the
 * first one. [headerButton] is the header stop last focused. [items] is the open library's titles
 * as its [filters] list them, with [sections] naming the groups of the sort. [search] is null while
 * a library is showing. Until [shelvesLoaded] the landing page holds its place with no rows.
 */
data class MediaLibraryUiState(
    val libraries: List<MediaLibraryUi> = emptyList(),
    val shelves: List<MediaShelfUi> = emptyList(),
    val shelvesLoaded: Boolean = true,
    val selectedTabKey: String? = null,
    val zone: MediaLibraryZone = MediaLibraryZone.CONTENT,
    val headerButton: MediaHeaderButton = MediaHeaderButton.SWITCHER,
    val isSwitcherOpen: Boolean = false,
    val look: MediaGridLook = MediaGridLook(),
    val shelfIndex: Int = 0,
    val items: List<MediaItemUi> = emptyList(),
    val sections: List<MediaSectionStart> = emptyList(),
    val filters: MediaFilters = MediaFilters(),
    val isFilteredOut: Boolean = false,
    val focusedIndex: Int = 0,
    val columnsCount: Int = DEFAULT_GRID_COLUMNS,
    val search: MediaSearchUi? = null,
    val transfers: Map<String, MediaTransferProgress> = emptyMap(),
    val isSignedIn: Boolean = true,
    val isLoading: Boolean = true,
    val isRefreshing: Boolean = false,
    val errorMessage: String? = null
) {
    val tabs: List<MediaLibraryTab>
        get() = buildList {
            if (shelves.isNotEmpty() || !shelvesLoaded && libraries.isNotEmpty()) add(MediaLibraryTab.UpNext)
            libraries.forEach { add(MediaLibraryTab.Library(it)) }
        }

    val selectedTabIndex: Int get() = tabs.indexOfFirst { it.key == selectedTabKey }.coerceAtLeast(0)

    val selectedTab: MediaLibraryTab? get() = tabs.getOrNull(selectedTabIndex)

    val selectedLibrary: MediaLibraryUi? get() = (selectedTab as? MediaLibraryTab.Library)?.library

    val view: MediaLibraryView
        get() = if (selectedTab == MediaLibraryTab.UpNext) MediaLibraryView.UP_NEXT else MediaLibraryView.POSTERS

    val headerButtons: List<MediaHeaderButton>
        get() = MediaHeaderButton.entries.filter { button ->
            when (button) {
                MediaHeaderButton.SWITCHER -> tabs.size > 1
                MediaHeaderButton.FILTER -> selectedLibrary != null
                MediaHeaderButton.SEARCH -> true
            }
        }

    val focusedHeaderButton: MediaHeaderButton?
        get() {
            if (zone != MediaLibraryZone.HEADER) return null
            val buttons = headerButtons
            return headerButton.takeIf { it in buttons } ?: buttons.first()
        }

    /**
     * The header stop [delta] places along from the focused one, or null at either end.
     */
    fun headerStop(delta: Int): MediaHeaderButton? =
        focusedHeaderButton?.let { headerButtons.getOrNull(headerButtons.indexOf(it) + delta) }

    val showsJumpList: Boolean
        get() = view == MediaLibraryView.POSTERS && sections.size >= GAMES_VIEW_MIN_JUMP_LABELS

    val sectionIndex: Int
        get() = sections.indexOfLast { it.index <= focusedIndex }.coerceAtLeast(0)

    val focusedShelf: MediaShelfUi? get() = shelves.getOrNull(shelfIndex)

    /**
     * The item the cursor is on or last was: a search result, a shelf card or a poster.
     */
    val focusedItem: MediaItemUi?
        get() = when {
            search != null -> search.focusedItem
            view == MediaLibraryView.UP_NEXT -> focusedShelf?.focusedItem
            else -> items.getOrNull(focusedIndex)
        }

    val holdsItemFocus: Boolean
        get() = if (search != null) !search.onField else zone == MediaLibraryZone.CONTENT

    val isEmpty: Boolean
        get() = !isLoading && errorMessage == null && view != MediaLibraryView.UP_NEXT && items.isEmpty()

    /**
     * The state with [listing] in view. Focus stays on the title it was on, or goes to the first
     * one when [filters] differ from the ones in view.
     */
    fun withListing(listing: MediaListing, filters: MediaFilters): MediaLibraryUiState {
        val focusedId = items.getOrNull(focusedIndex)?.itemId
        val last = (listing.items.size - 1).coerceAtLeast(0)
        val index = when {
            filters != this.filters -> 0
            else -> listing.items.indexOfFirst { it.itemId == focusedId }.takeIf { it >= 0 }
                ?: focusedIndex.coerceIn(0, last)
        }
        val next = copy(
            items = listing.items,
            sections = listing.sections,
            filters = filters,
            isFilteredOut = listing.isFilteredOut,
            focusedIndex = index,
            isLoading = false
        )
        val losesJumpList = zone == MediaLibraryZone.JUMP_LIST && !next.showsJumpList
        return if (losesJumpList) next.copy(zone = MediaLibraryZone.CONTENT) else next
    }

    /**
     * The state with [rows] on the landing page, or without its rows when null. Focus stays on the
     * row and title it was on, or at the top if it hadn't left it.
     */
    fun withShelves(rows: List<MediaShelfUi>?): MediaLibraryUiState {
        if (rows == null) return copy(shelves = emptyList(), shelvesLoaded = false, shelfIndex = 0)
        val atTop = shelfIndex == 0 && (focusedShelf?.focusedIndex ?: 0) == 0
        val kept = rows.map { row -> row.focusedLike(shelves.firstOrNull { it.key == row.key }) }
        val same = kept.indexOfFirst { it.key == focusedShelf?.key }
        return copy(
            shelves = kept,
            shelvesLoaded = true,
            shelfIndex = when {
                atTop -> 0
                same >= 0 -> same
                else -> shelfIndex.coerceIn(0, (kept.size - 1).coerceAtLeast(0))
            }
        )
    }

    fun withGradients(gradients: Map<String, Pair<Color, Color>>): MediaLibraryUiState = copy(
        items = items.map { it.withGradient(gradients) },
        shelves = shelves.map { shelf -> shelf.copy(items = shelf.items.map { it.withGradient(gradients) }) },
        search = search?.let { found -> found.copy(items = found.items.map { it.withGradient(gradients) }) }
    )

    private fun MediaItemUi.withGradient(gradients: Map<String, Pair<Color, Color>>): MediaItemUi =
        gradients[itemId]?.takeIf { it != gradientColors }?.let { copy(gradientColors = it) } ?: this

    /**
     * The state after jumping [delta] groups, or null when there is no such group.
     */
    fun withSectionJump(delta: Int): MediaLibraryUiState? {
        if (!showsJumpList) return null
        val target = sections.getOrNull(sectionIndex + delta) ?: return null
        return copy(focusedIndex = target.index)
    }
}
