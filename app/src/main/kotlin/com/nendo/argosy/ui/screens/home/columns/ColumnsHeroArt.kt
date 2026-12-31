package com.nendo.argosy.ui.screens.home.columns

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector4D
import androidx.compose.animation.core.TwoWayConverter
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.nendo.argosy.data.model.HeroFocus
import com.nendo.argosy.data.model.HeroFocusSpec
import com.nendo.argosy.ui.common.LocalImageCacheManager
import com.nendo.argosy.ui.common.alwaysCrossfade
import com.nendo.argosy.ui.common.rememberFileImageModel
import com.nendo.argosy.ui.common.stackedScreenshotBackdrop
import com.nendo.argosy.ui.screens.home.HomeRowItem
import com.nendo.argosy.ui.screens.home.rememberHomeColumnArt
import com.nendo.argosy.ui.theme.Motion
import com.nendo.argosy.ui.theme.generated.ComponentDefaults
import com.nendo.argosy.ui.theme.reducedMotion
import kotlin.math.roundToInt

private val Tokens = ComponentDefaults.HomeColumns

internal fun columnsHeroFocusSpec(geometry: ColumnsGeometry, height: Float): HeroFocusSpec {
    val tall = height.coerceAtLeast(1f)
    return HeroFocusSpec(
        narrowAspect = geometry.columnWidth / tall,
        wideAspect = geometry.focusedWidth / tall,
        maxZoom = Tokens.heroMaxZoom,
        analysisSize = Tokens.heroAnalysisSizePx
    )
}

internal data class ColumnHeroArt(
    val path: String?,
    val isScreenshot: Boolean,
    val isTitleCard: Boolean = false,
    val focusX: Float? = null
)

@Composable
internal fun rememberColumnHeroArt(item: HomeRowItem): ColumnHeroArt = when (item) {
    is HomeRowItem.Game -> rememberHomeColumnArt(item.game)?.let {
        ColumnHeroArt(it.path, it.isScreenshot, it.isTitleCard, it.focusX)
    }
    is HomeRowItem.Media -> ColumnHeroArt(item.media.backdropUrl ?: item.media.posterUrl, isScreenshot = false)
    is HomeRowItem.ViewAll, is HomeRowItem.Section -> null
} ?: ColumnHeroArt(path = null, isScreenshot = false)

@Composable
internal fun ColumnsHeroArt(
    art: ColumnHeroArt,
    spec: HeroFocusSpec,
    requestSizePx: Int,
    widthProgress: () -> Float,
    open: () -> Float,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val model = rememberFileImageModel(art.path) ?: return
    val sizePx = requestSizePx.coerceIn(1, Tokens.heroRequestMaxPx)
    val transition = alwaysCrossfade(Tokens.heroCrossfadeMs)
    val request = remember(context, model, art.isScreenshot, sizePx, transition) {
        ImageRequest.Builder(context)
            .data(model)
            .size(sizePx, sizePx)
            .transitionFactory(transition)
            .apply { if (art.isScreenshot) stackedScreenshotBackdrop() }
            .build()
    }
    val focus = rememberHeroFocus(art.path, spec)
    val progress by rememberUpdatedState(widthProgress)
    val opened by rememberUpdatedState(open)
    val alignment = remember(spec, focus, art.focusX) {
        HeroWindowAlignment(spec, focus, art.focusX, { progress() }, { opened() })
    }
    AsyncImage(
        model = request,
        contentDescription = null,
        contentScale = ContentScale.Crop,
        alignment = alignment,
        modifier = modifier.fillMaxSize()
    )
}

private class HeroWindowAlignment(
    private val spec: HeroFocusSpec,
    private val focus: State<HeroFocus>,
    private val pickedX: Float?,
    private val widthProgress: () -> Float,
    private val open: () -> Float
) : Alignment {
    override fun align(size: IntSize, space: IntSize, layoutDirection: LayoutDirection): IntOffset {
        val framed = focus.value
        val framedLeft = pickedX?.let {
            placedArtLeft(size.width.toFloat(), size.height.toFloat(), space.width.toFloat(), spec.wideAspect, it)
        } ?: heroArtLeft(
            imageWidth = size.width.toFloat(),
            imageHeight = size.height.toFloat(),
            boxWidth = space.width.toFloat(),
            narrowAspect = spec.narrowAspect,
            wideAspect = spec.wideAspect,
            narrowBias = framed.narrowX,
            wideBias = framed.wideX,
            widthProgress = widthProgress()
        )
        val left = heroArtLeftOpening(framedLeft, size.width.toFloat(), space.width.toFloat(), open())
        return IntOffset(left.roundToInt(), (space.height - size.height) / 2)
    }
}

private val HeroFocusConverter = TwoWayConverter<HeroFocus, AnimationVector4D>(
    convertToVector = { AnimationVector4D(it.narrowX, it.wideX, it.y, it.zoom) },
    convertFromVector = { HeroFocus(narrowX = it.v1, wideX = it.v2, y = it.v3, zoom = it.v4) }
)

@Composable
private fun rememberHeroFocus(path: String?, spec: HeroFocusSpec): State<HeroFocus> {
    val store = LocalImageCacheManager.current?.heroFocus
    val local = path?.takeIf { it.startsWith("/") }
    val reduced = reducedMotion()
    val focus = remember(store, local, spec) {
        Animatable(local?.let { store?.peek(it, spec) } ?: HeroFocus.CENTERED, HeroFocusConverter)
    }
    LaunchedEffect(focus) {
        if (store == null || local == null) return@LaunchedEffect
        val target = store.resolve(local, spec)
        if (target == focus.value) return@LaunchedEffect
        if (reduced) {
            focus.snapTo(target)
        } else {
            focus.animateTo(target, tween(Tokens.moveMs, easing = Motion.argosyEase))
        }
    }
    return focus.asState()
}
