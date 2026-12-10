package com.nendo.argosy.ui.screens.home.columns

import androidx.compose.foundation.layout.Spacer
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.lerp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.nendo.argosy.ui.components.CoverGlowPalette
import com.nendo.argosy.ui.components.admitsGlassFrame
import com.nendo.argosy.ui.components.glassThrottleIntervalMs
import com.nendo.argosy.ui.components.rememberCoverGlowFade
import com.nendo.argosy.ui.theme.generated.ComponentDefaults
import com.nendo.argosy.ui.theme.reducedMotion
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.min
import kotlin.math.sin

private val Tokens = ComponentDefaults.HomeColumns

/**
 * One orb of the living backdrop. Anchors and orbits are shares of the surface's width and height,
 * [radiusRatio] a share of its short side, and [phase] the turn it starts at, in radians.
 */
data class ColumnsOrb(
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
fun columnsSoftOrbs(): List<ColumnsOrb> = List(Tokens.orbSoftCount) { index ->
    ColumnsOrb(
        anchorX = (index + HALF) / Tokens.orbSoftCount,
        anchorY = Tokens.orbSoftAnchorYRatios.cyclic(index),
        orbitX = Tokens.orbSoftOrbitXRatio,
        orbitY = Tokens.orbSoftOrbitYRatio,
        yFrequency = 1 + index.mod(Y_FREQUENCIES),
        periodSeconds = Tokens.orbSoftPeriodsSeconds.cyclic(index),
        phase = index * SOFT_PHASE_STEP,
        radiusRatio = Tokens.orbSoftRadiusRatios.cyclic(index),
        alpha = Tokens.orbSoftAlpha,
        colorIndex = index
    )
}

/**
 * The small bright orbs. Most are faint specks; every [ComponentDefaults.HomeColumns.orbDustPixieEvery]th
 * is larger and brighter. The scatter is fixed: the same on every screen and every run.
 */
fun columnsDustOrbs(): List<ColumnsOrb> = List(Tokens.orbDustCount) { index ->
    val pixie = index.mod(Tokens.orbDustPixieEvery) == 0
    ColumnsOrb(
        anchorX = scatter(index, SCATTER_ANCHOR_X),
        anchorY = scatter(index, SCATTER_ANCHOR_Y),
        orbitX = Tokens.orbDustOrbitMinRatio + scatter(index, SCATTER_ORBIT_X) * Tokens.orbDustOrbitXSpanRatio,
        orbitY = Tokens.orbDustOrbitMinRatio + scatter(index, SCATTER_ORBIT_Y) * Tokens.orbDustOrbitYSpanRatio,
        yFrequency = 1 + floor(scatter(index, SCATTER_FREQUENCY) * Y_FREQUENCIES).toInt(),
        periodSeconds = Tokens.orbDustPeriodMinSeconds +
            scatter(index, SCATTER_PERIOD) * Tokens.orbDustPeriodSpanSeconds,
        phase = scatter(index, SCATTER_PHASE) * FULL_TURN,
        radiusRatio = if (pixie) {
            Tokens.orbPixieRadiusMinRatio + scatter(index, SCATTER_SIZE) * Tokens.orbPixieRadiusSpanRatio
        } else {
            Tokens.orbDustRadiusMinRatio + scatter(index, SCATTER_SIZE) * Tokens.orbDustRadiusSpanRatio
        },
        alpha = if (pixie) {
            Tokens.orbPixieAlphaMin + scatter(index, SCATTER_ALPHA) * Tokens.orbPixieAlphaSpan
        } else {
            Tokens.orbDustAlphaMin + scatter(index, SCATTER_ALPHA) * Tokens.orbDustAlphaSpan
        },
        colorIndex = index
    )
}

/**
 * Where [orb] sits [seconds] into its layer's clock, as shares of the surface's width and height.
 */
fun columnsOrbCenter(orb: ColumnsOrb, seconds: Float): Offset {
    val angle = orb.phase + FULL_TURN * seconds / orb.periodSeconds.coerceAtLeast(1f)
    return Offset(
        x = orb.anchorX + orb.orbitX * sin(angle),
        y = orb.anchorY + orb.orbitY * sin(orb.yFrequency * angle + QUARTER_TURN / orb.yFrequency)
    )
}

/**
 * The backdrop's energy after one more input: each adds a fixed share, capped at 1.
 */
fun kickedOrbEnergy(energy: Float): Float = min(1f, energy + Tokens.orbKickEnergy)

/**
 * The backdrop's energy [seconds] later, settling toward rest.
 */
fun settledOrbEnergy(energy: Float, seconds: Float): Float =
    energy * exp(-seconds.coerceAtLeast(0f) / Tokens.orbKickDecaySeconds)

@Composable
internal fun ColumnsOrbs(palette: CoverGlowPalette, inputPulse: Int, modifier: Modifier = Modifier) {
    Spacer(modifier = modifier.columnsOrbs(palette, inputPulse))
}

@Composable
private fun Modifier.columnsOrbs(palette: CoverGlowPalette, inputPulse: Int): Modifier {
    val reduced = reducedMotion()
    val fadedPalette = rememberCoverGlowFade(palette)
    val softOrbs = remember { columnsSoftOrbs() }
    val dustOrbs = remember { columnsDustOrbs() }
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
                        soft += dt * (1f + live * Tokens.orbSoftKickRatio)
                        dust += dt * (1f + live * Tokens.orbDustKickRatio)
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

    return drawWithCache {
        val current = fadedPalette()
        val softBrushes = current.orbs.map { color ->
            unitOrbBrush(lerp(color, current.base, Tokens.orbSoftMuteRatio), Tokens.orbSoftStops, Tokens.orbSoftAlphas)
        }
        val dustBrushes = current.orbs.map { color ->
            unitOrbBrush(lerp(color, Color.White, Tokens.orbDustLightenRatio), Tokens.orbDustStops, Tokens.orbDustAlphas)
        }
        onDrawBehind {
            drawRect(current.base)
            drawOrbLayer(softOrbs, softBrushes, softSeconds.floatValue, BlendMode.SrcOver)
            drawOrbLayer(dustOrbs, dustBrushes, dustSeconds.floatValue, BlendMode.Plus)
        }
    }
}

private fun DrawScope.drawOrbLayer(orbs: List<ColumnsOrb>, brushes: List<Brush>, seconds: Float, blendMode: BlendMode) {
    if (brushes.isEmpty()) return
    val shortSide = size.minDimension
    orbs.forEach { orb ->
        val center = columnsOrbCenter(orb, seconds)
        val radius = shortSide * orb.radiusRatio
        withTransform({
            translate(center.x * size.width, center.y * size.height)
            scale(radius, radius, pivot = Offset.Zero)
        }) {
            drawCircle(
                brush = brushes[orb.colorIndex.mod(brushes.size)],
                radius = 1f,
                center = Offset.Zero,
                alpha = orb.alpha,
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

private fun List<Float>.cyclic(index: Int): Float = if (isEmpty()) 0f else this[index.mod(size)]

private const val HALF = 0.5f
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
