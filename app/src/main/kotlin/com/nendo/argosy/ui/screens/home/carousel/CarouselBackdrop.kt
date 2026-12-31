package com.nendo.argosy.ui.screens.home.carousel

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideIn
import androidx.compose.animation.slideOut
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import com.nendo.argosy.ui.theme.blur
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp
import androidx.compose.ui.util.lerp
import coil.compose.AsyncImage
import coil.request.CachePolicy
import coil.request.ImageRequest
import com.nendo.argosy.ui.common.alwaysCrossfade
import com.nendo.argosy.ui.common.rememberFileImageModel
import com.nendo.argosy.ui.common.stackedScreenshotBackdrop
import com.nendo.argosy.ui.theme.LocalArgosyTheme
import com.nendo.argosy.ui.theme.LocalBoxArtStyle
import com.nendo.argosy.ui.theme.LocalMotionTier
import com.nendo.argosy.ui.theme.Motion
import com.nendo.argosy.ui.theme.generated.ComponentDefaults
import com.nendo.argosy.ui.theme.loopingFloat

private val Tokens = ComponentDefaults.HomeCarousel

private const val ART_REQUEST_WIDTH_PX = 640
private const val ART_REQUEST_HEIGHT_PX = 360

/**
 * The picture behind the carousel. [liveFrameKey] names a running game's latest frame, which is
 * never read from or written to the disk cache.
 */
data class CarouselArt(
    val path: String,
    val isScreenshot: Boolean = false,
    val liveFrameKey: String? = null
)

/**
 * The player's background settings as the art is drawn: [blur] over the picture, [saturation] and
 * [opacity] each from 0 to 1.
 */
data class CarouselArtLook(
    val blur: Dp = 0.dp,
    val saturation: Float = 1f,
    val opacity: Float = 1f
) {
    /**
     * This look [settle] of the way to the plain picture.
     */
    fun settled(settle: Float): CarouselArtLook = CarouselArtLook(
        blur = lerp(blur, PLAIN.blur, settle),
        saturation = lerp(saturation, PLAIN.saturation, settle),
        opacity = lerp(opacity, PLAIN.opacity, settle)
    )

    companion object {
        val PLAIN = CarouselArtLook()
    }
}

internal fun carouselArtScale(drift: Float, settle: Float): Float {
    val overscan = 1f + Tokens.artOverscanRatio * 2f
    val zoom = lerp(Tokens.artDriftScaleFrom, Tokens.artDriftScaleTo, drift)
    return lerp(overscan * zoom, 1f, settle)
}

internal fun carouselArtShift(drift: Float, settle: Float): Float = -drift * (1f - settle)

@Composable
internal fun CarouselBackdrop(
    art: CarouselArt?,
    look: CarouselArtLook,
    travel: CarouselTravel,
    settle: () -> Float,
    modifier: Modifier = Modifier
) {
    val tier = LocalMotionTier.current
    val density = LocalDensity.current
    val heading = if (travel.x == 0 && travel.y == 0) CarouselTravel(y = 1) else travel
    val shift = with(density) {
        IntOffset(
            x = heading.x * Tokens.artTravelXDp.dp.roundToPx(),
            y = heading.y * Tokens.artTravelYDp.dp.roundToPx()
        )
    }
    val drift = rememberInfiniteTransition(label = "carousel-art-drift").loopingFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(Tokens.artDriftMs, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "carousel-art-drift"
    )
    AnimatedContent(
        targetState = art,
        transitionSpec = { Motion.tierContent(tier, artSwap(shift)) },
        modifier = modifier,
        label = "carousel-art"
    ) { shown ->
        if (shown != null) {
            ArtImage(art = shown, chosenLook = look, drift = drift, settle = settle)
        } else {
            Box(Modifier.fillMaxSize())
        }
    }
}

private fun artSwap(shift: IntOffset): ContentTransform = ContentTransform(
    targetContentEnter = fadeIn(tween(Tokens.artFadeMs, easing = LinearEasing)) +
        slideIn(tween(Tokens.artSlideMs, easing = Motion.argosyEase)) { shift },
    initialContentExit = fadeOut(tween(Tokens.artFadeMs, easing = LinearEasing)) +
        slideOut(tween(Tokens.artSlideMs, easing = Motion.argosyEase)) { IntOffset(-shift.x, -shift.y) },
    sizeTransform = SizeTransform(clip = false)
)

@Composable
private fun ArtImage(art: CarouselArt, chosenLook: CarouselArtLook, drift: State<Float>, settle: () -> Float) {
    val look = if (chosenLook == CarouselArtLook.PLAIN) chosenLook else chosenLook.settled(settle())
    val context = LocalContext.current
    val model = rememberFileImageModel(art.path)
    val crossfade = alwaysCrossfade(Tokens.artFadeMs)
    val request = remember(context, model, art, crossfade) {
        ImageRequest.Builder(context)
            .data(model)
            .size(ART_REQUEST_WIDTH_PX, ART_REQUEST_HEIGHT_PX)
            .transitionFactory(crossfade)
            .apply { if (art.isScreenshot) stackedScreenshotBackdrop() }
            .apply {
                art.liveFrameKey?.let { key ->
                    memoryCacheKey(key)
                    diskCachePolicy(CachePolicy.DISABLED)
                }
            }
            .build()
    }
    val saturation = remember(look.saturation) {
        ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(look.saturation) })
    }
    val driftX = Tokens.artDriftXDp.dp
    val driftY = Tokens.artDriftYDp.dp
    AsyncImage(
        model = request,
        contentDescription = null,
        contentScale = ContentScale.Crop,
        colorFilter = saturation,
        modifier = Modifier
            .fillMaxSize()
            .graphicsLayer {
                val scale = carouselArtScale(drift.value, settle())
                val shift = carouselArtShift(drift.value, settle())
                scaleX = scale
                scaleY = scale
                translationX = shift * driftX.toPx()
                translationY = shift * driftY.toPx()
                alpha = look.opacity
            }
            .then(if (look.blur > 0.dp) Modifier.blur(look.blur) else Modifier)
    )
}

@Composable
internal fun CarouselScrim(
    showsData: Boolean,
    shown: () -> Float,
    modifier: Modifier = Modifier
) {
    val base = LocalArgosyTheme.current.surfaceBase
    val coverAspect = LocalBoxArtStyle.current.aspectRatio
    Box(
        modifier = modifier
            .graphicsLayer { alpha = shown() }
            .drawBehind {
                if (!showsData) {
                    drawControlScrim(base)
                    return@drawBehind
                }
                drawDataScrim(base, sideReach(size.width.toDp().value, size.height.toDp().value, coverAspect))
            }
    )
}

private fun sideReach(width: Float, height: Float, coverAspect: Float): Float {
    if (width <= 0f || !homeTitleComesFirst(width, height)) return 1f
    val geometry = carouselGeometry(width, height, bottomInset = 0f, showsData = true, coverAspect = coverAspect)
    return ((1f - geometry.dataLeft / width) / Tokens.dataWidthRatio).coerceAtLeast(1f)
}

private fun DrawScope.drawControlScrim(base: Color) {
    drawRect(
        Brush.verticalGradient(
            listOf(
                base.copy(alpha = Tokens.controlScrimTopAlpha),
                base.copy(alpha = Tokens.controlScrimBottomAlpha)
            )
        )
    )
}

private fun DrawScope.drawDataScrim(base: Color, sideReach: Float) {
    val dataOnRight = layoutDirection == LayoutDirection.Ltr
    val sideStops = Tokens.scrimSideStops.map { (it * sideReach).coerceAtMost(1f) }
    drawVignette(base, dataOnRight)
    drawRect(Brush.verticalGradient(*scrimRamp(Tokens.scrimTopStops, Tokens.scrimTopAlphas, base, fromEnd = false)))
    drawRect(
        Brush.horizontalGradient(
            *scrimRamp(sideStops, Tokens.scrimSideAlphas, base, fromEnd = dataOnRight)
        )
    )
    drawRect(
        Brush.verticalGradient(*scrimRamp(Tokens.scrimBottomStops, Tokens.scrimBottomAlphas, base, fromEnd = true))
    )
}

private fun DrawScope.drawVignette(base: Color, dataOnRight: Boolean) {
    val centerRatio = Tokens.scrimVignetteCenterXRatio
    val center = Offset(
        x = size.width * if (dataOnRight) centerRatio else 1f - centerRatio,
        y = size.height * Tokens.scrimVignetteCenterYRatio
    )
    val radiusX = size.width * Tokens.scrimVignetteWidthRatio
    val radiusY = size.height * Tokens.scrimVignetteHeightRatio
    if (radiusX <= 0f || radiusY <= 0f) return
    val brush = Brush.radialGradient(
        *scrimRamp(Tokens.scrimVignetteStops, Tokens.scrimVignetteAlphas, base, fromEnd = false),
        center = center,
        radius = radiusY
    )
    scale(scaleX = radiusX / radiusY, scaleY = 1f, pivot = center) {
        drawRect(
            brush = brush,
            topLeft = Offset(-size.width, -size.height),
            size = Size(size.width * 3f, size.height * 3f)
        )
    }
}

internal fun scrimRamp(
    stops: List<Float>,
    alphas: List<Float>,
    base: Color,
    fromEnd: Boolean
): Array<Pair<Float, Color>> {
    val pairs = stops.zip(alphas) { stop, alpha -> stop to base.copy(alpha = alpha) }
    val ordered = if (fromEnd) pairs.map { (stop, color) -> 1f - stop to color }.reversed() else pairs
    return ordered.toTypedArray()
}
