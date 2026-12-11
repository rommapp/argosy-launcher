package com.nendo.argosy.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import com.nendo.argosy.ui.theme.LOWEST_OVERLAY_DEPTH

/**
 * The overlays shown in one window and the depth each opened at. Depth counts from
 * [LOWEST_OVERLAY_DEPTH] for an overlay over the screen alone; one that opens over others takes
 * the depth above the highest still shown. Modal presence is a separate signal and gates input.
 */
@Stable
class OverlayStack {
    private val depths = HashMap<Any, Int>()

    fun nextDepth(): Int = (depths.values.maxOrNull() ?: (LOWEST_OVERLAY_DEPTH - 1)) + 1

    fun enter(token: Any, depth: Int) {
        depths[token] = depth
    }

    fun leave(token: Any) {
        depths.remove(token)
    }
}

/**
 * The stack every overlay in this window joins. The theme root provides one per window; without
 * one every overlay is at the lowest depth.
 */
val LocalOverlayStack = staticCompositionLocalOf<OverlayStack?> { null }

/**
 * The depth of the overlay enclosing this content, which its [Scrim] provides. Panels read it
 * for their paint.
 */
val LocalOverlayDepth = compositionLocalOf { LOWEST_OVERLAY_DEPTH }

/**
 * Joins [LocalOverlayStack] for as long as the calling overlay is composed and returns its
 * depth, which stays as it was when the overlay opened. Call it only while the overlay shows.
 */
@Composable
fun rememberOverlayDepth(): Int {
    val stack = LocalOverlayStack.current ?: return LOWEST_OVERLAY_DEPTH
    val depth = remember(stack) { stack.nextDepth() }
    DisposableEffect(stack, depth) {
        val token = Any()
        stack.enter(token, depth)
        onDispose { stack.leave(token) }
    }
    return depth
}
