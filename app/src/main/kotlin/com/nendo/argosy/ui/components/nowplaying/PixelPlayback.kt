package com.nendo.argosy.ui.components.nowplaying

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import com.nendo.argosy.ui.retro.RetroColors
import com.nendo.argosy.ui.retro.frameStep
import com.nendo.argosy.ui.retro.inPixels
import com.nendo.argosy.ui.retro.pixelHeight
import com.nendo.argosy.ui.retro.pixelRect
import com.nendo.argosy.ui.retro.pixelWidth
import com.nendo.argosy.ui.retro.textStep
import com.nendo.argosy.ui.theme.generated.ComponentDefaults
import kotlin.math.roundToInt

private const val BLOCK = 6
private const val BLOCK_PITCH = 8
private const val BAR_GAP = 3
private const val BLOCK_ALPHA = 0.3f
private const val THUMB_WIDTH = 4
private const val LINE = 2

internal fun DrawScope.pixelEqualizer(levels: FloatArray, accent: Color) = inPixels(frameStep(density)) {
    if (levels.isEmpty()) return@inPixels
    val most = (pixelHeight * ComponentDefaults.NowPlaying.visualizerHeightRatio / BLOCK_PITCH).toInt()
    val color = accent.copy(alpha = BLOCK_ALPHA)
    levels.forEachIndexed { band, level ->
        val left = pixelWidth * band / levels.size
        val right = pixelWidth * (band + 1) / levels.size
        repeat((most * level).roundToInt()) { block ->
            pixelRect(left + BAR_GAP / 2, pixelHeight - BLOCK_PITCH * (block + 1), right - left - BAR_GAP, BLOCK, color)
        }
    }
}

internal fun DrawScope.pixelWave(progress: Float, loudness: FloatArray?, lit: Color, unlit: Color) = inPixels(textStep(density)) {
    val wide = pixelWidth
    val tall = pixelHeight
    val middle = tall / 2
    val thumb = ((wide - THUMB_WIDTH) * progress).roundToInt()
    pixelRect(0, middle - LINE / 2, wide, LINE, unlit)
    if (loudness != null && loudness.isNotEmpty()) {
        for (x in 0 until wide step LINE * 2) {
            val half = ((middle - 1) * loudness[x * loudness.size / wide]).roundToInt().coerceAtLeast(1)
            pixelRect(x, middle - half, LINE, half * 2, if (x <= thumb) lit else unlit)
        }
    }
    pixelRect(0, middle - LINE / 2, thumb, LINE, lit)
    pixelRect(thumb - 1, 0, THUMB_WIDTH + 2, tall, RetroColors.ink)
    pixelRect(thumb, 0, THUMB_WIDTH, tall, RetroColors.white)
}
