package com.nendo.argosy.ui.screens.library

import com.nendo.argosy.ui.gamesview.GamesViewRegion

internal fun LibraryUiState.landingMoved(direction: FocusMove): LibraryUiState? {
    val total = platformCells.size
    if (total == 0) return null
    landingHeaderStop?.let { return movedOnLandingHeader(it, direction) }
    val cols = platformGridColumns
    val current = platformGridFocusedIndex
    val column = current % cols
    val target = when (direction) {
        FocusMove.LEFT -> if (column > 0) current - 1 else return null
        FocusMove.RIGHT -> if (column < cols - 1 && current + 1 < total) current + 1 else current
        FocusMove.UP -> if (current >= cols) {
            current - cols
        } else {
            return copy(landingHeaderStop = GamesViewRegion.SEARCH_BUTTON)
        }
        FocusMove.DOWN -> {
            val rows = (total + cols - 1) / cols
            ((current / cols + 1).mod(rows) * cols + column).coerceAtMost(total - 1)
        }
    }
    return copy(platformGridFocusedIndex = target)
}

private fun LibraryUiState.movedOnLandingHeader(stop: GamesViewRegion, direction: FocusMove): LibraryUiState? =
    when (direction) {
        FocusMove.UP -> this
        FocusMove.DOWN -> copy(landingHeaderStop = null)
        FocusMove.RIGHT -> copy(landingHeaderStop = GamesViewRegion.FILTER_BUTTON)
        FocusMove.LEFT ->
            if (stop == GamesViewRegion.FILTER_BUTTON) copy(landingHeaderStop = GamesViewRegion.SEARCH_BUTTON) else null
    }
