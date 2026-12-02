package com.nendo.argosy.ui.components

import android.graphics.Bitmap
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.FilterAlt
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.nendo.argosy.R
import com.nendo.argosy.domain.model.TileRect
import com.nendo.argosy.ui.primitives.FocusIndicators
import com.nendo.argosy.ui.primitives.argosyFocusIndicators
import com.nendo.argosy.ui.screens.home.GameDownloadIndicator
import com.nendo.argosy.ui.screens.home.HomeGameUi
import com.nendo.argosy.ui.theme.Dimens
import com.nendo.argosy.ui.theme.LocalArgosyTheme
import com.nendo.argosy.ui.theme.LocalBoxArtStyle
import com.nendo.argosy.ui.theme.Motion
import com.nendo.argosy.ui.theme.generated.ComponentDefaults
import com.nendo.argosy.ui.theme.motionSpec
import com.nendo.argosy.ui.util.clickableNoFocus
import kotlin.math.roundToInt

private const val ALL_GAMES_CARD_KEY = -1L

/**
 * A library link tile drawn as a stack of its games' covers, the card on top centred over the ones
 * still to come. While the tile is engaged, [onCardTap] gets a tapped card's position and a
 * horizontal drag steps the stack through [onStep]. A tile not engaged takes every tap as [onClick].
 */
@Composable
internal fun LibraryStackTileBox(
    placement: Modifier,
    rect: TileRect,
    stack: LibraryStackContent,
    isFocused: Boolean,
    isEngaged: Boolean,
    isOverlapped: Boolean,
    editModeLabel: String?,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)?,
    onCardTap: ((Int) -> Unit)?,
    onStep: ((Int) -> Unit)?,
    downloadIndicatorFor: (Long) -> GameDownloadIndicator,
    onCoverLoadFailed: ((Long, String) -> Unit)?,
    onCoverLoaded: ((Long, Bitmap) -> Unit)?,
    useBoxArt: Boolean
) {
    val theme = LocalArgosyTheme.current
    val boxArtStyle = LocalBoxArtStyle.current
    val shape = RoundedCornerShape(boxArtStyle.cornerRadiusDp)
    val density = LocalDensity.current
    val stepPx = with(density) { ComponentDefaults.LibraryStack.swipeStepDp.dp.toPx() }
    val currentStep by rememberUpdatedState(onStep)
    val swipe = if (isEngaged && onStep != null) {
        Modifier.pointerInput(stepPx) {
            var carried = 0f
            detectHorizontalDragGestures(onDragStart = { carried = 0f }) { change, amount ->
                change.consume()
                carried += amount
                while (carried <= -stepPx) {
                    currentStep?.invoke(1)
                    carried += stepPx
                }
                while (carried >= stepPx) {
                    currentStep?.invoke(-1)
                    carried -= stepPx
                }
            }
        }
    } else {
        Modifier
    }

    Box(modifier = placement) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .then(if (isOverlapped) Modifier.alpha(OVERLAPPED_ALPHA) else Modifier)
                .clip(shape)
                .background(theme.surfaceRaised)
                .argosyFocusIndicators(
                    focused = isFocused && !isEngaged,
                    indicators = FocusIndicators.Ring,
                    shape = shape
                )
                .then(
                    if (onLongClick == null) {
                        Modifier.clickableNoFocus(onClick = onClick)
                    } else {
                        Modifier.clickableNoFocus(onClick = onClick, onLongClick = onLongClick)
                    }
                )
                .then(swipe)
        ) {
            val tileWidthPx = constraints.maxWidth.toFloat()
            val tileHeightPx = constraints.maxHeight.toFloat()
            val fill = ComponentDefaults.LibraryStack.cardFillRatio
            val aspect = boxArtStyle.aspectRatio
            val cardHeightPx = minOf(tileHeightPx * fill, tileWidthPx * fill / aspect)
            val cardWidthPx = cardHeightPx * aspect
            val cardTopPx = (tileHeightPx - cardHeightPx) / 2f
            val cardWidth = with(density) { cardWidthPx.toDp() }
            val cardHeight = with(density) { cardHeightPx.toDp() }
            val placements = remember(stack.position, stack.cardCount, tileWidthPx, cardWidthPx) {
                libraryStackPlacements(stack.position, stack.cardCount, tileWidthPx, cardWidthPx)
            }
            placements.forEach { card ->
                val gameId = stack.gameIds.getOrNull(card.index)
                key(gameId ?: ALL_GAMES_CARD_KEY) {
                    LibraryStackCard(
                        card = card,
                        cardWidth = cardWidth,
                        cardHeight = cardHeight,
                        cardWidthPx = cardWidthPx,
                        cardTopPx = cardTopPx,
                        onTap = onCardTap?.takeIf { isEngaged }?.let { tap -> { tap(card.index) } },
                        onLongClick = onLongClick
                    ) {
                        val isTop = isEngaged && card.depth == 0
                        if (gameId == null) {
                            AllGamesCard(count = stack.gameIds.size, isFocused = isTop, shape = shape)
                        } else {
                            StackCover(
                                game = stack.games[gameId],
                                isFocused = isTop,
                                rect = rect,
                                shape = shape,
                                downloadIndicatorFor = downloadIndicatorFor,
                                onCoverLoadFailed = onCoverLoadFailed,
                                onCoverLoaded = onCoverLoaded,
                                useBoxArt = useBoxArt
                            )
                        }
                    }
                }
            }
        }
        TileKindBadge(icon = Icons.Filled.FilterAlt, modifier = Modifier.align(Alignment.TopStart))
        if (editModeLabel != null && isFocused) {
            TileModeTab(label = editModeLabel, modifier = Modifier.align(Alignment.TopEnd))
        }
    }
}

@Composable
private fun LibraryStackCard(
    card: LibraryStackPlacement,
    cardWidth: Dp,
    cardHeight: Dp,
    cardWidthPx: Float,
    cardTopPx: Float,
    onTap: (() -> Unit)?,
    onLongClick: (() -> Unit)?,
    content: @Composable () -> Unit
) {
    val spec = motionSpec(tween<Float>(durationMillis = Motion.durationFast, easing = Motion.argosyEase))
    val centerX by animateFloatAsState(card.centerX, spec, label = "libraryStackX")
    val scale by animateFloatAsState(card.scale, spec, label = "libraryStackScale")
    val alpha by animateFloatAsState(card.alpha, spec, label = "libraryStackAlpha")
    val tap = onTap?.takeIf { card.alpha > 0f }
    Box(
        modifier = Modifier
            .zIndex(-card.depth.toFloat())
            .offset { IntOffset((centerX - cardWidthPx / 2f).roundToInt(), cardTopPx.roundToInt()) }
            .size(cardWidth, cardHeight)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
                this.alpha = alpha
            }
            .then(
                when {
                    tap == null -> Modifier
                    onLongClick == null -> Modifier.clickableNoFocus(onClick = tap)
                    else -> Modifier.clickableNoFocus(onClick = tap, onLongClick = onLongClick)
                }
            )
    ) {
        content()
    }
}

@Composable
private fun StackCover(
    game: HomeGameUi?,
    isFocused: Boolean,
    rect: TileRect,
    shape: Shape,
    downloadIndicatorFor: (Long) -> GameDownloadIndicator,
    onCoverLoadFailed: ((Long, String) -> Unit)?,
    onCoverLoaded: ((Long, Bitmap) -> Unit)?,
    useBoxArt: Boolean
) {
    if (game == null) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clip(shape)
                .background(LocalArgosyTheme.current.surfaceBase)
        )
        return
    }
    val indicatorFor by rememberUpdatedState(downloadIndicatorFor)
    val indicator by remember(game.id) { derivedStateOf { indicatorFor(game.id) } }
    val art = gameTileArt(customCoverPath = null, useBoxArt = useBoxArt)
    GameCard(
        game = game,
        isFocused = isFocused,
        focusScale = focusScaleForSpan(rect),
        downloadIndicator = indicator,
        showPlatformBadge = art.showsPlatformBadge,
        onCoverLoadFailed = onCoverLoadFailed,
        onCoverLoaded = onCoverLoaded,
        useBoxArt = art.drawsBoxArt,
        modifier = Modifier.fillMaxSize()
    )
}

@Composable
private fun AllGamesCard(count: Int, isFocused: Boolean, shape: Shape) {
    val theme = LocalArgosyTheme.current
    Column(
        modifier = Modifier
            .fillMaxSize()
            .clip(shape)
            .background(theme.surfaceBase)
            .argosyFocusIndicators(focused = isFocused, indicators = FocusIndicators.Ring, shape = shape)
            .padding(Dimens.spacingSm),
        verticalArrangement = Arrangement.spacedBy(Dimens.spacingXs, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(
            imageVector = Icons.Filled.FilterAlt,
            contentDescription = null,
            tint = if (isFocused) theme.focusAccent else theme.textDim,
            modifier = Modifier.size(Dimens.iconMd)
        )
        Text(
            text = pluralStringResource(R.plurals.home_grid_tile_library_stack_all, count, count),
            style = MaterialTheme.typography.labelMedium,
            color = theme.textDim,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
    }
}
