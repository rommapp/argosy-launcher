package com.nendo.argosy.ui.screens.media

import androidx.annotation.StringRes
import androidx.compose.ui.graphics.Color
import com.nendo.argosy.data.repository.MediaTransferProgress
import com.nendo.argosy.ui.gamesview.GAMES_VIEW_MIN_JUMP_LABELS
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

enum class MediaHeaderButton { FILTER, SEARCH }

enum class MediaShelfKind { CONTINUE_WATCHING, NEXT_UP }

data class MediaShelfUi(
    val kind: MediaShelfKind,
    val items: List<MediaItemUi>,
    val focusedIndex: Int = 0
) {
    val focusedItem: MediaItemUi? get() = items.getOrNull(focusedIndex)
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
 * The media library. [selectedTabKey] is null until the player picks a tab, which shows the first
 * one. Header stops are the tabs in order and then [headerButtons]. [items] is the open library's
 * titles as its [filters] list them, with [sections] naming the groups of the sort. [search] is
 * null while the tabs are showing.
 */
data class MediaLibraryUiState(
    val libraries: List<MediaLibraryUi> = emptyList(),
    val shelves: List<MediaShelfUi> = emptyList(),
    val selectedTabKey: String? = null,
    val zone: MediaLibraryZone = MediaLibraryZone.CONTENT,
    val headerIndex: Int = 0,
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
    @StringRes val refreshLabel: Int? = null,
    val errorMessage: String? = null
) {
    val tabs: List<MediaLibraryTab>
        get() = buildList {
            if (shelves.isNotEmpty()) add(MediaLibraryTab.UpNext)
            libraries.forEach { add(MediaLibraryTab.Library(it)) }
        }

    val selectedTabIndex: Int get() = tabs.indexOfFirst { it.key == selectedTabKey }.coerceAtLeast(0)

    val selectedTab: MediaLibraryTab? get() = tabs.getOrNull(selectedTabIndex)

    val selectedLibrary: MediaLibraryUi? get() = (selectedTab as? MediaLibraryTab.Library)?.library

    val view: MediaLibraryView
        get() = if (selectedTab == MediaLibraryTab.UpNext) MediaLibraryView.UP_NEXT else MediaLibraryView.POSTERS

    val headerButtons: List<MediaHeaderButton>
        get() = MediaHeaderButton.entries.filter { it != MediaHeaderButton.FILTER || selectedLibrary != null }

    val focusedHeaderButton: MediaHeaderButton?
        get() = if (zone == MediaLibraryZone.HEADER) headerButtonAt(headerIndex) else null

    fun headerButtonAt(stop: Int): MediaHeaderButton? = headerButtons.getOrNull(stop - tabs.size)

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

    fun withGradients(gradients: Map<String, Pair<Color, Color>>): MediaLibraryUiState = copy(
        items = items.map { it.withGradient(gradients) },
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
