package com.nendo.argosy.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Spacer
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.nendo.argosy.ui.theme.Motion
import com.nendo.argosy.ui.theme.generated.ComponentDefaults
import com.nendo.argosy.ui.theme.reducedMotion
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

private val Defaults = ComponentDefaults.CoverGlow

/**
 * One orb of the living backdrop. Anchors and orbits are shares of the surface's width and height,
 * [radiusRatio] a share of [coverGlowOrbRadiusBase], and [phase] the turn it starts at, in radians.
 */
data class AmbientOrb(
    val anchorX: Float,
    val anchorY: Float,
    val orbitX: Float,
    val orbitY: Float,
    val yFrequency: Int,
    val periodSeconds: Float,
    val phase: Float,
    val radiusRatio: Float,
    val alpha: Float,
    val colorIndex: Int
)

/**
 * The large slow orbs, spread evenly across the width.
 */
fun ambientSoftOrbs(): List<AmbientOrb> = List(Defaults.orbSoftCount) { index ->
    AmbientOrb(
        anchorX = (index + HALF) / Defaults.orbSoftCount,
        anchorY = Defaults.orbSoftAnchorYRatios.coverGlowCyclic(index),
        orbitX = Defaults.orbSoftOrbitXRatio,
        orbitY = Defaults.orbSoftOrbitYRatio,
        yFrequency = 1 + index.mod(Y_FREQUENCIES),
        periodSeconds = Defaults.orbSoftPeriodsSeconds.coverGlowCyclic(index),
        phase = index * SOFT_PHASE_STEP,
        radiusRatio = Defaults.orbSoftRadiusRatios.coverGlowCyclic(index),
        alpha = Defaults.orbSoftAlpha,
        colorIndex = index
    )
}

/**
 * The small bright orbs. Most are faint specks; every [ComponentDefaults.CoverGlow.orbDustPixieEvery]th
 * is larger and brighter. The scatter is fixed: the same on every screen and every run.
 */
fun ambientDustOrbs(): List<AmbientOrb> = List(Defaults.orbDustCount) { index ->
    val pixie = index.mod(Defaults.orbDustPixieEvery) == 0
    AmbientOrb(
        anchorX = scatter(index, SCATTER_ANCHOR_X),
        anchorY = scatter(index, SCATTER_ANCHOR_Y),
        orbitX = Defaults.orbDustOrbitMinRatio + scatter(index, SCATTER_ORBIT_X) * Defaults.orbDustOrbitXSpanRatio,
        orbitY = Defaults.orbDustOrbitMinRatio + scatter(index, SCATTER_ORBIT_Y) * Defaults.orbDustOrbitYSpanRatio,
        yFrequency = 1 + floor(scatter(index, SCATTER_FREQUENCY) * Y_FREQUENCIES).toInt(),
        periodSeconds = Defaults.orbDustPeriodMinSeconds +
            scatter(index, SCATTER_PERIOD) * Defaults.orbDustPeriodSpanSeconds,
        phase = scatter(index, SCATTER_PHASE) * FULL_TURN,
        radiusRatio = if (pixie) {
            Defaults.orbPixieRadiusMinRatio + scatter(index, SCATTER_SIZE) * Defaults.orbPixieRadiusSpanRatio
        } else {
            Defaults.orbDustRadiusMinRatio + scatter(index, SCATTER_SIZE) * Defaults.orbDustRadiusSpanRatio
        },
        alpha = if (pixie) {
            Defaults.orbPixieAlphaMin + scatter(index, SCATTER_ALPHA) * Defaults.orbPixieAlphaSpan
        } else {
            Defaults.orbDustAlphaMin + scatter(index, SCATTER_ALPHA) * Defaults.orbDustAlphaSpan
        },
        colorIndex = index
    )
}

/**
 * Where [orb] sits [seconds] into its layer's clock, as shares of the surface's width and height.
 */
fun ambientOrbCenter(orb: AmbientOrb, seconds: Float): Offset {
    val angle = orb.phase + FULL_TURN * seconds / orb.periodSeconds.coerceAtLeast(1f)
    return Offset(
        x = orb.anchorX + orb.orbitX * sin(angle),
        y = orb.anchorY + orb.orbitY * sin(orb.yFrequency * angle + QUARTER_TURN / orb.yFrequency)
    )
}

/**
 * The backdrop's energy after one more input: each adds a fixed share, capped at 1.
 */
fun kickedOrbEnergy(energy: Float): Float = min(1f, energy + Defaults.orbKickEnergy)

/**
 * The backdrop's energy [seconds] later, settling toward rest.
 */
fun settledOrbEnergy(energy: Float, seconds: Float): Float =
    energy * exp(-seconds.coerceAtLeast(0f) / Defaults.orbKickDecaySeconds)

internal fun coverGlowOrbRadiusBase(size: Size): Float =
    sqrt(size.width * size.height / Defaults.orbReferenceAspectRatio)

@Composable
fun CoverGlowBackdrop(palette: CoverGlowPalette, modifier: Modifier = Modifier, inputPulse: Int = 0) {
    Spacer(modifier = modifier.coverGlow(palette, inputPulse = inputPulse))
}

/**
 * Paints large muted orbs and small bright dust over an opaque base. [intensity] scales only the
 * large orbs, so a faint wash keeps its pixies; a change of [inputPulse] briefly speeds both up.
 */
@Composable
fun Modifier.coverGlow(palette: CoverGlowPalette, intensity: Float = 1f, inputPulse: Int = 0): Modifier {
    val reduced = reducedMotion()
    val fadedPalette = rememberCoverGlowFade(palette)
    val softOrbs = remember { ambientSoftOrbs() }
    val dustOrbs = remember { ambientDustOrbs() }
    val softSeconds = remember { mutableFloatStateOf(0f) }
    val dustSeconds = remember { mutableFloatStateOf(0f) }
    val energy = remember { mutableFloatStateOf(0f) }
    val seenPulse = remember { mutableIntStateOf(inputPulse) }
    LaunchedEffect(inputPulse) {
        if (seenPulse.intValue != inputPulse) {
            seenPulse.intValue = inputPulse
            energy.floatValue = kickedOrbEnergy(energy.floatValue)
        }
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    val frameIntervalMs = glassThrottleIntervalMs()
    LaunchedEffect(lifecycleOwner, reduced, frameIntervalMs) {
        if (reduced) return@LaunchedEffect
        lifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
            var last = -1L
            var shownMs = 0L
            var soft = softSeconds.floatValue
            var dust = dustSeconds.floatValue
            while (true) {
                withFrameNanos { now ->
                    if (last > 0) {
                        val dt = ((now - last) * NANOS_TO_SECONDS).coerceAtMost(MAX_FRAME_SECONDS)
                        val live = settledOrbEnergy(energy.floatValue, dt)
                        energy.floatValue = live
                        soft += dt * (1f + live * Defaults.orbSoftKickRatio)
                        dust += dt * (1f + live * Defaults.orbDustKickRatio)
                        val nowMs = now / NANOS_PER_MILLI
                        if (admitsGlassFrame(shownMs, nowMs, frameIntervalMs)) {
                            softSeconds.floatValue = soft
                            dustSeconds.floatValue = dust
                            shownMs = nowMs
                        }
                    }
                    last = now
                }
            }
        }
    }

    val orbScale = intensity.coerceIn(0f, 1f)
    return drawWithCache {
        val current = fadedPalette()
        val softBrushes = current.orbs.map { color ->
            unitOrbBrush(lerp(color, current.base, Defaults.orbSoftMuteRatio), Defaults.orbSoftStops, Defaults.orbSoftAlphas)
        }
        val lightBase = current.base.luminance() > LIGHT_BASE_LUMINANCE
        val lighten = if (lightBase) 0f else Defaults.orbDustLightenRatio
        val dustBlend = if (lightBase) BlendMode.SrcOver else BlendMode.Plus
        val dustBrushes = current.orbs.map { color ->
            unitOrbBrush(lerp(color, Color.White, lighten), Defaults.orbDustStops, Defaults.orbDustAlphas)
        }
        onDrawBehind {
            drawRect(current.base)
            drawOrbLayer(softOrbs, softBrushes, softSeconds.floatValue, orbScale, BlendMode.SrcOver)
            drawOrbLayer(dustOrbs, dustBrushes, dustSeconds.floatValue, 1f, dustBlend)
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

private fun DrawScope.drawOrbLayer(
    orbs: List<AmbientOrb>,
    brushes: List<Brush>,
    seconds: Float,
    intensity: Float,
    blendMode: BlendMode
) {
    if (brushes.isEmpty() || intensity <= 0f) return
    val radiusBase = coverGlowOrbRadiusBase(size)
    orbs.forEach { orb ->
        val center = ambientOrbCenter(orb, seconds)
        val radius = radiusBase * orb.radiusRatio
        withTransform({
            translate(center.x * size.width, center.y * size.height)
            scale(radius, radius, pivot = Offset.Zero)
        }) {
            drawCircle(
                brush = brushes[orb.colorIndex.mod(brushes.size)],
                radius = 1f,
                center = Offset.Zero,
                alpha = orb.alpha * intensity,
                blendMode = blendMode
            )
        }
    }
}

private fun unitOrbBrush(color: Color, stops: List<Float>, alphas: List<Float>): Brush = Brush.radialGradient(
    *stops.zip(alphas) { stop, alpha -> stop to color.copy(alpha = color.alpha * alpha) }.toTypedArray(),
    center = Offset.Zero,
    radius = 1f
)

private fun scatter(index: Int, channel: Int): Float {
    val wave = sin(index * SCATTER_INDEX_STEP + channel * SCATTER_CHANNEL_STEP) * SCATTER_SPREAD
    return (wave - floor(wave)).toFloat()
}

private const val HALF = 0.5f
private const val LIGHT_BASE_LUMINANCE = 0.5f
private const val Y_FREQUENCIES = 3
private const val SOFT_PHASE_STEP = 1.7f
private const val SCATTER_INDEX_STEP = 12.9898
private const val SCATTER_CHANNEL_STEP = 78.233
private const val SCATTER_SPREAD = 43758.5453
private const val SCATTER_ANCHOR_X = 1
private const val SCATTER_ANCHOR_Y = 2
private const val SCATTER_ORBIT_X = 3
private const val SCATTER_ORBIT_Y = 4
private const val SCATTER_FREQUENCY = 5
private const val SCATTER_PERIOD = 6
private const val SCATTER_PHASE = 7
private const val SCATTER_SIZE = 9
private const val SCATTER_ALPHA = 10
private const val NANOS_TO_SECONDS = 1e-9f
private const val NANOS_PER_MILLI = 1_000_000L
private const val MAX_FRAME_SECONDS = 0.05f
private val FULL_TURN = (2 * PI).toFloat()
private val QUARTER_TURN = (PI / 2).toFloat()
