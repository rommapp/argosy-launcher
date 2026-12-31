package com.nendo.argosy.ui.components

import android.graphics.Bitmap
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CollectionsBookmark
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.FilterAlt
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Star
import com.nendo.argosy.ui.primitives.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.nendo.argosy.R
import com.nendo.argosy.domain.model.TileRect
import com.nendo.argosy.ui.common.groupedPluralResource
import com.nendo.argosy.ui.common.groupedStringResource
import com.nendo.argosy.ui.common.rememberCoverAspectRatio
import com.nendo.argosy.ui.primitives.FocusIndicators
import com.nendo.argosy.ui.primitives.argosyFocusIndicators
import com.nendo.argosy.ui.screens.home.GameDownloadIndicator
import com.nendo.argosy.ui.screens.home.HomeGameUi
import com.nendo.argosy.ui.theme.Dimens
import com.nendo.argosy.ui.theme.LocalArgosyTheme
import com.nendo.argosy.ui.theme.LocalArgosyType
import com.nendo.argosy.ui.theme.LocalBoxArtStyle
import com.nendo.argosy.ui.theme.Motion
import com.nendo.argosy.ui.theme.generated.ComponentDefaults
import com.nendo.argosy.ui.theme.motionSpec
import com.nendo.argosy.ui.theme.reducedMotion
import com.nendo.argosy.ui.util.clickableNoFocus
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

private const val ALL_GAMES_CARD_KEY = -1L
private const val STACK_TITLE_LINES = 2
private const val STACK_SUMMARY_LINES = 4
private const val STACK_FACT_LIMIT = 3

@Composable
internal fun LibraryStackTileBox(
    placement: Modifier,
    rect: TileRect,
    label: String,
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
    val tokens = ComponentDefaults.LibraryStack
    val boxArtStyle = LocalBoxArtStyle.current
    val shape = RoundedCornerShape(boxArtStyle.cornerRadiusDp)
    val density = LocalDensity.current
    val stepPx = with(density) { tokens.swipeStepDp.dp.toPx() }
    val spec = remember(density) {
        with(density) {
            LibraryStackSpec(sliver = tokens.sliverDp.dp.toPx(), textReserve = tokens.gapTextReserveDp.dp.toPx())
        }
    }
    val namesMinPx = with(density) { tokens.gapNamesMinDp.dp.toPx() }
    val factsMinPx = with(density) { tokens.gapFactsMinDp.dp.toPx() }
    val gapLinePx = rememberStackGapLineWidthPx(stack.gameIds.size)
    val namesLinePx = gapLinePx + with(density) { (tokens.gapPaddingDp.dp * 2).toPx() }
    val factsLinePx = gapLinePx + with(density) { (tokens.gapPaddingDp.dp + tokens.gapFactsPaddingDp.dp).toPx() }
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
    val liftDp = when {
        isEngaged -> tokens.liftEngagedDp.dp
        isFocused -> tokens.liftDp.dp
        else -> 0.dp
    }
    val liftPx = with(density) { liftDp.toPx() }
    val pileDim = when {
        isEngaged -> tokens.pileDimAlphaEngaged
        isFocused -> tokens.pileDimAlphaFocused
        else -> tokens.pileDimAlpha
    }
    val frontDim = if (isFocused || isEngaged) 0f else tokens.frontDimAlpha

    Box(modifier = placement) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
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
            val card = libraryStackCardSize(tileWidthPx, tileHeightPx, aspect)
            val cardTopPx = (tileHeightPx - card.height) / 2f
            val cardWidth = with(density) { card.width.toDp() }
            val cardHeight = with(density) { card.height.toDp() }
            val geometry = remember(tileWidthPx, card.width, spec) {
                libraryStackGeometry(tileWidthPx, card.width, spec)
            }
            val placements = remember(shown, stack.cardCount, geometry) {
                libraryStackPlacements(shown, stack.cardCount, geometry)
            }
            placements.forEach { cardPlacement ->
                val gameId = stack.gameIds.getOrNull(cardPlacement.index)
                val isFront = cardPlacement.depth == 0
                key(gameId ?: ALL_GAMES_CARD_KEY) {
                    LibraryStackCard(
                        card = cardPlacement,
                        cardWidth = cardWidth,
                        cardHeight = cardHeight,
                        cardWidthPx = card.width,
                        cardTopPx = cardTopPx,
                        liftPx = if (isFront) liftPx else 0f,
                        scale = if (isFront && isEngaged) tokens.engagedScale else 1f,
                        dimAlpha = if (isFront) frontDim else pileDim,
                        shape = shape,
                        onTap = onCardTap?.takeIf { isEngaged }?.let { tap -> { tap(cardPlacement.index) } },
                        onLongClick = onLongClick
                    ) {
                        val framed = isFront && (isFocused || isEngaged)
                        if (gameId == null) {
                            AllGamesCard(kind = stack.kind, count = stack.gameIds.size, isFocused = framed, shape = shape)
                        } else {
                            StackCover(
                                game = stack.games[gameId],
                                isFocused = framed,
                                isOverlapped = isOverlapped,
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
            val text = libraryStackText(geometry.gapWidth, namesMinPx, factsMinPx, namesLinePx, factsLinePx)
            if (text == LibraryStackText.NONE) {
                TileKindBadge(icon = stack.kind.badgeIcon, modifier = Modifier.align(Alignment.BottomEnd))
            } else {
                val gapWidth = with(density) { geometry.gapWidth.toDp() }
                val position = (shown + 1).takeIf { shown < stack.gameIds.size }
                val wide = text == LibraryStackText.FACTS
                val tall = rect.rowSpan > 1
                StackRowLabel(
                    name = label,
                    count = stack.gameIds.size,
                    position = position.takeIf { wide },
                    wide = wide,
                    tall = tall,
                    modifier = Modifier
                        .offset { IntOffset((geometry.earlierLeft + geometry.cardWidth).roundToInt(), 0) }
                        .width(gapWidth)
                        .fillMaxHeight()
                )
                StackGameLabel(
                    game = frontGame,
                    count = stack.gameIds.size,
                    position = position,
                    wide = wide,
                    tall = tall,
                    showTitle = isEngaged,
                    modifier = Modifier
                        .offset { IntOffset((geometry.frontLeft + geometry.cardWidth).roundToInt(), 0) }
                        .width(gapWidth)
                        .fillMaxHeight()
                )
            }
        }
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
private fun rememberStackGapLineWidthPx(count: Int): Float {
    val type = LocalArgosyType.current
    val measurer = rememberTextMeasurer()
    val countLine = groupedPluralResource(R.plurals.home_grid_stack_count, count, count)
    val lastPlaceLine = groupedStringResource(R.string.home_grid_stack_position, count, count)
    return remember(measurer, type, countLine, lastPlaceLine) {
        maxOf(
            measurer.measure(countLine, type.caption, softWrap = false, maxLines = 1).size.width,
            measurer.measure(lastPlaceLine, type.fact, softWrap = false, maxLines = 1).size.width
        ).toFloat()
    }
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
    liftPx: Float,
    scale: Float,
    dimAlpha: Float,
    shape: Shape,
    onTap: (() -> Unit)?,
    onLongClick: (() -> Unit)?,
    content: @Composable () -> Unit
) {
    val move = motionSpec(tween<Float>(ComponentDefaults.LibraryStack.moveMs, easing = Motion.argosyEase))
    val fade = motionSpec(tween<Float>(ComponentDefaults.LibraryStack.dimMs, easing = LinearEasing))
    val centerX by animateFloatAsState(card.centerX, move, label = "libraryStackX")
    val alpha by animateFloatAsState(card.alpha, fade, label = "libraryStackAlpha")
    val lift by animateFloatAsState(liftPx, move, label = "libraryStackLift")
    val grown by animateFloatAsState(scale, move, label = "libraryStackScale")
    val dim by animateFloatAsState(dimAlpha, fade, label = "libraryStackDim")
    val tap = onTap?.takeIf { card.alpha > 0f }
    Box(
        modifier = Modifier
            .zIndex(-card.depth.toFloat())
            .offset { IntOffset((centerX - cardWidthPx / 2f).roundToInt(), cardTopPx.roundToInt()) }
            .size(cardWidth, cardHeight)
            .graphicsLayer {
                translationY = -lift
                scaleX = grown
                scaleY = grown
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
        if (dim > 0f) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clip(shape)
                    .background(Color.Black.copy(alpha = dim))
            )
        }
    }
}

@Composable
private fun StackCover(
    game: HomeGameUi?,
    isFocused: Boolean,
    isOverlapped: Boolean,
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
                .background(LocalArgosyTheme.current.surfaceRaised)
        )
        return
    }
    val indicatorFor by rememberUpdatedState(downloadIndicatorFor)
    val indicator by remember(game.id) { derivedStateOf { indicatorFor(game.id) } }
    val art = gameTileArt(customCoverPath = null, useBoxArt = useBoxArt)
    GameCard(
        game = game,
        isFocused = isFocused,
        focusScale = 1f,
        downloadIndicator = indicator,
        showPlatformBadge = art.showsPlatformBadge,
        alphaOverride = if (isOverlapped) OVERLAPPED_ALPHA else null,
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
            .background(theme.surfaceRaised)
            .argosyFocusIndicators(focused = isFocused, indicators = FocusIndicators.Ring, shape = shape)
            .padding(Dimens.spacingSm),
        verticalArrangement = Arrangement.spacedBy(Dimens.spacingXs, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(
            imageVector = kind.badgeIcon,
            contentDescription = null,
            tint = if (isFocused) theme.accentInk else theme.textSecondary,
            modifier = Modifier.size(Dimens.iconMd)
        )
        Text(
            text = groupedPluralResource(label, count, count),
            style = LocalArgosyType.current.caption,
            color = theme.textSecondary,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun StackRowLabel(
    name: String,
    count: Int,
    position: Int?,
    wide: Boolean,
    tall: Boolean,
    modifier: Modifier
) {
    val theme = LocalArgosyTheme.current
    val type = LocalArgosyType.current
    val tokens = ComponentDefaults.LibraryStack
    val align = if (wide) TextAlign.End else TextAlign.Center
    Column(
        modifier = modifier.padding(
            start = tokens.gapPaddingDp.dp,
            end = if (wide) tokens.gapFactsPaddingDp.dp else tokens.gapPaddingDp.dp
        ),
        verticalArrangement = Arrangement.spacedBy(Dimens.spacingXs, Alignment.CenterVertically),
        horizontalAlignment = if (wide) Alignment.End else Alignment.CenterHorizontally
    ) {
        Text(
            text = name,
            style = when {
                wide && tall -> type.screenTitle
                wide -> type.row
                else -> type.body
            },
            fontWeight = FontWeight.Bold,
            color = theme.textPrimary,
            textAlign = align,
            maxLines = STACK_TITLE_LINES,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = groupedPluralResource(R.plurals.home_grid_stack_count, count, count),
            style = type.caption,
            color = theme.textSecondary,
            textAlign = align,
            maxLines = 1
        )
        if (position != null) {
            Text(
                text = groupedStringResource(R.string.home_grid_stack_position, position, count),
                style = type.fact,
                color = theme.textSecondary,
                textAlign = align,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun StackGameLabel(
    game: HomeGameUi?,
    count: Int,
    position: Int?,
    wide: Boolean,
    tall: Boolean,
    showTitle: Boolean,
    modifier: Modifier
) {
    val theme = LocalArgosyTheme.current
    val type = LocalArgosyType.current
    val tokens = ComponentDefaults.LibraryStack
    if (!wide) {
        val titleAlpha by animateFloatAsState(
            targetValue = if (showTitle) 1f else 0f,
            animationSpec = motionSpec(tween<Float>(tokens.dimMs, easing = LinearEasing)),
            label = "libraryStackTitle"
        )
        Column(
            modifier = modifier.padding(horizontal = tokens.gapPaddingDp.dp),
            verticalArrangement = Arrangement.spacedBy(Dimens.spacingXs, Alignment.CenterVertically),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            if (position != null) {
                Text(
                    text = groupedStringResource(R.string.home_grid_stack_position, position, count),
                    style = type.fact,
                    color = theme.textSecondary,
                    maxLines = 1
                )
            }
            if (game != null) {
                Text(
                    text = game.title,
                    style = type.caption,
                    fontWeight = FontWeight.SemiBold,
                    color = theme.textPrimary,
                    textAlign = TextAlign.Center,
                    maxLines = STACK_TITLE_LINES,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.graphicsLayer { alpha = titleAlpha }
                )
            }
        }
        return
    }
    if (game == null) return
    Column(
        modifier = modifier.padding(start = tokens.gapFactsPaddingDp.dp, end = tokens.gapPaddingDp.dp),
        verticalArrangement = Arrangement.spacedBy(Dimens.spacingXs, Alignment.CenterVertically),
        horizontalAlignment = Alignment.Start
    ) {
        GameTitle(
            title = game.title,
            titleStyle = (if (tall) type.screenTitle else type.row).copy(fontWeight = FontWeight.Bold),
            titleColor = theme.textPrimary,
            maxLines = STACK_TITLE_LINES
        )
        Text(
            text = game.releaseYear?.let {
                stringResource(R.string.home_grid_stack_tag, game.platformDisplayName, it.toString())
            } ?: game.platformDisplayName,
            style = type.caption,
            fontWeight = FontWeight.SemiBold,
            color = theme.textSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        StackGameFacts(game)
        val summary = game.description?.takeIf { tall && it.isNotBlank() }
        if (summary != null) {
            Text(
                text = summary,
                style = type.body,
                color = theme.textSecondary,
                maxLines = STACK_SUMMARY_LINES,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun StackGameFacts(game: HomeGameUi) {
    val context = LocalContext.current
    val facts = buildList {
        game.rating?.takeIf { it > 0f }?.let {
            add(Icons.Filled.Star to stringResource(R.string.home_grid_stack_rating, it.toInt()))
        }
        if (game.playTimeMinutes > 0) {
            add(Icons.Filled.Schedule to formatPlayTime(context, game.playTimeMinutes))
        }
        if (game.achievementCount > 0) {
            add(Icons.Filled.EmojiEvents to "${game.earnedAchievementCount}/${game.achievementCount}")
        }
    }.take(STACK_FACT_LIMIT)
    if (facts.isEmpty()) return
    val theme = LocalArgosyTheme.current
    Row(
        horizontalArrangement = Arrangement.spacedBy(Dimens.spacingMd),
        verticalAlignment = Alignment.CenterVertically
    ) {
        facts.forEach { (icon, value) ->
            Row(
                horizontalArrangement = Arrangement.spacedBy(Dimens.spacingXs),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = theme.textSecondary,
                    modifier = Modifier.size(Dimens.iconXs)
                )
                Text(
                    text = value,
                    style = LocalArgosyType.current.fact,
                    color = theme.textPrimary,
                    maxLines = 1,
                    softWrap = false
                )
            }
        }
    }
}
