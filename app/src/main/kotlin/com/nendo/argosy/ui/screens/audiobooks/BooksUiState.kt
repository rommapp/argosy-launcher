package com.nendo.argosy.ui.screens.audiobooks

import com.nendo.argosy.ui.gamesview.GAMES_VIEW_MIN_JUMP_LABELS
import com.nendo.argosy.ui.gamesview.GamesViewDensity
import com.nendo.argosy.ui.gamesview.GamesViewDirection
import com.nendo.argosy.ui.gamesview.gamesViewLaneMove

private const val DEFAULT_COLUMNS = 6

/**
 * The part of the page that holds focus. [LISTENING] is the Continue Listening row, and [LIBRARY]
 * the books, series or authors under it.
 */
enum class BooksZone { HEADER, LISTENING, JUMP_LIST, LIBRARY }

enum class BooksHeaderButton { SWITCHER, FILTER, SEARCH }

/**
 * Search over the library. [results] answers [draft] as it is typed.
 */
data class BookSearchUi(
    val draft: String = "",
    val results: List<BookUi> = emptyList(),
    val focusedIndex: Int = 0,
    val onField: Boolean = true,
    val keyboardOpen: Boolean = true
) {
    val focusedBook: BookUi? get() = results.getOrNull(focusedIndex).takeIf { !onField }

    fun moved(direction: GamesViewDirection, columns: Int): BookSearchUi? {
        if (onField) {
            return copy(onField = false).takeIf { direction == GamesViewDirection.DOWN && results.isNotEmpty() }
        }
        val target = gamesViewLaneMove(focusedIndex, results.size, columns, direction, horizontal = false)
        return when {
            target != null -> copy(focusedIndex = target)
            direction == GamesViewDirection.UP -> copy(onField = true)
            else -> null
        }
    }

    fun withResults(found: List<BookUi>): BookSearchUi = copy(
        results = found,
        focusedIndex = focusedIndex.coerceIn(0, (found.size - 1).coerceAtLeast(0)),
        onField = onField || found.isEmpty()
    )
}

/**
 * The Audiobooks page. [listing] answers the last choice made, and [choice] can be ahead of it for a
 * moment. [returnTo] is the tile to focus once [choice] is answered. [search] is null while the
 * library shows. [isBookcase] is true in the Classic style, where one shelf shows at a time.
 */
data class BooksUiState(
    val isBookcase: Boolean = false,
    val choice: BookChoice = BookChoice(),
    val listing: BookListing = BookListing(),
    val returnTo: String? = null,
    val zone: BooksZone = BooksZone.LIBRARY,
    val headerButton: BooksHeaderButton = BooksHeaderButton.SWITCHER,
    val isSwitcherOpen: Boolean = false,
    val listeningIndex: Int = 0,
    val tileIndex: Int = 0,
    val columns: Int = DEFAULT_COLUMNS,
    val density: GamesViewDensity = GamesViewDensity.LARGE,
    val hasSquareCovers: Boolean = true,
    val search: BookSearchUi? = null,
    val isSignedIn: Boolean = true,
    val isLoaded: Boolean = false,
    val isSyncing: Boolean = false,
    val hasSyncFailed: Boolean = false
) {
    val listening: List<BookUi> get() = listing.listening

    val tiles: List<BookTile> get() = listing.tiles

    val isLandingPage: Boolean get() = listing.choice.view == BooksView.LISTENING

    val views: List<BooksView> get() = BooksView.shown(isBookcase)

    /**
     * What stands on the shelf in view on the bookcase, and [shelfIndex] the one facing forward.
     */
    val shelf: List<BookTile> get() = if (isLandingPage) listening.map(BookTile::Book) else tiles

    val shelfIndex: Int get() = if (isLandingPage) listeningIndex else tileIndex

    val showsJumpList: Boolean get() = listing.sections.size >= GAMES_VIEW_MIN_JUMP_LABELS

    val sectionIndex: Int get() = listing.sections.indexOfLast { it.index <= tileIndex }.coerceAtLeast(0)

    val hasNothing: Boolean get() = listening.isEmpty() && tiles.isEmpty()

    /**
     * The tile the cursor is on or last was.
     */
    val focusedTile: BookTile?
        get() = when {
            search != null -> search.focusedBook?.let(BookTile::Book)
            isBookcase -> shelf.getOrNull(shelfIndex)
            zone == BooksZone.LIBRARY || zone == BooksZone.JUMP_LIST -> tiles.getOrNull(tileIndex)
            else -> listening.getOrNull(listeningIndex)?.let(BookTile::Book) ?: tiles.getOrNull(tileIndex)
        }

    val holdsTileFocus: Boolean
        get() = if (search != null) !search.onField else zone == BooksZone.LISTENING || zone == BooksZone.LIBRARY

    /**
     * The state with [next] in view. Focus stays on the tile it was on, and a new choice starts at
     * the top or on the tile to return to.
     */
    fun withListing(next: BookListing): BooksUiState {
        val isNew = !isLoaded || next.choice != listing.choice
        val isUntouched = tileIndex == 0 && zone != BooksZone.LIBRARY
        val wanted = if (isNew) returnTo else tiles.getOrNull(tileIndex)?.key.takeIf { !isUntouched }
        val found = next.tiles.indexOfFirst { it.key == wanted }
        val heard = listening.getOrNull(listeningIndex)?.key
        val stays = next.listening.indexOfFirst { it.key == heard }
        val answered = copy(
            listing = next,
            returnTo = if (isNew) null else returnTo,
            tileIndex = when {
                found >= 0 -> found
                isNew -> 0
                else -> tileIndex.coerceIn(0, (next.tiles.size - 1).coerceAtLeast(0))
            },
            listeningIndex = if (listeningIndex == 0 || stays < 0) {
                listeningIndex.coerceIn(0, (next.listening.size - 1).coerceAtLeast(0))
            } else {
                stays
            },
            isLoaded = true
        )
        val isNewPage = !isLoaded || next.choice.view != listing.choice.view
        val opensOnListening = isNewPage && next.listening.isNotEmpty() && zone != BooksZone.HEADER
        return if (opensOnListening) answered.copy(zone = BooksZone.LISTENING) else answered.withUsableZone()
    }

    private fun withUsableZone(): BooksUiState = when (zone) {
        BooksZone.LISTENING -> if (listening.isEmpty()) copy(zone = BooksZone.LIBRARY) else this
        BooksZone.JUMP_LIST -> if (showsJumpList) this else copy(zone = BooksZone.LIBRARY)
        BooksZone.LIBRARY -> if (tiles.isEmpty() && listening.isNotEmpty()) copy(zone = BooksZone.LISTENING) else this
        BooksZone.HEADER -> this
    }

    /**
     * The state after one d-pad step, or null when it moves nothing.
     */
    fun moved(direction: GamesViewDirection): BooksUiState? {
        if (search != null) return search.moved(direction, columns)?.let { copy(search = it) }
        if (isBookcase) return movedOnBookcase(direction)
        return when (zone) {
            BooksZone.HEADER -> movedInHeader(direction)
            BooksZone.LISTENING -> movedInListening(direction)
            BooksZone.JUMP_LIST -> when (direction) {
                GamesViewDirection.UP -> jumped(-1)
                GamesViewDirection.DOWN -> jumped(1)
                GamesViewDirection.RIGHT -> copy(zone = BooksZone.LIBRARY)
                GamesViewDirection.LEFT -> null
            }
            BooksZone.LIBRARY -> movedInLibrary(direction)
        }
    }

    private fun movedOnBookcase(direction: GamesViewDirection): BooksUiState? {
        val delta = when (direction) {
            GamesViewDirection.LEFT -> -1
            GamesViewDirection.RIGHT -> 1
            GamesViewDirection.UP -> return if (zone == BooksZone.HEADER) null else atHeader()
            GamesViewDirection.DOWN -> return if (zone == BooksZone.HEADER) enteredContent() else null
        }
        if (zone != BooksZone.HEADER) return steppedOnShelf(delta)
        val nextTab = views.getOrNull(views.indexOf(choice.view) + delta)
        return when {
            headerButton != BooksHeaderButton.SWITCHER || nextTab == null && delta > 0 -> movedInHeader(direction)
            nextTab != null -> copy(choice = BookChoice(nextTab), returnTo = null)
            else -> null
        }
    }

    /**
     * The state with the book [delta] places along the shelf facing forward, or null past its ends.
     */
    fun steppedOnShelf(delta: Int): BooksUiState? {
        val target = shelfIndex + delta
        if (target !in shelf.indices) return null
        return if (isLandingPage) {
            copy(listeningIndex = target, zone = BooksZone.LISTENING)
        } else {
            copy(tileIndex = target, zone = BooksZone.LIBRARY)
        }
    }

    private fun movedInHeader(direction: GamesViewDirection): BooksUiState? {
        val buttons = BooksHeaderButton.entries
        return when (direction) {
            GamesViewDirection.LEFT -> buttons.getOrNull(headerButton.ordinal - 1)?.let { copy(headerButton = it) }
            GamesViewDirection.RIGHT -> buttons.getOrNull(headerButton.ordinal + 1)?.let { copy(headerButton = it) }
            GamesViewDirection.DOWN -> enteredContent()
            GamesViewDirection.UP -> null
        }
    }

    private fun movedInListening(direction: GamesViewDirection): BooksUiState? = when (direction) {
        GamesViewDirection.LEFT -> copy(listeningIndex = listeningIndex - 1).takeIf { listeningIndex > 0 }
        GamesViewDirection.RIGHT -> copy(listeningIndex = listeningIndex + 1).takeIf { listeningIndex < listening.lastIndex }
        GamesViewDirection.DOWN -> copy(zone = BooksZone.LIBRARY).takeIf { tiles.isNotEmpty() }
        GamesViewDirection.UP -> atHeader()
    }

    private fun movedInLibrary(direction: GamesViewDirection): BooksUiState? {
        val target = gamesViewLaneMove(tileIndex, tiles.size, columns, direction, horizontal = false)
        return when {
            target != null -> copy(tileIndex = target)
            direction == GamesViewDirection.UP -> if (listening.isNotEmpty()) copy(zone = BooksZone.LISTENING) else atHeader()
            direction == GamesViewDirection.LEFT && showsJumpList -> copy(zone = BooksZone.JUMP_LIST)
            else -> null
        }
    }

    private fun atHeader() = copy(zone = BooksZone.HEADER, headerButton = BooksHeaderButton.SWITCHER)

    fun enteredContent(): BooksUiState? = when {
        isBookcase && shelf.isEmpty() -> null
        listening.isNotEmpty() -> copy(zone = BooksZone.LISTENING)
        tiles.isNotEmpty() -> copy(zone = BooksZone.LIBRARY)
        else -> null
    }

    /**
     * The state on the first tile [delta] groups of the sort away, or null when there is no such group.
     */
    fun jumped(delta: Int): BooksUiState? {
        if (!showsJumpList) return null
        return listing.sections.getOrNull(sectionIndex + delta)?.let { copy(tileIndex = it.index) }
    }
}
