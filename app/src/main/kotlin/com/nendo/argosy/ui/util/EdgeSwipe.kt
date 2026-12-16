package com.nendo.argosy.ui.util

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import kotlin.math.abs

internal fun edgeSwipeCommits(along: Float, across: Float, commitPx: Float): Boolean =
    along >= commitPx && along > abs(across)

internal fun startsAtStartEdge(x: Float, width: Float, edgePx: Float, rtl: Boolean): Boolean =
    (if (rtl) width - x else x) <= edgePx

/**
 * Calls [onSwipe] once for a drag that begins within [edgeWidth] of the start edge and travels
 * [commit] toward the end edge. A press that never becomes that swipe reaches the content
 * untouched; once it does, the rest of the gesture is consumed.
 */
fun Modifier.swipeFromStartEdge(
    enabled: Boolean,
    edgeWidth: Dp,
    commit: Dp,
    onSwipe: () -> Unit
): Modifier = composed {
    val currentOnSwipe by rememberUpdatedState(onSwipe)
    val currentEnabled by rememberUpdatedState(enabled)
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val density = LocalDensity.current
    val edgePx = with(density) { edgeWidth.toPx() }
    val commitPx = with(density) { commit.toPx() }
    pointerInput(rtl, edgePx, commitPx) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            if (!currentEnabled) return@awaitEachGesture
            if (!startsAtStartEdge(down.position.x, size.width.toFloat(), edgePx, rtl)) return@awaitEachGesture
            var claimed = false
            do {
                val event = awaitPointerEvent(PointerEventPass.Initial)
                val change = event.changes.firstOrNull { it.id == down.id }
                if (change != null && !claimed) {
                    val delta = change.position - down.position
                    val along = if (rtl) -delta.x else delta.x
                    if (edgeSwipeCommits(along, delta.y, commitPx)) {
                        claimed = true
                        currentOnSwipe()
                    }
                }
                if (claimed) event.changes.forEach { it.consume() }
            } while (event.changes.any { it.pressed })
        }
    }
}

/**
 * Calls [onSwipe] once per gesture for a horizontal drag of [commit] toward the start edge that
 * no child has taken.
 */
fun Modifier.swipeTowardStart(
    enabled: Boolean,
    commit: Dp,
    onSwipe: () -> Unit
): Modifier = composed {
    val currentOnSwipe by rememberUpdatedState(onSwipe)
    val currentEnabled by rememberUpdatedState(enabled)
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val commitPx = with(LocalDensity.current) { commit.toPx() }
    pointerInput(rtl, commitPx) {
        var travelled = 0f
        var fired = false
        detectHorizontalDragGestures(
            onDragStart = {
                travelled = 0f
                fired = false
            },
            onHorizontalDrag = { _, amount ->
                travelled += if (rtl) amount else -amount
                if (!fired && currentEnabled && edgeSwipeCommits(travelled, 0f, commitPx)) {
                    fired = true
                    currentOnSwipe()
                }
            }
        )
    }
}
