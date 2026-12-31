package com.nendo.argosy.ui.retro

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import com.nendo.argosy.ui.theme.PixelLook
import com.nendo.argosy.ui.theme.reducedMotion
import kotlin.math.roundToInt

private const val WIPE_MS = 230
private const val WIPE_STEPS = 14

/**
 * How many rows of [rows] each half still hides when a page has [left] of its wipe to go.
 */
fun wipeRows(rows: Int, left: Float): Int = ((left * WIPE_STEPS).roundToInt() / WIPE_STEPS.toFloat() * rows / 2).roundToInt()

/**
 * Opens each new page of the 16-bit look from the middle, up and down. The console's bars stay in
 * view between two pages that both have them.
 */
@Composable
fun PixelWipe(route: String?) {
    if (!PixelLook.isOn || reducedMotion()) return
    var before by remember { mutableStateOf(route) }
    val hidden = remember(route) { Animatable(if (route == before) 0f else 1f) }
    val keepsBars = remember(route) { isRetroPage(route) && isRetroPage(before) }
    LaunchedEffect(route) {
        before = route
        hidden.animateTo(0f, tween(WIPE_MS, easing = LinearEasing))
    }
    if (hidden.value == 0f) return
    Canvas(Modifier.fillMaxSize()) {
        inPixels(pixelStep(size.width.roundToInt(), size.height.roundToInt())) {
            val top = if (keepsBars) RETRO_TOP_BAR_HEIGHT else 0
            val bottom = pixelHeight + 1 - if (keepsBars) RETRO_BOTTOM_BAR_HEIGHT else 0
            val rows = wipeRows(bottom - top, hidden.value)
            pixelRect(0, top, pixelWidth + 1, rows, Color.Black)
            pixelRect(0, bottom - rows, pixelWidth + 1, rows, Color.Black)
        }
    }
}
