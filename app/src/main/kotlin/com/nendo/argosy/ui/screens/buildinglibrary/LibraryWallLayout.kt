package com.nendo.argosy.ui.screens.buildinglibrary

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.nendo.argosy.ui.theme.Dimens
import com.nendo.argosy.ui.theme.generated.ComponentDefaults

private val Tokens = ComponentDefaults.BuildingLibrary

internal data class LibraryWallFit(val columns: Int, val keepsEmptyRow: Boolean)

internal fun libraryWallFit(width: Dp, height: Dp, columns: Int): LibraryWallFit? {
    val gap = Dimens.spacingSm
    val rowHeight = { count: Int -> (width - gap * (count + 1)) / count / Tokens.coverAspectRatio }
    val fitting = (columns..maxOf(columns, Tokens.wallColumnsMax))
        .firstOrNull { rowHeight(it) + gap * 2 <= height }
        ?: return null
    return LibraryWallFit(fitting, keepsEmptyRow = rowHeight(fitting) * 2 + gap * 3 <= height)
}

internal fun librarySitsBesideWall(width: Dp, height: Dp): Boolean =
    width > height && width * Tokens.infoWidthRatio >= Tokens.infoMinWidthDp.dp
