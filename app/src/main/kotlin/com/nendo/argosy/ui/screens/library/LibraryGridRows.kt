package com.nendo.argosy.ui.screens.library

import com.nendo.argosy.ui.common.GridFocusNavigator
import com.nendo.argosy.ui.gamesview.GamesViewDirection

internal fun LibraryUiState.focusRows(): List<List<Int>> = GridFocusNavigator.buildGridRows(
    items = if (isPlainGrid) gridItems.filter { it is LibraryGridItem.Game } else gridItems,
    columns = columnsCount,
    isHeader = { it is LibraryGridItem.Header },
    gameIndex = { (it as LibraryGridItem.Game).gameIndex }
)

internal val LibraryUiState.currentCellIndex: Int
    get() {
        val platformId = currentPlatform?.id
        return platformCells.indexOfFirst { cell ->
            if (platformId == null) cell.isAllGames else (cell.target as? LibraryCellTarget.Platform)?.platformId == platformId
        }
    }

internal fun GamesViewDirection.toFocusMove(): FocusMove = when (this) {
    GamesViewDirection.UP -> FocusMove.UP
    GamesViewDirection.DOWN -> FocusMove.DOWN
    GamesViewDirection.LEFT -> FocusMove.LEFT
    GamesViewDirection.RIGHT -> FocusMove.RIGHT
}
