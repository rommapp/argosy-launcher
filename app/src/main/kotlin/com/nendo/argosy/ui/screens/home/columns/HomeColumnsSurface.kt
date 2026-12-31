package com.nendo.argosy.ui.screens.home.columns

import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import com.nendo.argosy.ui.theme.LocalArgosyTheme
import com.nendo.argosy.ui.theme.LocalArgosyType
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.nendo.argosy.ui.common.rememberCoverGlowPalette
import com.nendo.argosy.ui.components.CoverGlowBackdrop
import com.nendo.argosy.ui.components.shortScreenHintClearance
import com.nendo.argosy.ui.screens.home.ColumnsState
import com.nendo.argosy.ui.screens.home.GameDownloadIndicator
import com.nendo.argosy.ui.screens.home.carousel.homeTitleComesFirst
import com.nendo.argosy.ui.screens.home.carousel.sectionWidthBeforeStatusPill
import com.nendo.argosy.ui.screens.home.HomeRowItem
import com.nendo.argosy.ui.screens.home.HomeTakeoverProgress
import com.nendo.argosy.ui.screens.home.HomeUiState
import com.nendo.argosy.ui.theme.backdrop.LocalSurfaceBackdrop
import com.nendo.argosy.ui.theme.backdrop.drawsLattice
import com.nendo.argosy.ui.theme.generated.ComponentDefaults

private val Tokens = ComponentDefaults.HomeColumns

/**
 * Whether Columns draws the living backdrop itself, with the orbs answering input. It does while
 * Cover Glow is the player's backdrop. A patterned backdrop shows between and behind the columns,
 * and a backdrop switched off leaves them on the plain canvas.
 */
@Composable
fun columnsDrawOwnBackdrop(): Boolean {
    val backdrop = LocalSurfaceBackdrop.current
    return backdrop.enabled && !backdrop.preset.drawsLattice
}

/**
 * The focused item as the band draws it, or null while no column holds one.
 */
fun HomeUiState.columnsBandContent(): ColumnsBandContent? {
    val column = columns.focusedColumn ?: return null
    val item = columns.focusedItem ?: return null
    val game = (item as? HomeRowItem.Game)?.game
    return ColumnsBandContent(
        columnId = column.id,
        itemIndex = columns.itemIndexOf(column),
        item = item,
        progress = columns.progressFor(game?.id),
        friends = friendsFor(game)
    )
}

@Composable
internal fun HomeColumnsSurface(
    uiState: HomeUiState,
    showFocus: Boolean,
    takeover: HomeTakeoverProgress,
    onSlotCount: (Int) -> Unit,
    onFocusedWindow: (Rect) -> Unit,
    onColumnTap: (offset: Int) -> Unit,
    onColumnLongPress: () -> Unit,
    onCoverLoadFailed: (Long, String) -> Unit,
    onCoverLoaded: (Long, Bitmap) -> Unit,
    downloadIndicatorFor: (HomeRowItem) -> GameDownloadIndicator,
    modifier: Modifier = Modifier,
    bottomInset: Dp = Dp.Hairline,
    underText: @Composable () -> Unit = {}
) {
    var root by remember { mutableStateOf(Offset.Zero) }
    var windowOrigin by remember { mutableStateOf(Offset.Zero) }
    BoxWithConstraints(
        modifier.fillMaxSize().onGloballyPositioned {
            root = it.positionInRoot()
            windowOrigin = it.positionInWindow()
        }
    ) {
        val geometry = remember(maxWidth) { columnsGeometry(maxWidth.value) }
        val metrics = rememberColumnsStripMetrics(geometry, maxHeight.value)
        val slots = geometry.slotCount
        val reportSlots by rememberUpdatedState(onSlotCount)
        LaunchedEffect(slots) { reportSlots(slots) }

        val density = LocalDensity.current
        val window = remember(geometry, metrics.height, root, density) {
            with(density) {
                val left = root.x + geometry.startOf(0f).dp.toPx()
                Rect(
                    left = left,
                    top = root.y,
                    right = left + geometry.focusedWidth.dp.toPx(),
                    bottom = root.y + metrics.height.dp.toPx()
                )
            }
        }
        val reportWindow by rememberUpdatedState(onFocusedWindow)
        LaunchedEffect(window) { reportWindow(window) }

        val state = uiState.columns
        if (columnsDrawOwnBackdrop()) {
            val focusedIndex = state.focusedColumn?.let { state.itemIndexOf(it) } ?: 0
            CoverGlowBackdrop(
                palette = rememberCoverGlowPalette(),
                inputPulse = state.position * PULSE_STRIDE + focusedIndex,
                modifier = Modifier.matchParentSize()
            )
            Box(
                Modifier
                    .matchParentSize()
                    .background(LocalArgosyTheme.current.surfaceBase.copy(alpha = Tokens.backdropShadeAlpha))
            )
        }
        val bandShown = uiState.columnsConfig.showInfoBand
        val bandHeight = if (maxWidth <= maxHeight) Tokens.bandStackedHeightDp.dp else Tokens.bandHeightDp.dp
        val bandBottom = maxOf(Tokens.bandBottomDp.dp, shortScreenHintClearance())
        val playWidth = bandPlayWidth(maxWidth.value, maxHeight.value)?.dp
        ColumnsStrip(
            state = state,
            metrics = metrics,
            takeover = takeover,
            onColumnTap = onColumnTap,
            onColumnLongPress = onColumnLongPress,
            downloadIndicatorFor = downloadIndicatorFor,
            modifier = Modifier.matchParentSize(),
            captionFloor = if (bandShown) {
                bandBottom + bottomInset + bandHeight + Tokens.captionBandGapDp.dp
            } else {
                0.dp
            }
        )
        Box(Modifier.matchParentSize()) { underText() }
        ColumnsScrim(
            shown = { 1f - takeover.push },
            modifier = Modifier.matchParentSize(),
            labelSpot = true,
            bottomInset = bottomInset + if (bandShown) bandBottom - Tokens.bandBottomDp.dp else 0.dp,
            playSpot = bandShown && maxWidth > maxHeight && playWidth != null
        )
        ColumnsCurrentLabel(
            state = state,
            showFocus = showFocus,
            origin = windowOrigin,
            maxWidth = maxWidth.value,
            shown = { 1f - takeover.push }
        )

        val content = uiState.columnsBandContent() ?: return@BoxWithConstraints
        val edge = Tokens.edgeDp.dp
        if (bandShown) {
            val stacked = maxWidth <= maxHeight
            val travel = Tokens.launchBandTravelDp.dp
            ColumnsBand(
                content = content,
                stacked = stacked,
                titleFirst = homeTitleComesFirst(maxWidth.value, maxHeight.value),
                playWidth = playWidth,
                onCoverLoadFailed = onCoverLoadFailed,
                onCoverLoaded = onCoverLoaded,
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(start = edge, end = edge, bottom = bandBottom + bottomInset)
                    .fillMaxWidth()
                    .height(if (stacked) Tokens.bandStackedHeightDp.dp else Tokens.bandHeightDp.dp)
                    .graphicsLayer {
                        val gone = takeover.push
                        translationY = gone * travel.toPx()
                        alpha = 1f - gone
                    }
            )
        } else {
            ColumnsNameLine(
                title = content.title,
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(start = edge, end = edge, bottom = Tokens.nameLineBottomDp.dp + bottomInset)
                    .fillMaxWidth()
                    .graphicsLayer { alpha = 1f - takeover.push }
            )
        }
    }
}

@Composable
private fun BoxScope.ColumnsCurrentLabel(
    state: ColumnsState,
    showFocus: Boolean,
    origin: Offset,
    maxWidth: Float,
    shown: () -> Float
) {
    val focused = state.focusedColumn ?: return
    val left = (CarouselTokens.edgeDp - CarouselTokens.sectionLabelPadHDp).coerceAtLeast(0).toFloat()
    val top = CarouselTokens.sectionTopDp.toFloat()
    val height = Tokens.sectionStripHeightDp.toFloat()
    val width = sectionWidthBeforeStatusPill(
        fullWidth = maxWidth - left - CarouselTokens.edgeDp,
        left = left,
        top = top,
        height = height,
        origin = origin
    )
    Box(
        modifier = Modifier
            .align(Alignment.TopStart)
            .offset(x = left.dp, y = top.dp)
            .size(width.dp, height.dp)
            .graphicsLayer { alpha = shown() },
        contentAlignment = Alignment.CenterStart
    ) {
        val theme = LocalArgosyTheme.current
        val type = LocalArgosyType.current
        Column(modifier = Modifier.padding(horizontal = CarouselTokens.sectionLabelPadHDp.dp)) {
            Text(
                text = columnName(focused),
                style = type.row.copy(fontWeight = FontWeight.Bold),
                color = if (showFocus) theme.accentInk else theme.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = columnReason(focused),
                style = type.fact,
                color = theme.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

private val CarouselTokens = ComponentDefaults.HomeCarousel

private const val PULSE_STRIDE = 1000
