package com.nendo.argosy.ui.screens.settings.components

import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import com.nendo.argosy.ui.theme.LocalSurfaceMaterials
import com.nendo.argosy.ui.theme.LocalUiScale
import com.nendo.argosy.ui.theme.ResolvedSurfaceMaterial
import com.nendo.argosy.ui.theme.generated.ComponentDefaults

@Stable
internal class StickyHeaderMask(private val pinned: () -> Boolean, val fadePx: Float) {
    var listTop by mutableFloatStateOf(0f)
    var headerHeight by mutableFloatStateOf(0f)
    val active: Boolean get() = pinned()
}

@Composable
internal fun rememberStickyHeaderMask(listState: LazyListState, headerListIndices: Set<Int>): StickyHeaderMask? {
    if (LocalSurfaceMaterials.current.material == ResolvedSurfaceMaterial.SOLID) return null
    if (headerListIndices.isEmpty()) return null
    val headers by rememberUpdatedState(headerListIndices)
    val fadePx = with(LocalDensity.current) {
        (ComponentDefaults.SurfaceMaterial.headerFadeDp * LocalUiScale.current.scale).dp.toPx()
    }
    val pinned = remember(listState) {
        derivedStateOf {
            stickyHeaderPinned(listState.firstVisibleItemIndex, listState.firstVisibleItemScrollOffset, headers)
        }
    }
    return remember(pinned, fadePx) { StickyHeaderMask({ pinned.value }, fadePx) }
}

internal fun stickyHeaderPinned(firstVisibleIndex: Int, firstVisibleOffset: Int, headerListIndices: Set<Int>): Boolean {
    val scrolled = firstVisibleIndex > 0 || firstVisibleOffset > 0
    return scrolled && headerListIndices.any { it <= firstVisibleIndex }
}

internal fun Modifier.stickyHeaderMaskViewport(mask: StickyHeaderMask?): Modifier =
    if (mask == null) this else onGloballyPositioned { mask.listTop = it.positionInRoot().y }

internal fun Modifier.stickyHeaderMaskHeader(mask: StickyHeaderMask?): Modifier =
    if (mask == null) this else onSizeChanged { mask.headerHeight = it.height.toFloat() }

@Composable
internal fun Modifier.stickyHeaderMaskRow(mask: StickyHeaderMask?): Modifier {
    if (mask == null) return this
    var rowTop by remember { mutableFloatStateOf(0f) }
    return onGloballyPositioned { rowTop = it.positionInRoot().y }
        .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
        .drawWithContent {
            drawContent()
            if (!mask.active) return@drawWithContent
            val cut = mask.listTop + mask.headerHeight - rowTop
            if (cut <= 0f) return@drawWithContent
            val end = cut + mask.fadePx
            drawRect(
                brush = Brush.verticalGradient(
                    0f to Color.Transparent,
                    (cut / end) to Color.Transparent,
                    1f to Color.Black,
                    startY = 0f,
                    endY = end
                ),
                topLeft = Offset.Zero,
                size = Size(size.width, end.coerceAtMost(size.height)),
                blendMode = BlendMode.DstIn
            )
        }
}
