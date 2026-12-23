package com.nendo.argosy.ui.util

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.ScrollableState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.nendo.argosy.ui.theme.generated.ComponentDefaults
import com.nendo.argosy.ui.theme.generated.MotionTokens

internal data class EdgeFadeAmounts(val leading: Float, val trailing: Float)

internal fun edgeFadeTargets(
    canScrollBackward: Boolean,
    canScrollForward: Boolean,
    start: Boolean,
    end: Boolean
): EdgeFadeAmounts = EdgeFadeAmounts(
    leading = if (start && canScrollBackward) 1f else 0f,
    trailing = if (end && canScrollForward) 1f else 0f
)

internal fun edgeFadeLengthPx(lengthPx: Float, extentPx: Float): Float =
    lengthPx.coerceAtMost(extentPx / 2f).coerceAtLeast(0f)

/**
 * Fades a scroll area out at each edge that still has content past it and leaves the other edge
 * sharp. [state] is the scroll state of the lazy column, row or grid, or of a plain scrolling
 * container. [start] and [end] switch an edge off for a host that covers it with something else.
 * A horizontal fade follows the layout direction.
 */
fun Modifier.scrollEdgeFade(
    state: ScrollableState,
    orientation: Orientation = Orientation.Vertical,
    length: Dp = ComponentDefaults.ScrollEdgeFade.lengthDp.dp,
    start: Boolean = true,
    end: Boolean = true
): Modifier = composed {
    val targets = edgeFadeTargets(state.canScrollBackward, state.canScrollForward, start, end)
    val leading by animateFloatAsState(
        targetValue = targets.leading,
        animationSpec = tween(MotionTokens.Tween.microMs),
        label = "edge-fade-leading"
    )
    val trailing by animateFloatAsState(
        targetValue = targets.trailing,
        animationSpec = tween(MotionTokens.Tween.microMs),
        label = "edge-fade-trailing"
    )
    graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
        .drawWithContent {
            drawContent()
            if (orientation == Orientation.Vertical) {
                val fadePx = edgeFadeLengthPx(length.toPx(), size.height)
                drawVerticalEdge(leading, fadePx, top = true)
                drawVerticalEdge(trailing, fadePx, top = false)
            } else {
                val fadePx = edgeFadeLengthPx(length.toPx(), size.width)
                val ltr = layoutDirection == LayoutDirection.Ltr
                drawHorizontalEdge(if (ltr) leading else trailing, fadePx, left = true)
                drawHorizontalEdge(if (ltr) trailing else leading, fadePx, left = false)
            }
        }
}

/**
 * Fades both horizontal ends of a strip that loops, where there is always content past each edge.
 * Each fade is [fraction] of the width.
 */
fun Modifier.loopEdgeFade(fraction: Float): Modifier =
    graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
        .drawWithContent {
            drawContent()
            val fadePx = edgeFadeLengthPx(size.width * fraction, size.width)
            drawHorizontalEdge(1f, fadePx, left = true)
            drawHorizontalEdge(1f, fadePx, left = false)
        }

/**
 * Fades both vertical ends of a list that always has content past each edge. Each fade is
 * [fraction] of the height.
 */
fun Modifier.verticalEdgeFade(fraction: Float): Modifier =
    graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
        .drawWithContent {
            drawContent()
            val fadePx = edgeFadeLengthPx(size.height * fraction, size.height)
            drawVerticalEdge(1f, fadePx, top = true)
            drawVerticalEdge(1f, fadePx, top = false)
        }

/**
 * Fades the bottom [fraction] of the content to transparent.
 */
fun Modifier.bottomEdgeFade(fraction: Float): Modifier =
    graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
        .drawWithContent {
            drawContent()
            drawVerticalEdge(1f, size.height * fraction, top = false)
        }

/**
 * Fades the content by the alpha of each of [masks], so what lies under it shows through.
 */
fun Modifier.fadedBy(vararg masks: Brush): Modifier =
    graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
        .drawWithContent {
            drawContent()
            masks.forEach { drawRect(brush = it, blendMode = BlendMode.DstIn) }
        }

private fun ContentDrawScope.drawHorizontalEdge(amount: Float, fadePx: Float, left: Boolean) {
    if (amount <= 0f || fadePx <= 0f) return
    val solid = Color.Black
    val faded = Color.Black.copy(alpha = 1f - amount)
    val startX = if (left) 0f else size.width - fadePx
    drawRect(
        brush = Brush.horizontalGradient(
            colors = if (left) listOf(faded, solid) else listOf(solid, faded),
            startX = startX,
            endX = startX + fadePx
        ),
        topLeft = Offset(startX, 0f),
        size = Size(fadePx, size.height),
        blendMode = BlendMode.DstIn
    )
}

private fun ContentDrawScope.drawVerticalEdge(amount: Float, fadePx: Float, top: Boolean) {
    if (amount <= 0f || fadePx <= 0f) return
    val solid = Color.Black
    val faded = Color.Black.copy(alpha = 1f - amount)
    val startY = if (top) 0f else size.height - fadePx
    drawRect(
        brush = Brush.verticalGradient(
            colors = if (top) listOf(faded, solid) else listOf(solid, faded),
            startY = startY,
            endY = startY + fadePx
        ),
        topLeft = Offset(0f, startY),
        size = Size(size.width, fadePx),
        blendMode = BlendMode.DstIn
    )
}
