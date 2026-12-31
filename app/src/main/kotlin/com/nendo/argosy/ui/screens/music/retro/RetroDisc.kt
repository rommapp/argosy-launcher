package com.nendo.argosy.ui.screens.music.retro

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import com.nendo.argosy.domain.model.MusicArt
import com.nendo.argosy.ui.retro.PixelCoverSize
import com.nendo.argosy.ui.retro.RetroColors
import com.nendo.argosy.ui.retro.frameStep
import com.nendo.argosy.ui.retro.inPixels
import com.nendo.argosy.ui.retro.pixelRect
import com.nendo.argosy.ui.retro.pixelRound
import com.nendo.argosy.ui.retro.pixelWidth
import com.nendo.argosy.ui.theme.LocalArgosyTheme
import com.nendo.argosy.ui.theme.generated.ColorTokens
import com.nendo.argosy.ui.theme.reducedMotion
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin

private const val TURN_MS = 150L
private const val HUB_SHARE = 0.3f
private const val CD_HOLE_SHARE = 0.12f
private const val CD_EDGE = 2f
private const val RAINBOW = 0.3f
private const val ARM_FITS_FROM = 90
private const val ARM_PIVOT = 0.07f
private const val ARM_REST_ACROSS = 0.93f
private const val ARM_PLAY_ACROSS = 0.74f
private const val ARM_DOWN = 0.62f
private const val PIVOT_SIDE = 13
private const val HEAD_WIDTH = 7
private const val HEAD_HEIGHT = 10

private val rainbow = with(ColorTokens.Domain.NowPlaying) {
    listOf(rainbowRed, rainbowYellow, rainbowGreen, rainbowCyan, rainbowViolet)
}

@Composable
internal fun RetroDisc(art: MusicArt?, isCd: Boolean, spins: Boolean, turning: Boolean, modifier: Modifier = Modifier) {
    BoxWithConstraints(modifier.aspectRatio(1f)) {
        val scale = frameStep(LocalDensity.current.density)
        val side = (minOf(constraints.maxWidth, constraints.maxHeight) / scale).coerceAtLeast(1)
        val shape = remember(side, isCd) { DiscShape(side, isCd) }
        val covers = rememberRetroSleeveArt()
        LaunchedEffect(covers, art) { art?.let { covers.prepare(it, PixelCoverSize.SLEEVE) } }
        val frames = rememberRecordFrames(covers.cover(art, PixelCoverSize.SLEEVE), LocalArgosyTheme.current.accent, shape)
        val step = rememberHeldTurn(spins, turning)
        Canvas(Modifier.fillMaxSize()) {
            val frame = frames.getOrNull(step()) ?: frames.firstOrNull() ?: return@Canvas
            val left = ((size.width - side * scale) / 2).roundToInt()
            drawImage(
                image = frame,
                dstOffset = IntOffset(left, left),
                dstSize = IntSize(side * scale, side * scale),
                filterQuality = FilterQuality.None
            )
            if (!isCd && side >= ARM_FITS_FROM) inPixels(scale) { arm(onRecord = turning) }
        }
    }
}

@Composable
private fun rememberHeldTurn(spins: Boolean, turning: Boolean): () -> Int {
    var step by remember { mutableIntStateOf(0) }
    val still = !spins || reducedMotion()
    LaunchedEffect(still, turning) {
        if (still) step = 0
        while (!still && turning) {
            delay(TURN_MS)
            step = (step + 1) % RECORD_STEPS
        }
    }
    return { step }
}

private fun DrawScope.arm(onRecord: Boolean) {
    val side = pixelWidth
    val fromX = side - PIVOT_SIDE / 2 - 1
    val fromY = (side * ARM_PIVOT).roundToInt()
    val toX = (side * if (onRecord) ARM_PLAY_ACROSS else ARM_REST_ACROSS).roundToInt()
    val toY = (side * ARM_DOWN).roundToInt()
    for (y in fromY..toY) {
        val x = fromX + (toX - fromX) * (y - fromY) / (toY - fromY)
        pixelRect(x - 2, y, 5, 1, RetroColors.ink)
        pixelRect(x - 1, y, 2, 1, RetroColors.white)
        pixelRect(x + 1, y, 1, 1, RetroColors.paperSeries)
    }
    pixelRound(fromX - PIVOT_SIDE / 2, fromY - PIVOT_SIDE / 2, PIVOT_SIDE, PIVOT_SIDE, 3, RetroColors.ink)
    pixelRound(fromX - PIVOT_SIDE / 2 + 1, fromY - PIVOT_SIDE / 2 + 1, PIVOT_SIDE - 2, PIVOT_SIDE - 2, 3, RetroColors.paperSeries)
    pixelRect(fromX - 1, fromY - 1, 3, 3, RetroColors.white)
    pixelRound(toX - HEAD_WIDTH / 2, toY, HEAD_WIDTH, HEAD_HEIGHT, 2, RetroColors.ink)
    pixelRect(toX - HEAD_WIDTH / 2 + 1, toY + 1, HEAD_WIDTH - 2, HEAD_HEIGHT - 2, RetroColors.white)
}

internal fun cdPixels(label: RecordLabel, side: Int, step: Int): IntArray {
    val radius = side / 2f
    val turn = step * 2 * PI / RECORD_STEPS
    val cosine = cos(turn).toFloat()
    val sine = sin(turn).toFloat()
    val hole = radius * CD_HOLE_SHARE
    return IntArray(side * side) { index ->
        val across = index % side - radius + 0.5f
        val down = index / side - radius + 0.5f
        val away = hypot(across, down)
        when {
            away > radius || away < hole -> 0
            away > radius - 1 || abs(away - radius * HUB_SHARE) < 1 || away < hole + CD_EDGE -> RetroColors.white.toArgb()
            else -> {
                val art = label.at((across * cosine + down * sine) / radius, (down * cosine - across * sine) / radius)
                lerp(Color(art), rainbowAt(across, down), RAINBOW).toArgb()
            }
        }
    }
}

private fun rainbowAt(across: Float, down: Float): Color {
    val share = (atan2(down, across) / (2 * PI.toFloat()) + 1f).mod(1f)
    return rainbow[(share * rainbow.size).toInt().coerceIn(rainbow.indices)]
}
