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
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import com.nendo.argosy.ui.theme.generated.ComponentDefaults

@Stable
internal class StickyHeaderMask(private val pinnedIndex: () -> Int?, val fadePx: Float) {
    var headerHeight by mutableFloatStateOf(0f)
    val pinnedHeaderListIndex: Int? get() = pinnedIndex()
}

@Composable
internal fun rememberStickyHeaderMask(listState: LazyListState, headerListIndices: Set<Int>): StickyHeaderMask? {
    if (headerListIndices.isEmpty()) return null
    val headers by rememberUpdatedState(headerListIndices)
    val fadePx = with(LocalDensity.current) {
        ComponentDefaults.SettingsFrame.pinnedHeaderFadeDp.dp.toPx()
    }
    val pinned = remember(listState) {
        derivedStateOf {
            val covered = listState.layoutInfo.visibleItemsInfo
                .filter { it.index in headers }
                .lastOrNull { headerCovered(it.offset, it.size) }
                ?.index
            pinnedHeaderListIndex(
                firstVisibleIndex = maxOf(listState.firstVisibleItemIndex, covered ?: 0),
                firstVisibleOffset = listState.firstVisibleItemScrollOffset,
                headerListIndices = headers
            )
        }
    }
    return remember(pinned, fadePx) { StickyHeaderMask({ pinned.value }, fadePx) }
}

internal fun headerCovered(offset: Int, size: Int): Boolean = offset * 2 <= size

internal fun stickyHeaderPinned(firstVisibleIndex: Int, firstVisibleOffset: Int, headerListIndices: Set<Int>): Boolean {
    val scrolled = firstVisibleIndex > 0 || firstVisibleOffset > 0
    return scrolled && headerListIndices.any { it <= firstVisibleIndex }
}

internal fun pinnedHeaderListIndex(firstVisibleIndex: Int, firstVisibleOffset: Int, headerListIndices: Set<Int>): Int? =
    if (stickyHeaderPinned(firstVisibleIndex, firstVisibleOffset, headerListIndices)) {
        headerListIndices.filter { it <= firstVisibleIndex }.maxOrNull()
    } else {
        null
    }

internal fun Modifier.stickyHeaderMaskHeader(mask: StickyHeaderMask): Modifier =
    onSizeChanged { mask.headerHeight = it.height.toFloat() }

internal fun Modifier.stickyHeaderMaskList(mask: StickyHeaderMask?): Modifier {
    if (mask == null) return this
    return graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
        .drawWithContent {
            drawContent()
            val cut = mask.headerHeight
            if (mask.pinnedHeaderListIndex == null || cut <= 0f) return@drawWithContent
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
