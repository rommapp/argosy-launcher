package com.nendo.argosy.ui.components

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.nendo.argosy.domain.model.GridCell
import com.nendo.argosy.domain.model.HomeTile
import com.nendo.argosy.domain.model.TileRect
import com.nendo.argosy.ui.theme.Dimens

/**
 * The side of the square cells a tile of [columns] by [rows] cells, [gap] apart, takes to fill as
 * much of [width] by [height] as it can. Zero when the area cannot hold it.
 */
fun previewCellSize(width: Float, height: Float, columns: Int, rows: Int, gap: Float): Float {
    if (columns < 1 || rows < 1) return 0f
    val across = (width - gap * (columns - 1)) / columns
    val down = (height - gap * (rows - 1)) / rows
    return minOf(across, down).coerceAtLeast(0f)
}

/**
 * [tile] drawn the way the grid draws it, with [content], scaled to fit and centred in the space
 * given. Draws no cursor and takes no input.
 */
@Composable
fun EditorTilePreview(tile: HomeTile, content: CustomGridTileContent, modifier: Modifier = Modifier) {
    val gap = Dimens.spacingSm
    val columns = tile.rect.columnSpan.coerceAtLeast(1)
    val rows = tile.rect.rowSpan.coerceAtLeast(1)
    BoxWithConstraints(modifier = modifier) {
        val cell = previewCellSize(maxWidth.value, maxHeight.value, columns, rows, gap.value).dp
        if (cell <= 0.dp) return@BoxWithConstraints
        val tileWidth = cell * columns + gap * (columns - 1)
        val tileHeight = cell * rows + gap * (rows - 1)
        CustomGridCells(
            tiles = listOf(tile.copy(rect = TileRect(0, 0, columns, rows))),
            columnRange = 0 until columns,
            rowRange = 0 until rows,
            cellWidth = cell,
            cellHeight = cell,
            gap = gap,
            originX = centred(maxWidth, tileWidth),
            originY = centred(maxHeight, tileHeight),
            contentFor = { content },
            focusedCell = GridCell(-1, -1),
            onCellTap = {},
            onTileLongPress = null,
            showEmptyCells = false,
            showCursor = false,
            editModeLabel = null,
            downloadIndicatorFor = { com.nendo.argosy.ui.screens.home.GameDownloadIndicator.NONE },
            onCoverLoadFailed = null,
            onCoverLoaded = null,
            onPosterLoaded = null,
            useBoxArt = false,
            overlappedTileIds = emptySet(),
            editingTileId = null,
            dragOffset = androidx.compose.ui.geometry.Offset.Zero,
            tilePlayback = emptyMap(),
            engagedTileId = null,
            engagedPaused = false,
            engagedSeekTicks = 0,
            engagedIndex = 0,
            onBadgeTap = null,
            onBandTap = null,
            playbackPositions = emptyMap(),
            onPlaybackPosition = { _, _ -> },
            onTakeAudio = {},
            onReleaseAudio = {}
        )
    }
}

private fun centred(space: Dp, extent: Dp): Dp = ((space - extent) / 2).coerceAtLeast(0.dp)
