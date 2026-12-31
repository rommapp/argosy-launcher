package com.nendo.argosy.ui.retro

import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt

private const val GAUGE_HEIGHT = 10
private const val SCROLL_WIDTH = 4

/**
 * Places this at [x], [y] on the pixel grid, [width] by [height] grid pixels large, as a window.
 */
@Composable
fun Modifier.retroWindow(x: Int, y: Int, width: Int, height: Int): Modifier {
    val colors = rememberPixelWindowColors()
    return offset(x.dp, y.dp).size(width.dp, height.dp).drawBehind { pixelWindow(colors) }
}

/**
 * A progress bar of [width] grid pixels, ten tall. [share] goes from 0 to 1.
 */
fun DrawScope.retroGauge(x: Int, y: Int, width: Int, share: Float, light: Color, dark: Color) {
    pixelRound(x, y, width, GAUGE_HEIGHT, 3, RetroColors.well)
    pixelRect(x + 2, y + 2, width - 4, GAUGE_HEIGHT - 4, RetroColors.empty)
    val filled = ((width - 4) * share.coerceIn(0f, 1f)).roundToInt()
    pixelRect(x + 2, y + 2, filled, GAUGE_HEIGHT - 4, dark)
    pixelRect(x + 2, y + 2, filled, 3, light)
    pixelRect(x + 2, y + 2, filled, 1, RetroColors.white)
}

/**
 * Where a list of [count] rows stands, with [shown] of them visible from [first] on. A list that
 * fits draws nothing.
 */
fun DrawScope.retroScrollbar(x: Int, y: Int, height: Int, first: Int, shown: Int, count: Int, color: Color) {
    if (count <= shown || shown <= 0) return
    val thumb = (height * shown / count).coerceAtLeast(SCROLL_WIDTH)
    pixelRect(x, y, SCROLL_WIDTH, height, RetroColors.well)
    pixelRect(x, y + (height - thumb) * first.coerceIn(0, count - shown) / (count - shown), SCROLL_WIDTH, thumb, color)
}
