package com.nendo.argosy.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.unit.dp
import com.nendo.argosy.data.preferences.GridDensity
import com.nendo.argosy.domain.model.CustomGridConfig
import com.nendo.argosy.domain.model.GamesLayoutConfig
import com.nendo.argosy.domain.model.GamesLayoutDensity
import com.nendo.argosy.domain.model.GamesLayoutMode
import com.nendo.argosy.domain.model.HomeScrollAxis
import com.nendo.argosy.ui.theme.Motion
import com.nendo.argosy.ui.theme.generated.ComponentDefaults
import com.nendo.argosy.ui.util.GridUtils
import kotlinx.coroutines.delay
import kotlin.math.ceil
import kotlin.math.roundToInt

private const val AUTO_GRID_SECTIONS = 3
private const val AUTO_GRID_ROWS_PER_SECTION = 2
private const val AUTO_GRID_HORIZONTAL_OVERSCAN = 2
private const val GAMES_COLUMNS_LARGE = 6
private const val GAMES_COLUMNS_MEDIUM = 8
private const val GAMES_COLUMNS_SMALL = 9
private const val GAMES_ROWS_LARGE = 2
private const val GAMES_ROWS_MEDIUM = 3
private const val GAMES_ROWS_SMALL = 4
private const val GAMES_SHARE_BESIDE_PANE = 0.6f
private const val GAMES_LIST_ROW_BARS = 4
private const val GAMES_LIST_TITLE_RATIO = 0.6f
private const val GAMES_PANE_TITLE_RATIO = 0.7f
private const val GAMES_PANE_LINES = 4
private const val CUSTOM_GRID_PAGES = 3
private const val SCROLL_SCHEMATIC_OVERSCAN = 2

@Composable
internal fun GamesLayoutSchematic(
    config: GamesLayoutConfig,
    preview: HomeLayoutPreviewMetrics,
    gridDensity: GridDensity,
    animate: Boolean,
    modifier: Modifier = Modifier
) {
    val gap = GridUtils.getGridSpacingDp(gridDensity).dp * preview.scale
    val progress = if (animate) {
        rememberLoopProgress(ComponentDefaults.HomeLayoutPreview.scrollCycleMs)
    } else {
        0f
    }
    Canvas(modifier = modifier.clipToBounds().fillMaxSize()) {
        val gapPx = gap.toPx()
        val isList = config.mode == GamesLayoutMode.LIST
        val gamesWidth = if (config.showPane) size.width * GAMES_SHARE_BESIDE_PANE - gapPx else size.width
        val geometry = AutoGridGeometry(
            lanes = gamesSchematicLanes(config),
            widthPx = gamesWidth,
            gapPx = gapPx,
            coverAspectRatio = preview.coverAspectRatio,
            cornerPx = preview.coverCornerRadius.toPx(),
            barPx = preview.barHeight.toPx(),
            titlePx = if (config.showPane || isList) 0f else preview.barHeight.toPx(),
            blockColor = preview.block,
            textColor = preview.text
        )
        clipRect(right = gamesWidth) {
            when {
                isList -> drawGamesList(geometry, progress)
                config.scrollAxis == HomeScrollAxis.VERTICAL -> drawVerticalAutoGrid(geometry, progress)
                else -> drawHorizontalAutoGrid(geometry, progress)
            }
        }
        if (config.showPane) drawGamesPane(geometry, left = gamesWidth + gapPx)
    }
}

private fun gamesSchematicLanes(config: GamesLayoutConfig): Int {
    val vertical = config.scrollAxis == HomeScrollAxis.VERTICAL
    val lanes = when (config.density) {
        GamesLayoutDensity.LARGE -> if (vertical) GAMES_COLUMNS_LARGE else GAMES_ROWS_LARGE
        GamesLayoutDensity.MEDIUM -> if (vertical) GAMES_COLUMNS_MEDIUM else GAMES_ROWS_MEDIUM
        GamesLayoutDensity.SMALL -> if (vertical) GAMES_COLUMNS_SMALL else GAMES_ROWS_SMALL
    }
    return if (vertical && config.showPane) ceil(lanes * GAMES_SHARE_BESIDE_PANE).toInt() else lanes
}

private fun DrawScope.drawGamesList(geometry: AutoGridGeometry, progress: Float) {
    val rowHeight = geometry.barPx * GAMES_LIST_ROW_BARS
    val pitch = rowHeight + geometry.gapPx
    if (pitch <= 0f) return
    val coverWidth = rowHeight * geometry.coverAspectRatio
    val textLeft = coverWidth + geometry.gapPx
    val rows = ceil(size.height / pitch).toInt() + 1
    repeat(rows) { row ->
        val y = (row - progress) * pitch
        drawBlock(0f, y, coverWidth, rowHeight, geometry.cornerPx, geometry.blockColor)
        drawBar(
            x = textLeft,
            y = y + (rowHeight - geometry.barPx) / 2f,
            width = (geometry.widthPx - textLeft) * GAMES_LIST_TITLE_RATIO,
            height = geometry.barPx,
            color = geometry.textColor
        )
    }
}

private fun DrawScope.drawGamesPane(geometry: AutoGridGeometry, left: Float) {
    val width = size.width - left
    if (width <= 0f) return
    drawBar(
        x = left,
        y = 0f,
        width = width * GAMES_PANE_TITLE_RATIO,
        height = geometry.barPx,
        color = geometry.textColor
    )
    repeat(GAMES_PANE_LINES) { line ->
        drawBar(
            x = left,
            y = (line + 2) * (geometry.barPx + geometry.gapPx),
            width = if (line == GAMES_PANE_LINES - 1) width * GAMES_PANE_TITLE_RATIO else width,
            height = geometry.barPx,
            color = geometry.blockColor
        )
    }
}

@Composable
internal fun CustomGridSchematic(
    config: CustomGridConfig,
    preview: HomeLayoutPreviewMetrics,
    animate: Boolean,
    modifier: Modifier = Modifier
) {
    val scrollAxis = config.scrollAxis
    if (scrollAxis != null) {
        ScrollingCustomGridSchematic(config, scrollAxis, preview, animate, modifier)
        return
    }
    var page by remember { mutableIntStateOf(0) }
    LaunchedEffect(animate) {
        if (!animate) return@LaunchedEffect
        while (true) {
            delay(ComponentDefaults.HomeLayoutPreview.pageDwellMs.toLong())
            page += 1
        }
    }
    val offset by animateFloatAsState(
        targetValue = page.toFloat(),
        animationSpec = tween(durationMillis = Motion.durationPage, easing = Motion.argosyEase),
        label = "home-layout-preview-page"
    )
    val dotSize = ComponentDefaults.Carousel.dotSizeActive.dp * preview.scale
    val dotGap = ComponentDefaults.Carousel.dotGap.dp * preview.scale
    Canvas(modifier = modifier.clipToBounds().fillMaxSize()) {
        val gapPx = preview.gap.toPx()
        val dotStrip = dotSize.toPx() + gapPx
        drawCustomGrid(
            metrics = customGridMetrics(
                width = size.width,
                height = size.height - dotStrip,
                columns = config.columns,
                rows = config.rows,
                gapPx = gapPx
            ),
            dotStripPx = dotStrip,
            coverAspectRatio = preview.coverAspectRatio,
            cornerPx = preview.coverCornerRadius.toPx(),
            dotSizePx = dotSize.toPx(),
            dotGapPx = dotGap.toPx(),
            offset = offset,
            blockColor = preview.block,
            activeColor = preview.focus
        )
    }
}

@Composable
private fun ScrollingCustomGridSchematic(
    config: CustomGridConfig,
    scrollAxis: HomeScrollAxis,
    preview: HomeLayoutPreviewMetrics,
    animate: Boolean,
    modifier: Modifier
) {
    val progress = if (animate) {
        rememberLoopProgress(ComponentDefaults.HomeLayoutPreview.scrollCycleMs)
    } else {
        0f
    }
    Canvas(modifier = modifier.clipToBounds().fillMaxSize()) {
        val metrics = customGridMetrics(
            width = size.width,
            height = size.height,
            columns = config.columns,
            rows = config.rows,
            gapPx = preview.gap.toPx()
        )
        val cellWidth = metrics.cellWidthPx
        val cellHeight = metrics.cellHeightPx
        if (cellWidth <= 0f || cellHeight <= 0f) return@Canvas
        val coverWidth = minOf(cellWidth, cellHeight * preview.coverAspectRatio)
        val coverHeight = coverWidth / preview.coverAspectRatio
        val vertical = scrollAxis == HomeScrollAxis.VERTICAL
        val stride = (if (vertical) cellHeight else cellWidth) + metrics.gapPx
        val lanes = if (vertical) metrics.columns else metrics.rows
        val lines = (if (vertical) metrics.rows else metrics.columns) + SCROLL_SCHEMATIC_OVERSCAN
        val shift = progress * stride
        val cornerPx = preview.coverCornerRadius.toPx()
        repeat(lines) { line ->
            val along = line * stride - shift
            repeat(lanes) { lane ->
                val cellX = if (vertical) metrics.offsetXPx + lane * (cellWidth + metrics.gapPx) else along
                val cellY = if (vertical) along else metrics.offsetYPx + lane * (cellHeight + metrics.gapPx)
                drawBlock(
                    x = cellX + (cellWidth - coverWidth) / 2f,
                    y = cellY + (cellHeight - coverHeight) / 2f,
                    width = coverWidth,
                    height = coverHeight,
                    cornerPx = cornerPx,
                    color = preview.block
                )
            }
        }
    }
}

@Composable
private fun rememberLoopProgress(cycleMs: Int): Float {
    val transition = rememberInfiniteTransition(label = "home-layout-preview-loop")
    val progress by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = cycleMs, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "home-layout-preview-progress"
    )
    return progress
}

private class AutoGridGeometry(
    val lanes: Int,
    val widthPx: Float,
    val gapPx: Float,
    val coverAspectRatio: Float,
    val cornerPx: Float,
    val barPx: Float,
    val titlePx: Float,
    val blockColor: Color,
    val textColor: Color
)

private fun DrawScope.drawVerticalAutoGrid(geometry: AutoGridGeometry, progress: Float) {
    val cellWidth = cellWidthOf(geometry)
    if (cellWidth <= 0f) return
    val cellHeight = cellWidth / geometry.coverAspectRatio
    val titleBlock = drawFocusedTitle(geometry)
    val rowHeight = cellHeight + geometry.gapPx
    val sectionHeight = AUTO_GRID_ROWS_PER_SECTION * rowHeight
    val contentHeight = AUTO_GRID_SECTIONS * sectionHeight
    if (contentHeight <= 0f) return
    val base = titleBlock - progress * contentHeight
    repeat(2) { tile ->
        var y = base + tile * contentHeight
        repeat(AUTO_GRID_SECTIONS) {
            repeat(AUTO_GRID_ROWS_PER_SECTION) {
                drawCoverRow(geometry, y, cellWidth, cellHeight, 0f, geometry.lanes)
                y += rowHeight
            }
        }
    }
}

private fun DrawScope.drawHorizontalAutoGrid(geometry: AutoGridGeometry, progress: Float) {
    val titleBlock = drawFocusedTitle(geometry)
    val rowHeight = (size.height - titleBlock) / geometry.lanes
    val cellHeight = rowHeight - geometry.gapPx
    if (cellHeight <= 0f) return
    val cellWidth = cellHeight * geometry.coverAspectRatio
    val itemsPerRow = ceil(geometry.widthPx / (cellWidth + geometry.gapPx)).toInt()
        .coerceAtLeast(1) + AUTO_GRID_HORIZONTAL_OVERSCAN
    val contentWidth = itemsPerRow * (cellWidth + geometry.gapPx)
    var y = titleBlock
    repeat(geometry.lanes) {
        repeat(2) { tile ->
            val originX = -progress * contentWidth + tile * contentWidth
            drawCoverRow(geometry, y, cellWidth, cellHeight, originX, itemsPerRow)
        }
        y += cellHeight + geometry.gapPx
    }
}

private fun DrawScope.drawCoverRow(
    geometry: AutoGridGeometry,
    y: Float,
    cellWidth: Float,
    cellHeight: Float,
    originX: Float,
    count: Int
) {
    repeat(count) { column ->
        val x = originX + column * (cellWidth + geometry.gapPx)
        drawBlock(x, y, cellWidth, cellHeight, geometry.cornerPx, geometry.blockColor)
    }
}

private fun DrawScope.drawFocusedTitle(geometry: AutoGridGeometry): Float {
    if (geometry.titlePx <= 0f) return 0f
    val width = geometry.widthPx * ComponentDefaults.HomeLayoutPreview.focusedTitleBarWidthRatio
    drawBar(
        x = (geometry.widthPx - width) / 2f,
        y = 0f,
        width = width,
        height = geometry.titlePx,
        color = geometry.textColor
    )
    return geometry.titlePx + geometry.gapPx
}

private fun DrawScope.cellWidthOf(geometry: AutoGridGeometry): Float =
    (geometry.widthPx - geometry.gapPx * (geometry.lanes - 1)) / geometry.lanes



private fun DrawScope.drawCustomGrid(
    metrics: CustomGridMetrics,
    dotStripPx: Float,
    coverAspectRatio: Float,
    cornerPx: Float,
    dotSizePx: Float,
    dotGapPx: Float,
    offset: Float,
    blockColor: Color,
    activeColor: Color
) {
    val gapPx = metrics.gapPx
    val cellWidth = metrics.cellWidthPx
    val cellHeight = metrics.cellHeightPx
    if (cellWidth <= 0f || cellHeight <= 0f || size.height <= dotStripPx) return
    val coverWidth = minOf(cellWidth, cellHeight * coverAspectRatio)
    val coverHeight = coverWidth / coverAspectRatio
    val stride = size.width + gapPx
    val within = offset.mod(1f) * stride
    repeat(2) { page ->
        val originX = page * stride - within + metrics.offsetXPx
        repeat(metrics.rows) { row ->
            repeat(metrics.columns) { column ->
                drawBlock(
                    x = originX + column * (cellWidth + gapPx) + (cellWidth - coverWidth) / 2f,
                    y = metrics.offsetYPx + row * (cellHeight + gapPx) + (cellHeight - coverHeight) / 2f,
                    width = coverWidth,
                    height = coverHeight,
                    cornerPx = cornerPx,
                    color = blockColor
                )
            }
        }
    }
    val activePage = offset.roundToInt().mod(CUSTOM_GRID_PAGES)
    val stripWidth = CUSTOM_GRID_PAGES * dotSizePx + (CUSTOM_GRID_PAGES - 1) * dotGapPx
    val stripLeft = (size.width - stripWidth) / 2f
    repeat(CUSTOM_GRID_PAGES) { index ->
        val color = if (index == activePage) {
            activeColor
        } else {
            blockColor.copy(alpha = ComponentDefaults.Carousel.dotInactiveAlpha)
        }
        drawCircle(
            color = color,
            radius = dotSizePx / 2f,
            center = Offset(
                x = stripLeft + index * (dotSizePx + dotGapPx) + dotSizePx / 2f,
                y = size.height - dotSizePx / 2f
            )
        )
    }
}

private fun DrawScope.drawBlock(
    x: Float,
    y: Float,
    width: Float,
    height: Float,
    cornerPx: Float,
    color: Color
) {
    if (width <= 0f || height <= 0f) return
    drawRoundRect(
        color = color,
        topLeft = Offset(x, y),
        size = Size(width, height),
        cornerRadius = CornerRadius(cornerPx, cornerPx)
    )
}

private fun DrawScope.drawBar(x: Float, y: Float, width: Float, height: Float, color: Color) {
    drawBlock(x, y, width, height, height / 2f, color)
}
