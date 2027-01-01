package com.nendo.argosy.ui.retro

import android.graphics.Bitmap
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.nendo.argosy.domain.model.PatternGrid
import com.nendo.argosy.domain.model.PatternInk
import com.nendo.argosy.domain.model.RetroBackdropKind
import com.nendo.argosy.ui.theme.PixelLook
import com.nendo.argosy.ui.theme.backdrop.BackdropRole
import com.nendo.argosy.ui.theme.backdrop.surfaceBackdrop
import com.nendo.argosy.ui.theme.loopingFloat
import com.nendo.argosy.ui.theme.reducedMotion
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.roundToInt

private const val TILE = 64
private const val CELL = 32
private const val MIDDLE = 15.5f
private const val MS_PER_PIXEL = 34
private const val FADE_MS = 270
private const val FADE_STEPS = 5

/**
 * [target], reached from the previous skin in a few flat steps.
 */
@Composable
fun rememberFadedSkin(target: RetroSkin): RetroSkin {
    var from by remember { mutableStateOf(target) }
    var to by remember { mutableStateOf(target) }
    val progress = remember { Animatable(1f) }
    val still = reducedMotion()
    LaunchedEffect(target) {
        if (target == to) return@LaunchedEffect
        from = to
        to = target
        progress.snapTo(if (still) 1f else 0f)
        if (!still) progress.animateTo(1f, tween(FADE_MS, easing = LinearEasing))
    }
    val step by remember { derivedStateOf { (progress.value * FADE_STEPS).roundToInt() } }
    return remember(from, to, step) { from.towards(to, step / FADE_STEPS.toFloat()) }
}

private fun RetroSkin.towards(other: RetroSkin, share: Float): RetroSkin = if (share >= 1f) other else RetroSkin(
    bright = lerp(bright, other.bright, share),
    shell = lerp(shell, other.shell, share),
    low = lerp(low, other.low, share),
    ink = lerp(ink, other.ink, share),
    ground = lerp(ground, other.ground, share),
    pattern = lerp(pattern, other.pattern, share),
    patternHigh = lerp(patternHigh, other.patternHigh, share),
    motif = other.motif,
    stripe = other.stripe,
    drawn = other.drawn
)

/**
 * What the player chose to have behind a page on which [gameId] is selected.
 */
@Composable
fun RetroBackdrop(skin: RetroSkin, gameId: Long?) = when (PixelLook.config.backdrop) {
    RetroBackdropKind.PATTERN -> DriftingPattern(skin)
    RetroBackdropKind.GAME_ART -> {
        DriftingPattern(skin)
        RetroGameArt(gameId)
    }
    RetroBackdropKind.THEME -> Box(Modifier.fillMaxSize().surfaceBackdrop(BackdropRole.CONTENT))
}

@Composable
internal fun DriftingPattern(skin: RetroSkin, modifier: Modifier = Modifier) {
    val tile = rememberPatternTile(skin)
    key(tile.width) {
        val side = tile.width
        val drift by rememberInfiniteTransition(label = "retro-drift").loopingFloat(
            initialValue = 0f,
            targetValue = side.toFloat(),
            animationSpec = infiniteRepeatable(tween(side * MS_PER_PIXEL, easing = LinearEasing)),
            label = "retro-drift"
        )
        val shift by remember { derivedStateOf { drift.toInt() % side } }
        BoxWithConstraints(modifier.fillMaxSize().clipToBounds()) {
            val width = maxWidth + side.dp
            val height = maxHeight + side.dp
            Canvas(
                Modifier
                    .wrapContentSize(Alignment.TopStart, unbounded = true)
                    .size(width, height)
                    .graphicsLayer {
                        translationX = -shift * density
                        translationY = (shift - side) * density
                    }
            ) {
                val step = density.roundToInt()
                for (y in 0 until pixelHeight step side) for (x in 0 until pixelWidth step side) {
                    drawImage(
                        image = tile,
                        dstOffset = IntOffset(x * step, y * step),
                        dstSize = IntSize(side * step, side * step),
                        filterQuality = FilterQuality.None
                    )
                }
            }
        }
    }
}

@Composable
internal fun rememberPatternTile(skin: RetroSkin): ImageBitmap =
    remember(skin.motif, skin.drawn, skin.ground, skin.pattern, skin.patternHigh) {
        skin.drawn?.let { drawnTile(skin, it) } ?: patternTile(skin)
    }

private fun drawnTile(skin: RetroSkin, grid: PatternGrid): ImageBitmap {
    val side = grid.period * ((TILE + grid.period - 1) / grid.period)
    val pixels = IntArray(side * side) { index ->
        val spot = grid.spotAt(index % side, index / side)
        val shade = if (spot?.copy == 0) skin.patternHigh else skin.pattern
        when (spot?.ink) {
            null, PatternInk.BACK -> skin.ground
            PatternInk.HALF -> lerp(skin.ground, shade, 0.5f)
            PatternInk.SHAPE -> shade
        }.toArgb()
    }
    return Bitmap.createBitmap(pixels, side, side, Bitmap.Config.ARGB_8888).asImageBitmap()
}

internal fun ImageBitmap.scaledTo(step: Int): ImageBitmap =
    Bitmap.createScaledBitmap(asAndroidBitmap(), width * step, height * step, false).asImageBitmap()

private fun patternTile(skin: RetroSkin): ImageBitmap {
    val pixels = IntArray(TILE * TILE) { index ->
        val x = index % TILE
        val y = index / TILE
        val odd = (x / CELL + y / CELL) % 2 == 1
        patternAt(skin, x, y, odd).toArgb()
    }
    return Bitmap.createBitmap(pixels, TILE, TILE, Bitmap.Config.ARGB_8888).asImageBitmap()
}

private fun patternAt(skin: RetroSkin, x: Int, y: Int, odd: Boolean): Color {
    val acrossCell = x % CELL
    val downCell = y % CELL
    if (skin.motif == RetroMotif.CUBES) return cubeAt(skin, acrossCell, downCell)
    val across = abs(acrossCell - MIDDLE)
    val down = abs(downCell - MIDDLE)
    val drawn = when (skin.motif) {
        RetroMotif.RINGS -> hypot(across, down).let { it > 9 && it < 13 }
        RetroMotif.DOTS -> hypot(across, down) < if (odd) 8 else 4
        RetroMotif.PLUS -> if (odd) (across < 3 || down < 3) && maxOf(across, down) < 10 else across + down < 5
        RetroMotif.TRIANGLES -> downCell in 7..25 && across < (if (odd) downCell - 6 else 26 - downCell) / 1.8f
        RetroMotif.BARS, RetroMotif.CUBES -> (x + y) % CELL < 12
    }
    return when {
        !drawn -> skin.ground
        odd -> skin.pattern
        else -> skin.patternHigh
    }
}

private fun cubeAt(skin: RetroSkin, x: Int, y: Int): Color {
    val across = abs(x - MIDDLE)
    val slope = (15 - across) / 2
    return when {
        across + 2 * abs(y - 8.5f) < 15 -> skin.patternHigh
        x < 16 && across < 14 && y in 9..26 && y - 9 > slope - 1 && y < 17 + slope -> skin.pattern
        else -> skin.ground
    }
}
