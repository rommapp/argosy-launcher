package com.nendo.argosy.ui.screens.home.retro

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.nendo.argosy.ui.theme.reducedMotion
import kotlin.math.abs
import kotlin.math.sign

private const val FAR = 3f
private const val ARRIVES_FROM = 1.4f

/**
 * Where a row of [count] things is on its way to the focused one. [loops] joins its two ends.
 */
@Stable
class RetroRowPosition(private val position: Animatable<Float, *>) {
    var count by mutableStateOf(0)
        internal set
    var loops by mutableStateOf(false)
        internal set

    /**
     * How many places [index] is to the right of the middle now.
     */
    fun offsetOf(index: Int): Float = shortest(index - position.value)

    internal fun shortest(distance: Float): Float =
        if (loops) (distance + count / 2f).mod(count.toFloat()) - count / 2f else distance
}

/**
 * The position of a row that follows [index]. A new [key] is a new row, which starts in place.
 */
@Composable
fun rememberRetroRowPosition(index: Int, count: Int, loops: Boolean, key: Any?): RetroRowPosition {
    val animated = remember(key) { Animatable(index.toFloat()) }
    val row = remember(key) { RetroRowPosition(animated) }
    row.count = count
    row.loops = loops && count > 0
    val still = reducedMotion()
    LaunchedEffect(row, index, count, loops) {
        val distance = row.shortest(index - animated.value)
        val from = if (abs(distance) > FAR) ARRIVES_FROM * sign(distance) else distance
        animated.snapTo(index - from)
        animated.animateTo(
            targetValue = index.toFloat(),
            animationSpec = if (still) snap() else spring(stiffness = Spring.StiffnessMedium, visibilityThreshold = 0.005f)
        )
    }
    return row
}
