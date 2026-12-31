package com.nendo.argosy.ui.screens.library.retro

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import com.nendo.argosy.ui.theme.reducedMotion
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

private const val GLIDE_SECONDS = 0.25f
private const val HALF_PIXEL = 0.5f

/**
 * How far a list of rows, each [pitch] grid pixels tall, is scrolled. It rests on whole rows.
 */
@Stable
class RetroScroll(private val pitch: Int) {
    private val offset = Animatable(0f)
    private var shown = 1
    private var count = 0
    private var isPlaced = false

    private val farthest: Float get() = ((count - shown).coerceAtLeast(0) * pitch).toFloat()

    val pixels: Int get() = offset.value.roundToInt()

    val firstRow: Int get() = pixels / pitch

    fun fit(shown: Int, count: Int) {
        this.shown = shown
        this.count = count
    }

    /**
     * Brings [row] into view. A row farther than one screen away is there at once.
     */
    suspend fun show(row: Int, still: Boolean) {
        val from = (offset.targetValue / pitch).roundToInt()
        val target = (firstRowShowing(from, row, shown, count) * pitch).toFloat()
        val isFar = abs(target - offset.value) > shown * pitch
        if (still || isFar || !isPlaced) offset.snapTo(target) else glideTo(target)
        isPlaced = true
    }

    suspend fun stayInside() {
        if (offset.value > farthest) offset.snapTo(farthest)
    }

    suspend fun dragBy(distance: Float) {
        offset.snapTo((offset.value - distance).coerceIn(0f, farthest))
    }

    suspend fun release(speed: Float) {
        val aim = (offset.value - speed * GLIDE_SECONDS).coerceIn(0f, farthest)
        glideTo(((aim / pitch).roundToInt() * pitch).toFloat())
    }

    private suspend fun glideTo(target: Float) {
        offset.animateTo(target, spring(stiffness = Spring.StiffnessMedium, visibilityThreshold = HALF_PIXEL))
    }
}

/**
 * What a list shows: [shown] of its [count] rows, with the focused one at [row]. It scrolls along
 * with the focus while it [follows], and to the focus on each new [trigger].
 */
data class RetroFollow(
    val row: Int,
    val shown: Int,
    val count: Int,
    val follows: Boolean = true,
    val trigger: Int = 0
)

@Composable
fun rememberRetroScroll(pitch: Int, follow: RetroFollow): RetroScroll {
    val scroll = remember(pitch) { RetroScroll(pitch) }
    val still = reducedMotion()
    scroll.fit(follow.shown, follow.count)
    LaunchedEffect(scroll, follow) {
        if (follow.follows) scroll.show(follow.row, still) else scroll.stayInside()
    }
    LaunchedEffect(scroll, follow.trigger) { scroll.show(follow.row, still) }
    return scroll
}

@Composable
fun Modifier.dragsRows(scroll: RetroScroll, onStart: () -> Unit = {}): Modifier {
    val scope = rememberCoroutineScope()
    val currentOnStart by rememberUpdatedState(onStart)
    return pointerInput(scroll) {
        val tracker = VelocityTracker()
        detectVerticalDragGestures(
            onDragStart = {
                tracker.resetTracking()
                currentOnStart()
            },
            onDragEnd = {
                val speed = tracker.calculateVelocity().y / density
                scope.launch { scroll.release(speed) }
            },
            onDragCancel = { scope.launch { scroll.release(0f) } }
        ) { change, amount ->
            change.consume()
            tracker.addPosition(change.uptimeMillis, change.position)
            scope.launch { scroll.dragBy(amount / density) }
        }
    }
}
