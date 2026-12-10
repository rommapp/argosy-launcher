package com.nendo.argosy.ui.screens.home.columns

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.nendo.argosy.data.model.HeroFocusSpec
import com.nendo.argosy.domain.model.HomeColumnLabel
import com.nendo.argosy.ui.common.LocalRunningGames
import com.nendo.argosy.ui.common.fillMoves
import com.nendo.argosy.ui.common.shownState
import com.nendo.argosy.ui.components.DownloadStateBadge
import com.nendo.argosy.ui.components.DownloadWaterFill
import com.nendo.argosy.ui.components.GameStatusBadges
import com.nendo.argosy.ui.screens.home.ColumnsState
import com.nendo.argosy.ui.screens.home.GameDownloadIndicator
import com.nendo.argosy.ui.screens.home.HomeColumnUi
import com.nendo.argosy.ui.screens.home.HomeRowItem
import com.nendo.argosy.ui.theme.Dimens
import com.nendo.argosy.ui.theme.LocalArgosyTheme
import com.nendo.argosy.ui.theme.LocalArgosyType
import com.nendo.argosy.ui.theme.LocalMotionTier
import com.nendo.argosy.ui.theme.Motion
import com.nendo.argosy.ui.theme.generated.ComponentDefaults
import com.nendo.argosy.ui.theme.motionSpec
import com.nendo.argosy.ui.util.clickableNoFocus
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.roundToInt

private val Tokens = ComponentDefaults.HomeColumns

internal data class ColumnsStripMetrics(
    val geometry: ColumnsGeometry,
    val height: Float,
    val heroSpec: HeroFocusSpec,
    val heroRequestPx: Int
) {
    val surfaceWidth: Dp get() = geometry.width.dp
    val surfaceHeight: Dp get() = height.dp
    val columnWidth: Dp get() = geometry.columnWidth.dp
    val focusedWidth: Dp get() = geometry.focusedWidth.dp
}

@Composable
internal fun rememberColumnsStripMetrics(geometry: ColumnsGeometry, height: Float): ColumnsStripMetrics {
    val heroRequestPx = with(LocalDensity.current) { height.dp.roundToPx() }
    return remember(geometry, height, heroRequestPx) {
        ColumnsStripMetrics(geometry, height, columnsHeroFocusSpec(geometry, height), heroRequestPx)
    }
}

@Composable
internal fun ColumnsStrip(
    state: ColumnsState,
    metrics: ColumnsStripMetrics,
    showFocus: Boolean,
    open: () -> Float,
    push: () -> Float,
    onColumnTap: (offset: Int) -> Unit,
    onColumnLongPress: () -> Unit,
    downloadIndicatorFor: (HomeRowItem) -> GameDownloadIndicator,
    modifier: Modifier = Modifier,
    restingItem: (HomeColumnUi) -> HomeRowItem? = { null },
    reason: @Composable (HomeColumnUi) -> String = { columnReason(it) },
    focusedOverlay: @Composable BoxScope.(column: HomeColumnUi, item: HomeRowItem) -> Unit = { _, _ -> }
) {
    val size = state.columns.size
    if (size == 0) return
    val geometry = metrics.geometry
    val slots = geometry.slotCount
    val wraps = state.wraps
    val target = if (wraps) state.position else state.focusIndex
    val position = remember { Animatable(target.toFloat()) }
    val spec by rememberUpdatedState(motionSpec(tween<Float>(Tokens.moveMs, easing = Motion.argosyEase)))
    LaunchedEffect(target, slots) {
        if (abs(target - position.value) > slots) {
            position.snapTo(target.toFloat())
        } else {
            position.animateTo(target.toFloat(), spec)
        }
    }
    val window by remember(wraps, size, slots) {
        derivedStateOf {
            if (wraps) {
                val half = slots / 2 + 1
                (floor(position.value).toInt() - half)..(ceil(position.value).toInt() + half)
            } else {
                0 until size
            }
        }
    }
    val shown = window
    val first = shown.first
    Layout(
        content = {
            shown.forEach { slot ->
                key(slot) {
                    val column = state.columns[slot.mod(size)]
                    val itemIndex = state.itemIndexOf(column)
                    val fromFocus = slot - target
                    val item = restingItem(column).takeIf { fromFocus != 0 } ?: column.items.getOrNull(itemIndex)
                    if (item == null) {
                        Spacer(Modifier)
                    } else {
                        ColumnWindow(
                            column = column,
                            itemIndex = itemIndex,
                            item = item,
                            isFocused = fromFocus == 0,
                            showFocus = showFocus,
                            metrics = metrics,
                            widthProgress = { geometry.widthProgressAt(slot - position.value) },
                            leaving = push,
                            download = downloadIndicatorFor(item),
                            reason = reason,
                            focusedOverlay = focusedOverlay,
                            onTap = { onColumnTap(fromFocus) },
                            onLongPress = { if (fromFocus == 0) onColumnLongPress() else onColumnTap(fromFocus) }
                        )
                    }
                }
            }
        },
        modifier = modifier.fadedEnds(open)
    ) { measurables, constraints ->
        val at = position.value
        val opened = open()
        val pushed = push()
        val unit = density
        val height = constraints.maxHeight
        val placed = measurables.mapIndexed { index, measurable ->
            val slot = first + index
            val offset = slot - at
            val fromFocus = slot - target
            val width = if (fromFocus == 0) {
                geometry.widthAt(offset) + (geometry.openWidth(opened) - geometry.focusedWidth)
            } else {
                geometry.widthAt(offset)
            }
            val start = if (fromFocus == 0) {
                geometry.startOf(offset) + (geometry.openStart(opened) - geometry.startOf(0f))
            } else {
                geometry.startOf(offset) + geometry.pushTravel(fromFocus) * pushed
            }
            val placeable = measurable.measure(
                Constraints.fixed((width * unit).roundToInt().coerceAtLeast(0), height)
            )
            placeable to (start * unit).roundToInt()
        }
        layout(constraints.maxWidth, height) {
            placed.forEach { (placeable, x) -> placeable.placeRelative(x, 0) }
        }
    }
}

private fun Modifier.fadedEnds(open: () -> Float): Modifier = this
    .graphicsLayer {
        compositingStrategy = CompositingStrategy.Offscreen
        clip = true
    }
    .drawWithCache {
        val resting = artFade(0f)
        onDrawWithContent {
            drawContent()
            val opened = open()
            when {
                opened <= 0f -> drawRect(brush = resting, blendMode = BlendMode.DstIn)
                opened < 1f -> drawRect(brush = artFade(opened), blendMode = BlendMode.DstIn)
            }
        }
    }

private fun artFade(opened: Float): Brush = Brush.verticalGradient(
    *Tokens.artFadeStops.zip(Tokens.artFadeAlphas) { stop, alpha ->
        stop to Color.Black.copy(alpha = alpha + (1f - alpha) * opened)
    }.toTypedArray()
)

private data class ReelFrame(val index: Int, val item: HomeRowItem) {
    val key: String
        get() = when (item) {
            is HomeRowItem.Game -> "$REEL_GAME${item.game.id}"
            is HomeRowItem.Media -> "$REEL_MEDIA${item.media.itemId}"
            is HomeRowItem.ViewAll -> REEL_VIEW_ALL
        }
}

@Composable
private fun ColumnWindow(
    column: HomeColumnUi,
    itemIndex: Int,
    item: HomeRowItem,
    isFocused: Boolean,
    showFocus: Boolean,
    metrics: ColumnsStripMetrics,
    widthProgress: () -> Float,
    leaving: () -> Float,
    download: GameDownloadIndicator,
    reason: @Composable (HomeColumnUi) -> String,
    focusedOverlay: @Composable BoxScope.(column: HomeColumnUi, item: HomeRowItem) -> Unit,
    onTap: () -> Unit,
    onLongPress: () -> Unit
) {
    val theme = LocalArgosyTheme.current
    val shade = theme.surfaceBase
    val shadowWidth = Tokens.focusShadowWidthDp.dp
    Box(
        modifier = Modifier
            .zIndex(if (isFocused) 1f else 0f)
            .drawBehind {
                val strength = widthProgress() * (1f - leaving()) * Tokens.focusShadowAlpha
                if (strength <= 0f) return@drawBehind
                val reach = shadowWidth.toPx()
                val dark = Color.Black.copy(alpha = strength)
                drawRect(
                    brush = Brush.horizontalGradient(listOf(Color.Transparent, dark), startX = -reach, endX = 0f),
                    topLeft = Offset(-reach, 0f),
                    size = Size(reach, size.height)
                )
                drawRect(
                    brush = Brush.horizontalGradient(
                        listOf(dark, Color.Transparent),
                        startX = size.width,
                        endX = size.width + reach
                    ),
                    topLeft = Offset(size.width, 0f),
                    size = Size(reach, size.height)
                )
            }
            .graphicsLayer {
                alpha = Tokens.restingColumnAlpha + (1f - Tokens.restingColumnAlpha) * widthProgress()
            }
            .clickableNoFocus(onClick = onTap, onLongClick = onLongPress)
    ) {
        Box(Modifier.matchParentSize().clipToBounds()) {
            if (download.isShown) {
                DownloadWaterFill(
                    progress = download.progress,
                    paused = !download.shownState().fillMoves,
                    waveAmplitudePx = { it * Tokens.waterAmplitudeRatio },
                    modifier = Modifier.matchParentSize()
                ) {
                    ColumnReel(itemIndex, item, metrics, widthProgress)
                }
            } else {
                ColumnReel(itemIndex, item, metrics, widthProgress)
            }
            Box(
                Modifier.matchParentSize().drawBehind {
                    val dim = Tokens.restingShadeAlpha * (1f - widthProgress())
                    if (dim > 0f) drawRect(shade.copy(alpha = dim))
                }
            )
            if (download.hasMark) {
                DownloadStateBadge(
                    state = download.shownState(),
                    progress = download.progress,
                    badgeSize = if (isFocused) Dimens.iconXl else Dimens.iconLg,
                    modifier = Modifier.align(Alignment.Center)
                )
            }
            ColumnCaption(
                column = column,
                item = item,
                download = download,
                metrics = metrics,
                reason = reason(column),
                shown = { (1f - widthProgress() * CAPTION_FADE_RATE).coerceIn(0f, 1f) }
            )
            ColumnKicker(
                column = column,
                item = item,
                download = download,
                accented = isFocused && showFocus,
                metrics = metrics,
                reason = reason(column),
                shown = { focusedTextShown(widthProgress(), leaving()) }
            )
            if (isFocused) {
                Box(
                    Modifier
                        .matchParentSize()
                        .graphicsLayer { alpha = focusedTextShown(widthProgress(), leaving()) }
                ) {
                    focusedOverlay(column, item)
                }
            }
            if (isFocused && showsRowMarks(column.items.size)) {
                RowMarks(
                    count = column.items.size,
                    index = itemIndex,
                    modifier = Modifier
                        .align(BiasAlignment(1f, Tokens.pipsCenterRatio * 2f - 1f))
                        .padding(end = Tokens.pipsEndDp.dp)
                        .graphicsLayer { alpha = focusedTextShown(widthProgress(), leaving()) }
                )
            }
        }
    }
}

private fun focusedTextShown(widthProgress: Float, leaving: Float): Float =
    ((widthProgress - KICKER_FADE_START) / (1f - KICKER_FADE_START)).coerceIn(0f, 1f) * (1f - leaving)

@Composable
private fun BoxScope.ColumnReel(
    itemIndex: Int,
    item: HomeRowItem,
    metrics: ColumnsStripMetrics,
    widthProgress: () -> Float
) {
    val tier = LocalMotionTier.current
    AnimatedContent(
        targetState = ReelFrame(itemIndex, item),
        contentKey = { it.key },
        transitionSpec = {
            val direction = if (targetState.index < initialState.index) -1 else 1
            Motion.tierContent(tier, reelSlide(direction))
        },
        contentAlignment = Alignment.Center,
        label = "columns-reel",
        modifier = Modifier.matchParentSize()
    ) { frame ->
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            ColumnsHeroArt(
                item = frame.item,
                spec = metrics.heroSpec,
                requestSizePx = metrics.heroRequestPx,
                widthProgress = widthProgress,
                modifier = Modifier.requiredSize(metrics.surfaceWidth, metrics.surfaceHeight)
            )
        }
    }
}

private fun reelSlide(direction: Int): ContentTransform = ContentTransform(
    targetContentEnter = slideInVertically(tween(Tokens.moveMs, easing = Motion.argosyEase)) { direction * it },
    initialContentExit = slideOutVertically(tween(Tokens.moveMs, easing = Motion.argosyEase)) { -direction * it },
    sizeTransform = null
)

@Composable
private fun fittedColumnName(column: HomeColumnUi, style: TextStyle, maxWidth: Dp): String {
    val name = columnName(column)
    val platform = column.label as? HomeColumnLabel.Platform ?: return name
    val measurer = rememberTextMeasurer()
    val maxPx = with(LocalDensity.current) { maxWidth.roundToPx() }
    return remember(measurer, style, maxPx, platform) {
        platformLabel(platform.name, platform.shortName) {
            measurer.measure(it, style, maxLines = 1, softWrap = false).size.width <= maxPx
        }
    }
}

@Composable
private fun BoxScope.ColumnCaption(
    column: HomeColumnUi,
    item: HomeRowItem,
    download: GameDownloadIndicator,
    metrics: ColumnsStripMetrics,
    reason: String,
    shown: () -> Float
) {
    val theme = LocalArgosyTheme.current
    val type = LocalArgosyType.current
    val nameStyle = type.fact.copy(fontWeight = FontWeight.Bold)
    val textWidth = metrics.columnWidth - Tokens.captionPadHDp.dp * 2
    val scrim = theme.surfaceBase
    val scrimHeight = Tokens.captionScrimHeightDp.dp
    Column(
        modifier = Modifier
            .align(Alignment.BottomStart)
            .offset(y = -(metrics.surfaceHeight * Tokens.captionBottomRatio))
            .graphicsLayer { alpha = shown() }
            .drawBehind {
                val tall = scrimHeight.toPx()
                val top = (size.height - tall) / 2f
                drawRect(
                    brush = Brush.verticalGradient(
                        *Tokens.captionScrimStops.zip(Tokens.captionScrimAlphas) { stop, alpha ->
                            stop to scrim.copy(alpha = alpha)
                        }.toTypedArray(),
                        startY = top,
                        endY = top + tall
                    ),
                    topLeft = Offset(-size.width, top),
                    size = Size(size.width * 3f, tall)
                )
            }
            .padding(horizontal = Tokens.captionPadHDp.dp)
            .wrapContentWidth(Alignment.Start, unbounded = true)
            .width(textWidth),
        verticalArrangement = Arrangement.spacedBy(Tokens.captionGapDp.dp)
    ) {
        ItemStatusBadges(item, download)
        Text(
            text = fittedColumnName(column, nameStyle, textWidth),
            style = nameStyle,
            color = theme.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = reason,
            style = type.fact,
            color = theme.textSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun BoxScope.ColumnKicker(
    column: HomeColumnUi,
    item: HomeRowItem,
    download: GameDownloadIndicator,
    accented: Boolean,
    metrics: ColumnsStripMetrics,
    reason: String,
    shown: () -> Float
) {
    val theme = LocalArgosyTheme.current
    val type = LocalArgosyType.current
    val blurPx = with(LocalDensity.current) { Tokens.kickerShadowBlurDp.dp.toPx() }
    val shadow = Shadow(color = theme.surfaceBase.copy(alpha = Tokens.kickerShadowAlpha), blurRadius = blurPx)
    val nameStyle = type.fact.copy(fontWeight = FontWeight.Bold, shadow = shadow)
    val rowWidth = metrics.focusedWidth - Tokens.kickerPadHDp.dp * 2
    Row(
        modifier = Modifier
            .align(Alignment.TopStart)
            .offset(y = metrics.surfaceHeight * Tokens.kickerTopRatio)
            .graphicsLayer { alpha = shown() }
            .padding(horizontal = Tokens.kickerPadHDp.dp)
            .wrapContentWidth(Alignment.Start, unbounded = true)
            .width(rowWidth),
        horizontalArrangement = Arrangement.spacedBy(Dimens.spacingSm)
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(Tokens.kickerGapDp.dp)
        ) {
            Text(
                text = columnName(column),
                style = nameStyle,
                color = if (accented) theme.accentInk else theme.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = reason,
                style = type.fact.copy(shadow = shadow),
                color = theme.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        ItemStatusBadges(item, download)
    }
}

@Composable
private fun ItemStatusBadges(item: HomeRowItem, download: GameDownloadIndicator) {
    val game = (item as? HomeRowItem.Game)?.game ?: return
    GameStatusBadges(
        game = game,
        downloadIndicator = download,
        isRunning = LocalRunningGames.current.isRunning(game.id),
        horizontalArrangement = Arrangement.spacedBy(Dimens.spacingXs)
    )
}

@Composable
private fun RowMarks(count: Int, index: Int, modifier: Modifier = Modifier) {
    val color = LocalArgosyTheme.current.textPrimary
    val spec = motionSpec(tween<Dp>(Tokens.moveMs, easing = Motion.argosyEase))
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(Tokens.pipGapDp.dp)
    ) {
        repeat(count) { row ->
            val active = row == index
            val tall by animateDpAsState(
                targetValue = if (active) Tokens.pipActiveHeightDp.dp else Tokens.pipSizeDp.dp,
                animationSpec = spec,
                label = "columns-row-mark"
            )
            Box(
                Modifier
                    .width(Tokens.pipSizeDp.dp)
                    .height(tall)
                    .clip(CircleShape)
                    .background(color.copy(alpha = if (active) 1f else Tokens.pipRestingAlpha))
            )
        }
    }
}

private const val CAPTION_FADE_RATE = 2f
private const val KICKER_FADE_START = 0.5f
private const val REEL_GAME = "game:"
private const val REEL_MEDIA = "media:"
private const val REEL_VIEW_ALL = "view-all"
