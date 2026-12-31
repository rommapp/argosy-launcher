package com.nendo.argosy.ui.retro

import android.graphics.RenderEffect
import android.graphics.RuntimeShader
import android.os.Build
import androidx.annotation.ChecksSdkIntAtLeast
import androidx.annotation.RequiresApi
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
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
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.graphicsLayer
import com.nendo.argosy.ui.theme.PixelLook
import com.nendo.argosy.ui.theme.reducedMotion
import kotlin.math.roundToInt

private const val WIPE_MS = 230
private const val WIPE_STEPS = 14
private const val MOSAIC_STEPS = 8
private const val MOSAIC_GROWTH = 3

private const val MOSAIC_MS = 280

/**
 * How long the picture takes to break into blocks when a game starts, or 0 where it doesn't.
 */
@Composable
fun pixelMosaicMs(): Int = if (drawsMosaic() && !reducedMotion()) MOSAIC_MS else 0

@ChecksSdkIntAtLeast(api = Build.VERSION_CODES.TIRAMISU)
private fun drawsMosaic(): Boolean = PixelLook.isOn && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU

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

/**
 * Breaks this into bigger and bigger blocks while [active] in the 16-bit look, and puts it back
 * together after. A page that [clearsFirst] has moved its bars away by then. Android 12 and older
 * leave it whole.
 */
@Composable
fun Modifier.pixelMosaic(active: Boolean, clearsFirst: Boolean): Modifier {
    if (!drawsMosaic()) return this
    val broken by animateFloatAsState(
        targetValue = if (active && !reducedMotion()) 1f else 0f,
        animationSpec = tween(MOSAIC_MS, delayMillis = if (active && clearsFirst) RETRO_LEAVE_MS else 0, easing = LinearEasing),
        label = "pixel-mosaic"
    )
    return if (broken == 0f) this else mosaicOf((broken * MOSAIC_STEPS).roundToInt())
}

/**
 * How long the launch screen waits for the page under it to clear and break into blocks.
 */
@Composable
fun pixelLaunchDelayMs(): Int = pixelMosaicMs().let { if (it > 0) it + RETRO_LEAVE_MS else 0 }

/**
 * Puts this together from the blocks the page before it broke into, once [pixelLaunchDelayMs] is over.
 */
@Composable
fun Modifier.sharpensFromBlocks(): Modifier {
    val wait = pixelLaunchDelayMs()
    val broken = remember { Animatable(if (wait > 0) 1f else 0f) }
    LaunchedEffect(Unit) { broken.animateTo(0f, tween(MOSAIC_MS, delayMillis = wait, easing = LinearEasing)) }
    return if (!drawsMosaic() || broken.value == 0f) this else mosaicOf((broken.value * MOSAIC_STEPS).roundToInt())
}

@RequiresApi(Build.VERSION_CODES.TIRAMISU)
@Composable
private fun Modifier.mosaicOf(step: Int): Modifier {
    if (step == 0) return this
    val shader = remember { RuntimeShader(MOSAIC) }
    return graphicsLayer {
        val pixel = pixelStep(size.width.roundToInt(), size.height.roundToInt())
        shader.setFloatUniform("block", (pixel * (1 + step * MOSAIC_GROWTH)).toFloat())
        renderEffect = RenderEffect.createRuntimeShaderEffect(shader, "content").asComposeRenderEffect()
    }
}

private const val MOSAIC = """
uniform shader content;
uniform float block;
half4 main(float2 at) {
    return content.eval((floor(at / block) + 0.5) * block);
}
"""
