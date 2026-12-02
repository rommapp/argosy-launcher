package com.nendo.argosy.ui.components

import android.graphics.Bitmap
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.material.icons.filled.CollectionsBookmark
import androidx.compose.material.icons.filled.FilterAlt
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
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
import com.nendo.argosy.ui.common.rememberCoverAspectRatio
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
import com.nendo.argosy.ui.theme.reducedMotion
import com.nendo.argosy.ui.util.clickableNoFocus
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

private const val ALL_GAMES_CARD_KEY = -1L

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
    val insetPx = with(density) { ComponentDefaults.LibraryStack.insetDp.dp.toPx() }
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
    val shown = rememberSteppedPosition(stack.position)
    val frontGame = libraryStackFrontGameId(stack.gameIds, shown)?.let { stack.games[it] }
    val aspect = if (boxArtStyle.nativeAspectRatio) {
        rememberCoverAspectRatio(frontGame?.coverPath, boxArtStyle.aspectRatio)
    } else {
        boxArtStyle.aspectRatio
    }
    val settledColors = rememberSettledTint(stack.paletteGame?.gradientColors, landed = shown == stack.position)
    val accent = boxArtStyle.accentColor ?: theme.focusAccent
    val framed = isFocused && !isEngaged
    val borderBrush = wideTileBorderBrush(
        style = boxArtStyle.borderStyle,
        gradientColors = settledColors,
        accent = accent,
        secondary = boxArtStyle.secondaryColor ?: accent
    ).takeIf { framed && boxArtStyle.borderThicknessDp.value > 0f }

    Box(modifier = placement) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .boxArtFrame(
                    isFocused = framed,
                    focusScale = focusScaleForSpan(rect),
                    alphaOverride = if (isOverlapped) OVERLAPPED_ALPHA else null,
                    artworkGradient = settledColors,
                    background = SolidColor(tileFrameFill(theme.surfaceRaised))
                )
                .clip(shape)
                .then(
                    if (borderBrush != null) {
                        Modifier.border(boxArtStyle.borderThicknessDp, borderBrush, shape)
                    } else {
                        Modifier
                    }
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
            val card = libraryStackCardSize(tileWidthPx, tileHeightPx, aspect, insetPx)
            val cardTopPx = (tileHeightPx - card.height) / 2f
            val cardWidth = with(density) { card.width.toDp() }
            val cardHeight = with(density) { card.height.toDp() }
            val placements = remember(shown, stack.cardCount, tileWidthPx, card.width, insetPx) {
                libraryStackPlacements(shown, stack.cardCount, tileWidthPx, card.width, insetPx)
            }
            placements.forEach { cardPlacement ->
                val gameId = stack.gameIds.getOrNull(cardPlacement.index)
                key(gameId ?: ALL_GAMES_CARD_KEY) {
                    LibraryStackCard(
                        card = cardPlacement,
                        cardWidth = cardWidth,
                        cardHeight = cardHeight,
                        cardWidthPx = card.width,
                        cardTopPx = cardTopPx,
                        onTap = onCardTap?.takeIf { isEngaged }?.let { tap -> { tap(cardPlacement.index) } },
                        onLongClick = onLongClick
                    ) {
                        val isTop = isEngaged && cardPlacement.depth == 0
                        if (gameId == null) {
                            AllGamesCard(kind = stack.kind, count = stack.gameIds.size, isFocused = isTop, shape = shape)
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
        TileKindBadge(icon = stack.kind.badgeIcon, modifier = Modifier.align(Alignment.BottomEnd))
        if (editModeLabel != null && isFocused) {
            TileModeTab(label = editModeLabel, modifier = Modifier.align(Alignment.TopEnd))
        }
    }
}

private val LibraryStackKind.badgeIcon: ImageVector
    get() = when (this) {
        LibraryStackKind.LIBRARY_LINK -> Icons.Filled.FilterAlt
        LibraryStackKind.COLLECTION -> Icons.Filled.CollectionsBookmark
    }

@Composable
private fun rememberSettledTint(target: Pair<Color, Color>?, landed: Boolean): Pair<Color, Color>? {
    var settled by remember { mutableStateOf(target) }
    LaunchedEffect(target, landed) {
        if (!landed) return@LaunchedEffect
        delay(ComponentDefaults.LibraryStack.paletteSettleMs.toLong())
        settled = target
    }
    return settled
}

@Composable
private fun rememberSteppedPosition(target: Int): Int {
    val reduced = reducedMotion()
    var shown by remember { mutableIntStateOf(target) }
    LaunchedEffect(target, reduced) {
        if (reduced) {
            shown = target
            return@LaunchedEffect
        }
        while (shown != target) {
            shown = libraryStackStepToward(shown, target)
            if (shown != target) delay(ComponentDefaults.LibraryStack.jumpStepMs.toLong())
        }
    }
    return shown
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
                .background(tileFrameFill(LocalArgosyTheme.current.surfaceBase))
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
private fun AllGamesCard(kind: LibraryStackKind, count: Int, isFocused: Boolean, shape: Shape) {
    val theme = LocalArgosyTheme.current
    val label = when (kind) {
        LibraryStackKind.LIBRARY_LINK -> R.plurals.home_grid_tile_library_stack_all
        LibraryStackKind.COLLECTION -> R.plurals.home_grid_tile_collection_stack_all
    }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .clip(shape)
            .background(tileFrameFill(theme.surfaceBase))
            .argosyFocusIndicators(focused = isFocused, indicators = FocusIndicators.Ring, shape = shape)
            .padding(Dimens.spacingSm),
        verticalArrangement = Arrangement.spacedBy(Dimens.spacingXs, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(
            imageVector = kind.badgeIcon,
            contentDescription = null,
            tint = if (isFocused) theme.focusAccent else theme.textDim,
            modifier = Modifier.size(Dimens.iconMd)
        )
        Text(
            text = pluralStringResource(label, count, count),
            style = MaterialTheme.typography.labelMedium,
            color = theme.textDim,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
    }
}
