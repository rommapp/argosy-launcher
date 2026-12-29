package com.nendo.argosy.ui.screens.home.carousel

import android.graphics.Bitmap
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.nendo.argosy.data.preferences.NewBadgePlacement
import com.nendo.argosy.ui.common.coverSizeWithin
import com.nendo.argosy.ui.common.rememberGameArtAspectRatio
import com.nendo.argosy.ui.components.GameCardWithNewBadge
import com.nendo.argosy.ui.components.MediaCard
import com.nendo.argosy.ui.components.ViewAllCard
import com.nendo.argosy.ui.components.mediaPosterAspectRatio
import com.nendo.argosy.ui.navigation.navTransitionOrigin
import com.nendo.argosy.ui.screens.home.GameDownloadIndicator
import com.nendo.argosy.ui.screens.home.HomeRowItem
import com.nendo.argosy.ui.theme.LocalBoxArtStyle
import com.nendo.argosy.ui.theme.LocalMotionTier
import com.nendo.argosy.ui.theme.Motion
import com.nendo.argosy.ui.theme.MotionTier
import com.nendo.argosy.ui.theme.generated.ComponentDefaults
import com.nendo.argosy.ui.theme.motionSpec
import com.nendo.argosy.ui.theme.reducedMotion
import com.nendo.argosy.ui.util.clickableNoFocus
import com.nendo.argosy.ui.util.scrollEdgeFade

private val Tokens = ComponentDefaults.HomeCarousel

/**
 * One section's covers as the row draws them. [rowKey] names the section, so a change of section
 * swaps the row and a change inside one moves it.
 */
data class CarouselRowSnapshot(
    val rowKey: String,
    val items: List<HomeRowItem>,
    val focusedIndex: Int
)

/**
 * How the row's covers are dressed. [repairedCoverPaths] holds a replacement cover path per game id.
 */
data class CarouselCoverStyle(
    val showPlatformBadge: Boolean,
    val useBoxArt: Boolean,
    val newBadgePlacement: NewBadgePlacement,
    val showDownloadedIndicator: Boolean,
    val repairedCoverPaths: Map<Long, String>
)

internal class CarouselCoverActions(
    val onTap: (Int) -> Unit,
    val onLongPress: (Int) -> Unit,
    val onFocus: (Int) -> Unit,
    val onCoverLoadFailed: (Long, String) -> Unit,
    val onCoverLoaded: (Long, Bitmap) -> Unit,
    val onPosterLoaded: (String, Bitmap) -> Unit
)

private data class CoverSizes(val focusedWidth: Dp, val focusedHeight: Dp, val restingWidth: Dp, val gap: Dp)

private val HomeRowItem.coverKey: String
    get() = when (this) {
        is HomeRowItem.Game -> "game-${game.id}"
        is HomeRowItem.Media -> "media-${media.itemId}"
        is HomeRowItem.ViewAll -> "view-all"
        is HomeRowItem.Section -> "section-${section.key.value}"
    }

@Composable
internal fun CarouselCoverRow(
    row: CarouselRowSnapshot,
    travelY: Int,
    geometry: CarouselGeometry,
    active: Boolean,
    style: CarouselCoverStyle,
    downloadIndicatorFor: (HomeRowItem) -> GameDownloadIndicator,
    actions: CarouselCoverActions,
    placeholder: @Composable () -> Unit,
    modifier: Modifier = Modifier
) {
    val boxArt = LocalBoxArtStyle.current
    val focusedHeight = geometry.focusedCoverHeight.dp
    val focusedWidth = focusedHeight * boxArt.aspectRatio
    val sizes = CoverSizes(
        focusedWidth = focusedWidth,
        focusedHeight = focusedHeight,
        restingWidth = focusedWidth * geometry.restingScale,
        gap = geometry.coverGap.dp
    )
    val reserve = Tokens.coverGlowReserveDp.dp
    val tier = LocalMotionTier.current
    val travelPx = with(LocalDensity.current) { Tokens.rowSwapTravelDp.dp.roundToPx() }
    AnimatedContent(
        targetState = row,
        contentKey = { it.rowKey },
        transitionSpec = { Motion.tierContent(tier, rowSwap(travelY, travelPx)) },
        modifier = modifier.fillMaxWidth().height(focusedHeight + reserve * 2),
        label = "carousel-row"
    ) { shown ->
        if (shown.items.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { placeholder() }
        } else {
            CoverStrip(
                row = shown,
                geometry = geometry,
                sizes = sizes,
                reserve = reserve,
                active = active,
                style = style,
                downloadIndicatorFor = downloadIndicatorFor,
                actions = actions,
                tier = tier
            )
        }
    }
}

private fun rowSwap(travelY: Int, travelPx: Int): ContentTransform {
    val outMs = Tokens.rowSwapOutMs
    val inMs = Tokens.rowSwapInMs
    val enter = fadeIn(tween(inMs, delayMillis = outMs, easing = LinearEasing)) +
        slideInVertically(tween(inMs, delayMillis = outMs, easing = Motion.argosyEase)) { travelY * travelPx }
    val exit = fadeOut(tween(outMs, easing = LinearEasing)) +
        slideOutVertically(tween(inMs, easing = Motion.argosyEase)) { -travelY * travelPx }
    return ContentTransform(
        targetContentEnter = enter,
        initialContentExit = exit,
        sizeTransform = SizeTransform(clip = false)
    )
}

@Composable
private fun CoverStrip(
    row: CarouselRowSnapshot,
    geometry: CarouselGeometry,
    sizes: CoverSizes,
    reserve: Dp,
    active: Boolean,
    style: CarouselCoverStyle,
    downloadIndicatorFor: (HomeRowItem) -> GameDownloadIndicator,
    actions: CarouselCoverActions,
    tier: MotionTier
) {
    val focusedIndex = row.focusedIndex.coerceIn(0, row.items.lastIndex)
    val listState = rememberLazyListState(initialFirstVisibleItemIndex = focusedIndex)
    val density = LocalDensity.current
    val pitchPx = with(density) { (sizes.restingWidth + sizes.gap).toPx() }
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    KeepFocusedCoverInSlot(listState, focusedIndex, pitchPx, tier)

    val indicatorFor by rememberUpdatedState(downloadIndicatorFor)
    val currentRow by rememberUpdatedState(row)
    val currentActions by rememberUpdatedState(actions)
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val edge = geometry.edge.dp
        val endPadding = (maxWidth - edge - sizes.restingWidth).coerceAtLeast(0.dp)
        LazyRow(
            state = listState,
            userScrollEnabled = false,
            contentPadding = PaddingValues(start = edge, end = endPadding, top = reserve, bottom = reserve),
            horizontalArrangement = Arrangement.spacedBy(sizes.gap),
            verticalAlignment = Alignment.Bottom,
            modifier = Modifier
                .fillMaxSize()
                .scrollEdgeFade(
                    state = listState,
                    orientation = Orientation.Horizontal,
                    length = maxWidth * Tokens.coverEndFadeRatio,
                    start = false
                )
                .pointerInput(pitchPx, rtl) {
                    var travelled = 0f
                    detectHorizontalDragGestures(
                        onDragStart = { travelled = 0f },
                        onHorizontalDrag = { change, amount ->
                            change.consume()
                            travelled += if (rtl) -amount else amount
                            val steps = carouselDragSteps(travelled, pitchPx)
                            if (steps != 0) {
                                travelled += steps * pitchPx
                                val shown = currentRow
                                val next = (shown.focusedIndex + steps).coerceIn(0, shown.items.lastIndex)
                                currentActions.onFocus(next)
                            }
                        }
                    )
                }
        ) {
            itemsIndexed(row.items, key = { _, item -> item.coverKey }) { index, item ->
                val indicator by remember(item) { derivedStateOf { indicatorFor(item) } }
                CoverSlot(
                    item = item,
                    index = index,
                    focusedIndex = focusedIndex,
                    sizes = sizes,
                    active = active,
                    rtl = rtl,
                    style = style,
                    indicator = indicator,
                    actions = actions
                )
            }
        }
    }
}

@Composable
private fun KeepFocusedCoverInSlot(
    listState: LazyListState,
    focusedIndex: Int,
    pitchPx: Float,
    tier: MotionTier
) {
    LaunchedEffect(listState, focusedIndex, pitchPx, tier) {
        val steps = carouselScrollSteps(listState.firstVisibleItemIndex, focusedIndex)
        if (steps == null || tier == MotionTier.Reduced) {
            listState.scrollToItem(focusedIndex)
            return@LaunchedEffect
        }
        val distance = steps * pitchPx - listState.firstVisibleItemScrollOffset
        if (distance != 0f) {
            listState.animateScrollBy(distance, tween(Tokens.coverMoveMs, easing = Motion.argosyEase))
        }
        listState.scrollToItem(focusedIndex)
    }
}

@Composable
private fun CoverSlot(
    item: HomeRowItem,
    index: Int,
    focusedIndex: Int,
    sizes: CoverSizes,
    active: Boolean,
    rtl: Boolean,
    style: CarouselCoverStyle,
    indicator: GameDownloadIndicator,
    actions: CarouselCoverActions
) {
    val isFocusedCover = index == focusedIndex
    val moveSpec = motionSpec(tween<Float>(Tokens.coverMoveMs, easing = Motion.argosyEase))
    val restingScale = sizes.restingWidth / sizes.focusedWidth
    val scale by animateFloatAsState(
        targetValue = if (isFocusedCover) 1f else restingScale,
        animationSpec = moveSpec,
        label = "carousel-cover-scale"
    )
    val pushTarget = with(LocalDensity.current) {
        carouselNeighbourPush(index, focusedIndex, sizes.focusedWidth.value, sizes.restingWidth.value).dp.toPx()
    }
    val push by animateFloatAsState(
        targetValue = if (rtl) -pushTarget else pushTarget,
        animationSpec = moveSpec,
        label = "carousel-cover-push"
    )
    val alpha = carouselCoverAlpha(index, focusedIndex)
    Box(
        modifier = Modifier
            .size(sizes.restingWidth, sizes.focusedHeight)
            .zIndex(if (isFocusedCover) 1f else 0f)
            .graphicsLayer { translationX = push }
    ) {
        Box(
            modifier = Modifier
                .wrapContentSize(Alignment.BottomStart, unbounded = true)
                .size(sizes.focusedWidth, sizes.focusedHeight)
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                    transformOrigin = TransformOrigin(if (rtl) 1f else 0f, 1f)
                }
        ) {
            Box(Modifier.align(Alignment.BottomStart).wrapContentSize(Alignment.BottomStart, unbounded = true)) {
                Cover(
                    item = item,
                    index = index,
                    isFocusedCover = isFocusedCover,
                    showFocus = isFocusedCover && active,
                    alpha = alpha,
                    sizes = sizes,
                    style = style,
                    indicator = indicator,
                    actions = actions
                )
            }
        }
    }
}

@Composable
private fun Cover(
    item: HomeRowItem,
    index: Int,
    isFocusedCover: Boolean,
    showFocus: Boolean,
    alpha: Float,
    sizes: CoverSizes,
    style: CarouselCoverStyle,
    indicator: GameDownloadIndicator,
    actions: CarouselCoverActions
) {
    val press = Modifier.clickableNoFocus(
        onClick = { actions.onTap(index) },
        onLongClick = { actions.onLongPress(index) }
    )
    when (item) {
        is HomeRowItem.Game -> {
            val boxArt = LocalBoxArtStyle.current
            val coverPath = style.repairedCoverPaths[item.game.id]
            val size = if (boxArt.nativeAspectRatio) {
                val ratio = rememberGameArtAspectRatio(
                    game = item.game,
                    useBoxArt = style.useBoxArt,
                    coverPath = coverPath ?: item.game.coverPath,
                    fallback = boxArt.aspectRatio
                )
                coverSizeWithin(sizes.focusedWidth, sizes.focusedHeight, ratio)
            } else {
                DpSize(sizes.focusedWidth, sizes.focusedHeight)
            }
            val badgeReserve = if (style.newBadgePlacement == NewBadgePlacement.HIDDEN) {
                0.dp
            } else {
                ComponentDefaults.Carousel.newBadgeCornerShiftDp.dp
            }
            GameCardWithNewBadge(
                game = item.game,
                isFocused = showFocus,
                cardWidth = size.width,
                cardHeight = size.height,
                modifier = Modifier
                    .offset(x = -badgeReserve)
                    .navTransitionOrigin(item.game.id, isFocusedCover),
                scalePivotY = 1f,
                downloadIndicator = indicator,
                showPlatformBadge = style.showPlatformBadge,
                coverPathOverride = coverPath,
                onCoverLoadFailed = actions.onCoverLoadFailed,
                onCoverLoaded = actions.onCoverLoaded,
                scaleOverride = 1f,
                alphaOverride = alpha,
                useBoxArt = style.useBoxArt,
                newBadgePlacement = style.newBadgePlacement,
                showDownloadedIndicator = style.showDownloadedIndicator,
                interactionModifier = press
            )
        }
        is HomeRowItem.Media -> {
            val size = coverSizeWithin(sizes.focusedWidth, sizes.focusedHeight, mediaPosterAspectRatio)
            MediaCard(
                media = item.media,
                isFocused = showFocus,
                modifier = Modifier.size(size.width, size.height),
                scalePivotY = 1f,
                scaleOverride = 1f,
                alphaOverride = alpha,
                downloadIndicator = indicator,
                onPosterLoaded = actions.onPosterLoaded,
                interactionModifier = press
            )
        }
        is HomeRowItem.Section -> Unit
        is HomeRowItem.ViewAll -> {
            val shownAlpha by animateFloatAsState(
                targetValue = alpha,
                animationSpec = Motion.focusSpring,
                label = "carousel-view-all-alpha"
            )
            ViewAllCard(
                isFocused = showFocus,
                onClick = { actions.onTap(index) },
                modifier = Modifier
                    .size(sizes.focusedWidth, sizes.focusedHeight)
                    .graphicsLayer { this.alpha = shownAlpha },
                scaleOverride = 1f
            )
        }
    }
}
