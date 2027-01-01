package com.nendo.argosy.ui.notification

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import com.nendo.argosy.ui.theme.Motion
import com.nendo.argosy.ui.theme.generated.ComponentDefaults
import com.nendo.argosy.ui.theme.generated.MotionTokens
import com.nendo.argosy.ui.theme.loopingFloat

private val Band = ComponentDefaults.NoticeBand

/**
 * The thin bar under the band's text. [Hold] stands at [Hold.remainingMs] of [Hold.durationMs]
 * and drains from there while [Hold.running]; it starts again when [Hold.restartKey] changes.
 * [Progress] fills to its fraction.
 */
sealed interface NoticeBandBar {
    data object None : NoticeBandBar
    data class Hold(
        val durationMs: Long,
        val restartKey: Any,
        val remainingMs: Long = durationMs,
        val running: Boolean = true
    ) : NoticeBandBar
    data class Progress(val fraction: Float) : NoticeBandBar
    data object Indeterminate : NoticeBandBar
}

internal data class BarSpan(val from: Float, val to: Float)

internal val NoBar: () -> BarSpan? = { null }

@Composable
internal fun rememberBarSpan(bar: NoticeBandBar, reduced: Boolean): () -> BarSpan? = when (bar) {
    NoticeBandBar.None -> NoBar
    is NoticeBandBar.Hold -> if (reduced) NoBar else holdSpan(bar)
    is NoticeBandBar.Progress -> progressSpan(bar.fraction, reduced)
    NoticeBandBar.Indeterminate -> indeterminateSpan()
}

@Composable
private fun holdSpan(bar: NoticeBandBar.Hold): () -> BarSpan? {
    val remaining = remember { Animatable(1f) }
    LaunchedEffect(bar) {
        val left = bar.remainingMs.coerceIn(0L, bar.durationMs)
        remaining.snapTo(if (bar.durationMs > 0L) left.toFloat() / bar.durationMs else 0f)
        if (bar.running) remaining.animateTo(0f, tween(left.toInt(), easing = LinearEasing))
    }
    return { BarSpan(0f, remaining.value) }
}

@Composable
private fun progressSpan(fraction: Float, reduced: Boolean): () -> BarSpan? {
    val shown = animateFloatAsState(
        targetValue = fraction.coerceIn(0f, 1f),
        animationSpec = if (reduced) snap() else tween(MotionTokens.Tween.noticeProgressMs, easing = Motion.argosyEase),
        label = "noticeBandProgress"
    )
    return { BarSpan(0f, shown.value) }
}

@Composable
private fun indeterminateSpan(): () -> BarSpan? {
    val phase = rememberInfiniteTransition(label = "noticeBandIndeterminate").loopingFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(Band.indeterminateMs, easing = LinearEasing)),
        label = "noticeBandIndeterminatePhase"
    )
    val segment = Band.indeterminateSegmentRatio
    return {
        val head = phase.value * (1f + segment)
        BarSpan((head - segment).coerceAtLeast(0f), head.coerceAtMost(1f))
    }
}
