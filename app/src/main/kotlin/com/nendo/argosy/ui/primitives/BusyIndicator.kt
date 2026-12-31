package com.nendo.argosy.ui.primitives

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.unit.dp
import androidx.compose.ui.draw.drawBehind
import com.nendo.argosy.ui.theme.LocalArgosyTheme
import com.nendo.argosy.ui.theme.PixelLook
import com.nendo.argosy.ui.theme.generated.ComponentDefaults
import com.nendo.argosy.ui.theme.reducedMotion
import com.nendo.argosy.ui.util.hexagonPath
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.sqrt

internal data class BusyHexCell(val dx: Float, val dy: Float, val waveOffset: Float)

private val HALF_SQRT_3 = sqrt(3f) / 2f

internal val BusyHexCells: List<BusyHexCell> = listOf(
    BusyHexCell(-1f, 0f, 0f),
    BusyHexCell(-0.5f, -HALF_SQRT_3, 0.25f),
    BusyHexCell(-0.5f, HALF_SQRT_3, 0.25f),
    BusyHexCell(0f, 0f, 0.5f),
    BusyHexCell(0.5f, -HALF_SQRT_3, 0.75f),
    BusyHexCell(0.5f, HALF_SQRT_3, 0.75f),
    BusyHexCell(1f, 0f, 1f)
)

internal const val BUSY_STILL_PHASE = 0.5f

internal fun hexWaveAlpha(
    phase: Float,
    waveOffset: Float,
    restAlpha: Float,
    peakAlpha: Float,
    waveWidth: Float
): Float {
    if (waveWidth <= 0f) return restAlpha
    val crest = phase.coerceIn(0f, 1f) * (1f + 2f * waveWidth) - waveWidth
    val lift = (1f - abs(waveOffset - crest) / waveWidth).coerceIn(0f, 1f)
    return restAlpha + (peakAlpha - restAlpha) * lift
}

internal fun busyHexRadiusPx(extentPx: Float, gapRatio: Float): Float {
    val pitchPerRadius = 2f * HALF_SQRT_3 * (1f + gapRatio)
    return (extentPx / 2f) / (pitchPerRadius + HALF_SQRT_3)
}

/**
 * The indeterminate loading mark: seven hexagons with a wave of light crossing them. It means the
 * app is busy with no known end and never shows progress; a known fraction belongs to
 * [ArgosyProgressBar]. The caller sizes it through [modifier], and it draws in the largest square
 * that fits. Under reduced motion the wave rests on the centre hexagon.
 */
@Composable
fun BusyIndicator(
    modifier: Modifier = Modifier,
    tint: Color? = null
) {
    val color = tint ?: LocalArgosyTheme.current.accent
    val phase: State<Float> = if (reducedMotion()) {
        remember { mutableFloatStateOf(BUSY_STILL_PHASE) }
    } else {
        rememberInfiniteTransition(label = "busy-wave").animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = ComponentDefaults.BusyIndicator.cycleMs, easing = LinearEasing)
            ),
            label = "busy-wave-phase"
        )
    }
    val defaultSize = ComponentDefaults.BusyIndicator.sizeDp.dp
    if (PixelLook.isOn) {
        Box(
            modifier
                .defaultMinSize(minWidth = defaultSize, minHeight = defaultSize)
                .drawBehind { pixelBusy(phase.value, color) }
        )
        return
    }
    Box(
        modifier = modifier
            .defaultMinSize(minWidth = defaultSize, minHeight = defaultSize)
            .drawWithCache {
                val gapRatio = ComponentDefaults.BusyIndicator.hexGapRatio
                val radius = busyHexRadiusPx(min(size.width, size.height), gapRatio)
                val pitch = 2f * HALF_SQRT_3 * radius * (1f + gapRatio)
                val hexagon = hexagonPath(radius)
                onDrawBehind {
                    BusyHexCells.forEach { cell ->
                        translate(
                            left = size.width / 2f + cell.dx * pitch,
                            top = size.height / 2f + cell.dy * pitch
                        ) {
                            drawPath(
                                path = hexagon,
                                color = color,
                                alpha = hexWaveAlpha(
                                    phase = phase.value,
                                    waveOffset = cell.waveOffset,
                                    restAlpha = ComponentDefaults.BusyIndicator.restAlpha,
                                    peakAlpha = ComponentDefaults.BusyIndicator.peakAlpha,
                                    waveWidth = ComponentDefaults.BusyIndicator.waveWidthRatio
                                )
                            )
                        }
                    }
                }
            }
    )
}
