package com.nendo.argosy.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Spacer
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.drawscope.translate
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.nendo.argosy.ui.theme.Motion
import com.nendo.argosy.ui.theme.generated.ComponentDefaults
import com.nendo.argosy.ui.theme.reducedMotion
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.sin
import kotlin.math.sqrt

private val Defaults = ComponentDefaults.CoverGlow

@Composable
fun CoverGlowBackdrop(palette: CoverGlowPalette, modifier: Modifier = Modifier) {
    Spacer(modifier = modifier.coverGlow(palette))
}

/**
 * Paints soft colour orbs drifting over an opaque base behind the content. [intensity] scales every
 * orb's alpha. A new [palette] starts its crossfade only after it has stayed unchanged for the
 * debounce window. The drift runs only while the host lifecycle is started and holds still under
 * reduced motion; the crossfade runs in both.
 */
@Composable
fun Modifier.coverGlow(palette: CoverGlowPalette, intensity: Float = 1f): Modifier {
    val reduced = reducedMotion()
    val fadedPalette = rememberCoverGlowFade(palette)

    val lifecycleOwner = LocalLifecycleOwner.current
    val elapsedMs = remember { mutableLongStateOf(0L) }
    val frameIntervalMs = glassThrottleIntervalMs()
    LaunchedEffect(lifecycleOwner, reduced, frameIntervalMs) {
        if (reduced) return@LaunchedEffect
        lifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
            val resumedAt = elapsedMs.longValue
            val firstFrame = withFrameMillis { it }
            while (true) {
                withFrameMillis { frame ->
                    val next = resumedAt + frame - firstFrame
                    if (admitsGlassFrame(elapsedMs.longValue, next, frameIntervalMs)) elapsedMs.longValue = next
                }
            }
        }
    }

    val orbScale = intensity.coerceIn(0f, 1f)
    return drawWithCache {
        val current = fadedPalette()
        val radiusBase = coverGlowOrbRadiusBase(size)
        val orbs = current.orbs.mapIndexed { index, orbColor ->
            val color = orbColor.copy(alpha = orbColor.alpha * orbScale)
            val radius = radiusBase * Defaults.orbRadiusRatios.coverGlowCyclic(index)
            GlowOrb(
                radius = radius,
                brush = Brush.radialGradient(
                    0f to color,
                    Defaults.orbMidStopRatio to color.copy(alpha = color.alpha * Defaults.orbMidAlphaRatio),
                    1f to color.copy(alpha = 0f),
                    center = Offset.Zero,
                    radius = radius
                )
            )
        }
        onDrawBehind {
            drawRect(current.base)
            val elapsed = elapsedMs.longValue
            orbs.forEachIndexed { index, orb ->
                val center = coverGlowOrbCenter(index, orbs.size, elapsed, size)
                translate(center.x, center.y) {
                    drawCircle(brush = orb.brush, radius = orb.radius, center = Offset.Zero)
                }
            }
        }
    }
}

/**
 * The palette as drawn now. A new [palette] starts its crossfade only after it has stayed unchanged
 * for the debounce window, and the returned read follows that crossfade frame by frame.
 */
@Composable
fun rememberCoverGlowFade(palette: CoverGlowPalette): () -> CoverGlowPalette {
    var settled by remember { mutableStateOf(palette) }
    LaunchedEffect(palette) {
        if (palette == settled) return@LaunchedEffect
        delay(Defaults.changeDebounceMs.toLong())
        settled = palette
    }

    var from by remember { mutableStateOf(settled) }
    var to by remember { mutableStateOf(settled) }
    val progress = remember { Animatable(1f) }
    LaunchedEffect(settled) {
        if (settled == to) return@LaunchedEffect
        from = from.lerpTo(to, progress.value)
        to = settled
        progress.snapTo(0f)
        progress.animateTo(1f, tween(Defaults.colorFadeMs, easing = Motion.argosyEase))
    }
    return remember(progress) { { from.lerpTo(to, progress.value) } }
}

/**
 * Where orb [index] of [count] sits [elapsedMs] into the drift. Each orb loops a closed path around
 * its anchor once per its own period, starting a share of a turn apart from its neighbours.
 */
internal fun coverGlowOrbCenter(index: Int, count: Int, elapsedMs: Long, size: Size): Offset {
    val periodMs = (Defaults.orbPeriodsSeconds.coverGlowCyclic(index) * MILLIS_PER_SECOND).toLong()
        .coerceAtLeast(1L)
    val turn = elapsedMs.mod(periodMs).toFloat() / periodMs + index.toFloat() / count.coerceAtLeast(1)
    val angle = FULL_TURN * turn
    val yFrequency = Defaults.orbPathYFrequencies.coverGlowCyclic(index).coerceAtLeast(1f)
    val x = Defaults.orbAnchorXRatios.coverGlowCyclic(index) + Defaults.orbitXRatio * sin(angle)
    val y = Defaults.orbAnchorYRatios.coverGlowCyclic(index) +
        Defaults.orbitYRatio * sin(yFrequency * angle + QUARTER_TURN / yFrequency)
    return Offset(size.width * x, size.height * y)
}

internal fun coverGlowOrbRadiusBase(size: Size): Float =
    sqrt(size.width * size.height / Defaults.orbReferenceAspectRatio)

private class GlowOrb(val radius: Float, val brush: Brush)

private const val MILLIS_PER_SECOND = 1000f
private val FULL_TURN = (2 * PI).toFloat()
private val QUARTER_TURN = (PI / 2).toFloat()
