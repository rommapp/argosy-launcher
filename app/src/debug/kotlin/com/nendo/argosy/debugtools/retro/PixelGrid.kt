package com.nendo.argosy.debugtools.retro

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density

const val GRID_HEIGHT = 360

/**
 * Device pixels per grid pixel, always a whole number.
 */
fun pixelStep(widthPx: Int, heightPx: Int): Int = (minOf(widthPx, heightPx) / GRID_HEIGHT).coerceAtLeast(1)

/**
 * Makes one dp one grid pixel, so whole dp values land on whole device pixels.
 */
@Composable
fun PixelGrid(modifier: Modifier = Modifier, content: @Composable BoxScope.() -> Unit) {
    BoxWithConstraints(modifier.fillMaxSize()) {
        val step = pixelStep(constraints.maxWidth, constraints.maxHeight)
        CompositionLocalProvider(LocalDensity provides Density(step.toFloat(), 1f)) {
            Box(Modifier.fillMaxSize(), content = content)
        }
    }
}

fun DrawScope.pixelRect(x: Int, y: Int, width: Int, height: Int, color: Color) {
    if (width <= 0 || height <= 0) return
    drawRect(color, Offset(x * density, y * density), Size(width * density, height * density))
}

private val cornerCuts = mapOf(
    0 to intArrayOf(),
    2 to intArrayOf(2, 1),
    3 to intArrayOf(3, 1, 1),
    4 to intArrayOf(4, 2, 1, 1)
)

/**
 * A rectangle whose corners step in by whole grid pixels.
 */
fun DrawScope.pixelRound(x: Int, y: Int, width: Int, height: Int, corner: Int, color: Color) {
    val cuts = cornerCuts.getValue(corner)
    pixelRect(x, y + cuts.size, width, height - 2 * cuts.size, color)
    cuts.forEachIndexed { row, cut ->
        pixelRect(x + cut, y + row, width - 2 * cut, 1, color)
        pixelRect(x + cut, y + height - 1 - row, width - 2 * cut, 1, color)
    }
}

object RetroColors {
    val ink = Color(0xFF0B0A1C)
    val edge = Color(0xFF8B9BE0)
    val white = Color.White
    val text = Color(0xFFCDD5FB)
    val dim = Color(0xFF8494DC)
    val gold = Color(0xFFFFD23C)
    val focus = Color(0xFF2F76C8)
    val ring = Color(0xFF7FD6FF)
    val shadow = Color.Black
    val windowBands = listOf(
        Color(0xFF16298C), Color(0xFF152783), Color(0xFF13247A), Color(0xFF122171),
        Color(0xFF101E67), Color(0xFF0F1B5E), Color(0xFF0D1854), Color(0xFF0C154B)
    )
    val shell = Color(0xFFCFCBDC)
    val shellLight = Color(0xFFF4F2FA)
    val shellLow = Color(0xFF9B95B0)
    val shellDark = Color(0xFF4B4560)
    val ground = Color(0xFF120E22)
}

fun Modifier.pixelWindow(): Modifier = drawBehind {
    val width = (size.width / density).toInt()
    val height = (size.height / density).toInt()
    pixelRound(0, 0, width, height, 4, RetroColors.ink)
    pixelRound(1, 1, width - 2, height - 2, 4, RetroColors.white)
    pixelRound(3, 3, width - 6, height - 6, 3, RetroColors.edge)
    pixelRound(4, 4, width - 8, height - 8, 3, RetroColors.windowBands[4])
    val inner = height - 12
    val bands = RetroColors.windowBands
    for (row in 0 until inner step BAND_STEP) {
        val band = bands[(row * bands.size / inner).coerceAtMost(bands.lastIndex)]
        pixelRect(5, 6 + row, width - 10, minOf(BAND_STEP, inner - row), band)
    }
}

private const val BAND_STEP = 4
