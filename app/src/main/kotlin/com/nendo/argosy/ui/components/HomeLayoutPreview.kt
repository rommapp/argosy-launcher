package com.nendo.argosy.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.nendo.argosy.data.preferences.GridDensity
import com.nendo.argosy.domain.model.CarouselConfig
import com.nendo.argosy.domain.model.CarouselDataLevel
import com.nendo.argosy.domain.model.HomeLayoutKind
import com.nendo.argosy.domain.model.HomeLayoutSettings
import com.nendo.argosy.ui.screens.home.carousel.CarouselGeometry
import com.nendo.argosy.ui.screens.home.carousel.carouselCoverAlpha
import com.nendo.argosy.ui.screens.home.carousel.carouselCoverLeft
import com.nendo.argosy.ui.screens.home.carousel.carouselGeometry
import com.nendo.argosy.ui.theme.Dimens
import com.nendo.argosy.ui.theme.LocalArgosyTheme
import com.nendo.argosy.ui.theme.LocalBoxArtStyle
import com.nendo.argosy.ui.theme.Motion
import com.nendo.argosy.ui.theme.generated.ComponentDefaults
import com.nendo.argosy.ui.theme.gripReserveBottomInset
import com.nendo.argosy.ui.theme.reducedMotion
import kotlinx.coroutines.delay

private const val PREVIEW_CAROUSEL_ITEMS = 8

/**
 * Resolved schematic geometry. Every value is the live home screen's own value multiplied by
 * [scale], so the preview is the real screen shrunk rather than a second set of proportions.
 */
@Immutable
internal data class HomeLayoutPreviewMetrics(
    val scale: Float,
    val coverAspectRatio: Float,
    val coverCornerRadius: Dp,
    val gap: Dp,
    val barHeight: Dp,
    val titleHeight: Dp,
    val surface: Color,
    val block: Color,
    val focus: Color,
    val text: Color
)

/**
 * Schematic of the home screen a [HomeLayoutSettings] produces, in a frame shaped like the
 * device's screen, with proportions from the live renderer's geometry helpers. It reads no
 * library data. [animate] false freezes each layout on its first frame.
 */
@Composable
fun HomeLayoutPreview(
    settings: HomeLayoutSettings,
    modifier: Modifier = Modifier,
    animate: Boolean = true,
    gridDensity: GridDensity = ComponentDefaults.Launcher.gridDensity
) {
    val configuration = LocalConfiguration.current
    val screenWidthDp = configuration.screenWidthDp
    val screenHeightDp = configuration.screenHeightDp - gripReserveBottomInset().value
    val theme = LocalArgosyTheme.current
    val boxArt = LocalBoxArtStyle.current
    val frameShape = RoundedCornerShape(Dimens.radiusContainer)
    val moving = animate && !reducedMotion()

    BoxWithConstraints(
        modifier = modifier
            .aspectRatio(screenWidthDp.toFloat() / screenHeightDp)
            .clip(frameShape)
            .background(theme.surfaceBase)
            .border(Dimens.borderThin, theme.hairlineHigh, frameShape)
            .clipToBounds()
    ) {
        val scale = maxWidth / screenWidthDp.dp
        val preview = HomeLayoutPreviewMetrics(
            scale = scale,
            coverAspectRatio = boxArt.aspectRatio,
            coverCornerRadius = boxArt.cornerRadiusDp * scale,
            gap = Dimens.spacingSm * scale,
            barHeight = lineHeightDp(MaterialTheme.typography.labelSmall) * scale,
            titleHeight = lineHeightDp(MaterialTheme.typography.headlineMedium) * scale,
            surface = theme.surfaceBase,
            block = theme.textSecondary.copy(alpha = ComponentDefaults.HomeLayoutPreview.restingBlockAlpha),
            focus = theme.accent,
            text = theme.textFaint
        )
        val edge = Dimens.spacingLg * scale
        val headerHeight = Dimens.headerHeight * scale

        PreviewHeader(
            preview = preview,
            headerHeight = headerHeight,
            edge = edge,
            modifier = Modifier.align(Alignment.TopCenter)
        )

        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = headerHeight)
        ) {
            when (settings.selected) {
                HomeLayoutKind.COLUMNS -> ColumnsSchematic(
                    preview = preview,
                    slots = com.nendo.argosy.ui.screens.home.homeColumnsSlotCount(
                        configuration.screenWidthDp.toFloat(),
                        configuration.screenHeightDp.toFloat(),
                        settings.columns.columnCount
                    ),
                    showInfoBand = settings.columns.showInfoBand,
                    edge = edge,
                    animate = moving,
                    modifier = Modifier.fillMaxSize().padding(vertical = preview.gap)
                )
                HomeLayoutKind.CAROUSEL -> CarouselSchematic(
                    config = settings.carousel,
                    preview = preview,
                    screenWidth = screenWidthDp.toFloat(),
                    screenHeight = screenHeightDp.toFloat(),
                    headerHeight = headerHeight,
                    animate = moving,
                    modifier = Modifier.fillMaxSize()
                )
                HomeLayoutKind.AUTO_GRID -> AutoGridSchematic(
                    config = settings.autoGrid,
                    preview = preview,
                    gridDensity = gridDensity,
                    animate = moving,
                    modifier = Modifier.padding(horizontal = edge)
                )
                HomeLayoutKind.CUSTOM_GRID -> CustomGridSchematic(
                    config = settings.customGrid,
                    preview = preview,
                    animate = moving,
                    modifier = Modifier.padding(horizontal = edge, vertical = preview.gap)
                )
            }
        }
    }
}

@Composable
private fun PreviewHeader(
    preview: HomeLayoutPreviewMetrics,
    headerHeight: Dp,
    edge: Dp,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(headerHeight)
            .padding(horizontal = edge),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        PreviewBar(
            height = preview.barHeight,
            color = preview.text,
            widthFraction = ComponentDefaults.HomeLayoutPreview.headerBarWidthRatio,
            modifier = Modifier.weight(1f)
        )
        PreviewBar(
            height = preview.barHeight,
            color = preview.text,
            widthFraction = ComponentDefaults.HomeLayoutPreview.subtitleBarWidthRatio,
            alignment = Alignment.CenterEnd,
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
private fun PreviewBar(
    height: Dp,
    color: Color,
    widthFraction: Float,
    modifier: Modifier = Modifier,
    alignment: Alignment = Alignment.CenterStart
) {
    Box(
        modifier = modifier,
        contentAlignment = alignment
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth(widthFraction)
                .height(height)
                .clip(RoundedCornerShape(Dimens.radiusPill))
                .background(color)
        )
    }
}

@Composable
private fun CarouselSchematic(
    config: CarouselConfig,
    preview: HomeLayoutPreviewMetrics,
    screenWidth: Float,
    screenHeight: Float,
    headerHeight: Dp,
    animate: Boolean,
    modifier: Modifier = Modifier
) {
    val geometry = remember(screenWidth, screenHeight) {
        carouselGeometry(width = screenWidth, height = screenHeight, bottomInset = 0f, showsData = true)
    }
    var focusedIndex by remember { mutableIntStateOf(0) }
    LaunchedEffect(animate) {
        if (!animate) return@LaunchedEffect
        while (true) {
            delay(ComponentDefaults.HomeLayoutPreview.stepDwellMs.toLong())
            focusedIndex = (focusedIndex + 1).mod(PREVIEW_CAROUSEL_ITEMS)
        }
    }
    val scale = preview.scale
    Box(modifier = modifier.clipToBounds()) {
        repeat(PREVIEW_CAROUSEL_ITEMS) { index ->
            PreviewCarouselCover(
                index = index,
                focusedIndex = focusedIndex,
                geometry = geometry,
                headerHeight = headerHeight,
                showBadge = config.showPlatformBadge,
                preview = preview
            )
        }
        Column(
            modifier = Modifier
                .offset(x = geometry.dataLeft.dp * scale, y = geometry.dataTop.dp * scale - headerHeight)
                .width(geometry.dataWidth.dp * scale),
            verticalArrangement = Arrangement.spacedBy(Dimens.spacingXs * scale)
        ) {
            PreviewBar(
                height = preview.barHeight,
                color = preview.text,
                widthFraction = ComponentDefaults.HomeLayoutPreview.subtitleBarWidthRatio,
                modifier = Modifier.fillMaxWidth()
            )
            PreviewBar(
                height = preview.titleHeight,
                color = preview.text,
                widthFraction = ComponentDefaults.HomeLayoutPreview.titleBarWidthRatio,
                modifier = Modifier.fillMaxWidth()
            )
            PreviewBar(
                height = preview.barHeight,
                color = preview.focus,
                widthFraction = ComponentDefaults.HomeLayoutPreview.badgeWidthRatio,
                modifier = Modifier.fillMaxWidth()
            )
            if (config.dataLevel == CarouselDataLevel.RATINGS_AND_PLAY) {
                PreviewBar(
                    height = preview.barHeight,
                    color = preview.text,
                    widthFraction = ComponentDefaults.HomeLayoutPreview.footerBarWidthRatio,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}

@Composable
private fun PreviewCarouselCover(
    index: Int,
    focusedIndex: Int,
    geometry: CarouselGeometry,
    headerHeight: Dp,
    showBadge: Boolean,
    preview: HomeLayoutPreviewMetrics
) {
    val isFocused = index == focusedIndex
    val move = androidx.compose.animation.core.tween<Float>(Motion.durationPage, easing = Motion.argosyEase)
    val focusedWidth = geometry.focusedCoverHeight * preview.coverAspectRatio
    val left by animateFloatAsState(
        targetValue = carouselCoverLeft(
            index = index,
            focusedIndex = focusedIndex,
            edge = geometry.edge,
            focusedWidth = focusedWidth,
            restingWidth = focusedWidth * geometry.restingScale,
            gap = geometry.coverGap
        ),
        animationSpec = move,
        label = "home-layout-preview-cover-left"
    )
    val height by animateFloatAsState(
        targetValue = if (isFocused) geometry.focusedCoverHeight else geometry.restingCoverHeight,
        animationSpec = move,
        label = "home-layout-preview-cover-height"
    )
    val alpha by animateFloatAsState(
        targetValue = carouselCoverAlpha(index, focusedIndex),
        animationSpec = move,
        label = "home-layout-preview-cover-alpha"
    )
    val scale = preview.scale
    val shape = RoundedCornerShape(preview.coverCornerRadius)
    Box(
        modifier = Modifier
            .offset(x = left.dp * scale, y = (geometry.coverFloor - height).dp * scale - headerHeight)
            .size(width = (height * preview.coverAspectRatio).dp * scale, height = height.dp * scale)
            .graphicsLayer { this.alpha = alpha }
            .clip(shape)
            .background(if (isFocused) preview.focus else preview.block),
        contentAlignment = Alignment.TopStart
    ) {
        if (showBadge) {
            Box(
                modifier = Modifier
                    .padding(preview.gap)
                    .fillMaxWidth(ComponentDefaults.HomeLayoutPreview.badgeWidthRatio)
                    .height(preview.barHeight)
                    .clip(RoundedCornerShape(Dimens.radiusPill))
                    .background(preview.surface)
            )
        }
    }
}

@Composable
private fun ColumnsSchematic(
    preview: HomeLayoutPreviewMetrics,
    slots: Int,
    showInfoBand: Boolean,
    edge: Dp,
    animate: Boolean,
    modifier: Modifier = Modifier
) {
    var position by remember { mutableIntStateOf(0) }
    LaunchedEffect(animate) {
        if (!animate) return@LaunchedEffect
        while (true) {
            delay(ComponentDefaults.HomeLayoutPreview.stepDwellMs.toLong())
            position += 1
        }
    }
    val animated by animateFloatAsState(
        targetValue = position.toFloat(),
        animationSpec = androidx.compose.animation.core.tween(Motion.durationPage, easing = Motion.argosyEase),
        label = "home-layout-preview-columns"
    )
    val shape = RoundedCornerShape(preview.coverCornerRadius)
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(preview.gap)) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .weight(ComponentDefaults.HomeColumns.stripWeightRatio)
                .clipToBounds()
        ) {
            val geometry = com.nendo.argosy.ui.screens.home.homeColumnsGeometry(maxWidth.value, slots, preview.gap.value)
            val density = LocalDensity.current
            val half = slots / 2 + 1
            for (k in kotlin.math.floor(animated).toInt() - half..kotlin.math.ceil(animated).toInt() + half) {
                val focused = k == position
                val x = with(density) { geometry.startOf(k - animated).dp.roundToPx() }
                Box(
                    modifier = Modifier
                        .offset { androidx.compose.ui.unit.IntOffset(x, 0) }
                        .size(geometry.widthAt(k - animated).dp, maxHeight)
                        .graphicsLayer {
                            alpha = if (focused) 1f else 1f - ComponentDefaults.HomeColumns.unfocusedDimAlpha
                        }
                        .clip(shape)
                        .background(if (focused) preview.focus else preview.block)
                        .then(
                            if (focused) {
                                Modifier.border(ComponentDefaults.HomeColumns.ringWidthDp.dp * preview.scale, preview.text, shape)
                            } else {
                                Modifier
                            }
                        )
                )
            }
        }
        if (!showInfoBand) return@Column
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .weight(ComponentDefaults.HomeColumns.bandWeightRatio)
                .padding(horizontal = edge),
            horizontalArrangement = Arrangement.spacedBy(preview.gap)
        ) {
            Column(
                modifier = Modifier.weight(ComponentDefaults.HomeColumns.bandTitleWeightRatio),
                verticalArrangement = Arrangement.spacedBy(Dimens.spacingXs * preview.scale)
            ) {
                PreviewBar(
                    height = preview.titleHeight,
                    color = preview.text,
                    widthFraction = ComponentDefaults.HomeLayoutPreview.titleBarWidthRatio,
                    modifier = Modifier.fillMaxWidth()
                )
                PreviewBar(
                    height = preview.barHeight,
                    color = preview.text,
                    widthFraction = ComponentDefaults.HomeLayoutPreview.subtitleBarWidthRatio,
                    modifier = Modifier.fillMaxWidth()
                )
            }
            Column(
                modifier = Modifier.weight(1f - ComponentDefaults.HomeColumns.bandTitleWeightRatio),
                verticalArrangement = Arrangement.spacedBy(Dimens.spacingXs * preview.scale)
            ) {
                PreviewBar(
                    height = preview.barHeight,
                    color = preview.text,
                    widthFraction = ComponentDefaults.HomeLayoutPreview.footerBarWidthRatio,
                    modifier = Modifier.fillMaxWidth()
                )
                PreviewBar(
                    height = preview.barHeight,
                    color = preview.focus,
                    widthFraction = ComponentDefaults.HomeLayoutPreview.badgeWidthRatio,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}

@Composable
private fun lineHeightDp(style: TextStyle): Dp {
    val lineHeight = style.lineHeight
    return if (lineHeight.isSp) {
        with(LocalDensity.current) { lineHeight.toDp() }
    } else {
        Dimens.spacingMd
    }
}
