package com.nendo.argosy.ui.screens.music.retro

import android.graphics.Bitmap
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.toArgb
import com.nendo.argosy.ui.retro.PixelCover
import com.nendo.argosy.ui.retro.RetroColors
import com.nendo.argosy.ui.theme.loopingFloat
import com.nendo.argosy.ui.theme.reducedMotion
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

internal const val RECORD_STEPS = 24

private const val STEP_MS = 150
private const val LABEL_SHARE = 0.5f
private const val HOLE_RADIUS = 2.4f
private const val RINGS = 6
private const val SHINE_WIDTH = 0.28
private const val SHINE = 0.4f
private const val PLAIN_LIGHT = 0.35f

internal class RecordLabel(private val pixels: IntArray, private val side: Int) {
    fun at(across: Float, down: Float): Int = pixels[place(down) * side + place(across)]

    private fun place(share: Float): Int = ((share + 1) / 2 * side).toInt().coerceIn(0, side - 1)
}

private val vinyl = RetroColors.cardWell.toArgb()
private val groove = RetroColors.card.toArgb()
private val vinylShine = lerp(RetroColors.cardWell, RetroColors.paperSeries, SHINE).toArgb()
private val grooveShine = lerp(RetroColors.card, RetroColors.paperSeries, SHINE).toArgb()

internal fun recordPixels(label: RecordLabel, side: Int, step: Int): IntArray {
    val radius = side / 2f
    val labelRadius = radius * LABEL_SHARE
    val turn = step * 2 * PI / RECORD_STEPS
    val cosine = cos(turn).toFloat()
    val sine = sin(turn).toFloat()
    return IntArray(side * side) { index ->
        val across = index % side - radius + 0.5f
        val down = index / side - radius + 0.5f
        val away = hypot(across, down)
        when {
            away > radius || away < HOLE_RADIUS -> 0
            away < labelRadius ->
                label.at((across * cosine + down * sine) / labelRadius, (down * cosine - across * sine) / labelRadius)
            else -> vinylAt(across, down, (away - labelRadius) / (radius - labelRadius))
        }
    }
}

private fun vinylAt(across: Float, down: Float, share: Float): Int {
    val angle = abs(atan2(down.toDouble(), across.toDouble()) + PI / 4) % PI
    val shines = angle < SHINE_WIDTH || angle > PI - SHINE_WIDTH
    val inGroove = (share * RINGS * 2).toInt() % 2 == 1
    return when {
        inGroove -> if (shines) grooveShine else groove
        else -> if (shines) vinylShine else vinyl
    }
}

private fun labelOf(cover: PixelCover?, plain: Color): RecordLabel {
    if (cover == null) {
        val dark = plain.toArgb()
        val light = lerp(plain, RetroColors.white, PLAIN_LIGHT).toArgb()
        return RecordLabel(intArrayOf(dark, dark, light, light), 2)
    }
    val side = minOf(cover.width, cover.height)
    val pixels = IntArray(side * side)
    cover.color.asAndroidBitmap().getPixels(pixels, 0, side, 0, 0, side, side)
    return RecordLabel(pixels, side)
}

internal class DiscShape(val side: Int, val isCd: Boolean = false) {
    fun frame(label: RecordLabel, step: Int): ImageBitmap {
        val pixels = if (isCd) cdPixels(label, side, step) else recordPixels(label, side, step)
        return Bitmap.createBitmap(pixels, side, side, Bitmap.Config.ARGB_8888).asImageBitmap()
    }
}

private val sleeveRecord = DiscShape(SLEEVE_SIDE)

@Composable
internal fun rememberRecordFrames(cover: PixelCover?, plain: Color, shape: DiscShape = sleeveRecord): List<ImageBitmap> {
    var frames by remember(cover, plain, shape) { mutableStateOf(emptyList<ImageBitmap>()) }
    val still = reducedMotion()
    LaunchedEffect(cover, plain, shape, still) {
        val label = withContext(Dispatchers.Default) { labelOf(cover, plain) }
        val first = withContext(Dispatchers.Default) { shape.frame(label, 0) }
        frames = listOf(first)
        if (still) return@LaunchedEffect
        frames = listOf(first) + withContext(Dispatchers.Default) {
            (1 until RECORD_STEPS).map { step ->
                ensureActive()
                shape.frame(label, step)
            }
        }
    }
    return frames
}

@Composable
internal fun rememberRecordTurn(active: Boolean): () -> Int {
    if (!active || reducedMotion()) return { 0 }
    val turn by rememberInfiniteTransition(label = "retro-record").loopingFloat(
        initialValue = 0f,
        targetValue = RECORD_STEPS.toFloat(),
        animationSpec = infiniteRepeatable(tween(RECORD_STEPS * STEP_MS, easing = LinearEasing)),
        label = "retro-record"
    )
    val step by remember { derivedStateOf { turn.toInt() % RECORD_STEPS } }
    return { step }
}
