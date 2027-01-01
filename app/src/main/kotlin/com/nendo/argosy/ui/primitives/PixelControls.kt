package com.nendo.argosy.ui.primitives

import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.lerp
import com.nendo.argosy.ui.retro.RetroColors
import com.nendo.argosy.ui.retro.alertFace
import com.nendo.argosy.ui.retro.frameStep
import com.nendo.argosy.ui.retro.inPixels
import com.nendo.argosy.ui.retro.pixelCursor
import com.nendo.argosy.ui.retro.pixelHeight
import com.nendo.argosy.ui.retro.pixelRect
import com.nendo.argosy.ui.retro.pixelRing
import com.nendo.argosy.ui.retro.pixelRound
import com.nendo.argosy.ui.retro.pixelWidth
import com.nendo.argosy.ui.retro.rememberRetroAccent
import com.nendo.argosy.ui.retro.textStep
import com.nendo.argosy.ui.theme.LocalArgosyTheme
import kotlin.math.roundToInt

private const val BAR_HEIGHT = 4
private const val CELL_WIDTH = 5
private const val CELL_GAP = 1
private const val CELL_HEIGHT = 8
private const val STRIPE = 4
private const val CORNER = 2
private const val FILLED_RING_OUTSET = 2
private const val SWITCH_INSET = 2
private const val SWITCH_KNOB_CORNER = 1
internal const val SWITCH_KNOB = 8

internal data class PixelButtonLook(val face: Color, val edge: Color, val ring: Color?)

@Composable
internal fun pixelButtonLook(focused: Boolean, filled: Boolean, alert: Boolean): PixelButtonLook {
    val theme = LocalArgosyTheme.current
    val shades = rememberRetroAccent()
    return when {
        filled -> PixelButtonLook(shades.ring[1], shades.deep, theme.textPrimary.takeIf { focused })
        focused && alert -> PixelButtonLook(alertFace(theme.isDark), theme.statusCritical, null)
        focused -> PixelButtonLook(shades.bar, shades.ring[1], null)
        else -> PixelButtonLook(theme.surfaceRaised, theme.hairlineHigh, null)
    }
}

@Composable
internal fun PixelButtonSurface(look: PixelButtonLook, modifier: Modifier, content: @Composable () -> Unit) {
    Box(
        modifier = modifier.drawBehind {
            inPixels(frameStep(density)) {
                look.ring?.let { pixelRing(it, FILLED_RING_OUTSET, thickness = 1) }
                pixelCursor(look.face, look.edge)
            }
        },
        contentAlignment = Alignment.Center
    ) { content() }
}

internal fun DrawScope.pixelBattery(share: Float, outline: Color, fill: Color) = inPixels(textStep(density)) {
    val body = pixelWidth - 1
    pixelRect(0, 0, body, 1, outline)
    pixelRect(0, pixelHeight - 1, body, 1, outline)
    pixelRect(0, 0, 1, pixelHeight, outline)
    pixelRect(body - 1, 0, 1, pixelHeight, outline)
    pixelRect(body, 2, 1, pixelHeight - 4, outline)
    pixelRect(2, 2, ((body - 4) * share.coerceIn(0f, 1f)).roundToInt().coerceAtLeast(1), pixelHeight - 4, fill)
}

internal data class PixelSwitchColors(val track: Color, val edge: Color, val knob: Color)

internal fun DrawScope.pixelSwitch(travel: Float, colors: PixelSwitchColors) = inPixels(frameStep(density)) {
    pixelRound(0, 0, pixelWidth, pixelHeight, CORNER, colors.edge)
    pixelRound(1, 1, pixelWidth - 2, pixelHeight - 2, CORNER, colors.track)
    val x = switchKnobLeft(travel, pixelWidth)
    pixelRound(x, SWITCH_INSET, SWITCH_KNOB, pixelHeight - 2 * SWITCH_INSET, SWITCH_KNOB_CORNER, colors.knob)
}

internal fun switchKnobLeft(travel: Float, trackWidth: Int): Int {
    val room = trackWidth - 2 * SWITCH_INSET - SWITCH_KNOB
    return SWITCH_INSET + (room * travel.coerceIn(0f, 1f)).roundToInt()
}

internal fun DrawScope.pixelSlider(fraction: Float, lit: Color, unlit: Color) = inPixels(frameStep(density)) {
    val top = (pixelHeight - CELL_HEIGHT) / 2
    val fill = (pixelWidth * fraction).roundToInt()
    for (x in 0 until pixelWidth step CELL_WIDTH + CELL_GAP) {
        val wide = minOf(CELL_WIDTH, pixelWidth - x)
        pixelRect(x, top, wide, CELL_HEIGHT, unlit)
        pixelRect(x, top, (fill - x).coerceIn(0, wide), CELL_HEIGHT, lit)
    }
}

internal fun DrawScope.pixelSpectrum(colors: List<Color>, marker: Color?, fraction: Float) =
    inPixels(frameStep(density)) {
        val top = (pixelHeight - CELL_HEIGHT) / 2
        val pitch = CELL_WIDTH + CELL_GAP
        val chosen = ((pixelWidth - 1) * fraction).roundToInt() / pitch * pitch
        for (x in 0 until pixelWidth step pitch) {
            val place = x.toFloat() / pixelWidth * (colors.size - 1)
            val color = lerp(colors[place.toInt()], colors[(place.toInt() + 1).coerceAtMost(colors.lastIndex)], place % 1f)
            val wide = minOf(CELL_WIDTH, pixelWidth - x)
            if (marker != null && x == chosen) pixelRect(x - 1, top - 2, wide + 2, CELL_HEIGHT + 4, marker)
            pixelRect(x, top, wide, CELL_HEIGHT, color)
        }
    }

internal fun DrawScope.pixelBusy(phase: Float, color: Color) = inPixels(frameStep(density)) {
    val block = ((minOf(pixelWidth, pixelHeight) - 2) / BUSY_BLOCKS).coerceAtLeast(1)
    val left = (pixelWidth - BUSY_BLOCKS * (block + 1) + 1) / 2
    val top = (pixelHeight - BUSY_BLOCKS * (block + 1) + 1) / 2
    val lit = (phase * busyPath.size).toInt().coerceAtMost(busyPath.size - 1)
    busyPath.forEachIndexed { index, (column, row) ->
        val behind = (lit - index).mod(busyPath.size)
        val strength = if (behind < BUSY_TRAIL) 1f - behind * BUSY_FADE else BUSY_REST
        pixelRect(left + column * (block + 1), top + row * (block + 1), block, block, color.copy(alpha = strength))
    }
}

private const val BUSY_BLOCKS = 3
private const val BUSY_TRAIL = 3
private const val BUSY_FADE = 0.25f
private const val BUSY_REST = 0.2f
private val busyPath = listOf(0 to 0, 1 to 0, 2 to 0, 2 to 1, 2 to 2, 1 to 2, 0 to 2, 0 to 1)

internal fun DrawScope.pixelBar(from: Float, to: Float, lit: Color, unlit: Color, stripes: Float?) =
    inPixels(frameStep(density)) {
        val top = ((pixelHeight - BAR_HEIGHT) / 2).coerceAtLeast(0)
        val left = (pixelWidth * from.coerceIn(0f, 1f)).roundToInt()
        val right = (pixelWidth * to.coerceIn(0f, 1f)).roundToInt()
        pixelRect(0, top, pixelWidth, BAR_HEIGHT, unlit)
        pixelRect(left, top, right - left, BAR_HEIGHT, lit)
        if (stripes != null) {
            val shift = (stripes * STRIPE * 2).toInt()
            for (x in left + shift until right step STRIPE * 2) {
                pixelRect(x, top, minOf(STRIPE, right - x), BAR_HEIGHT, unlit)
            }
        }
        pixelRect(left, top, right - left, 1, RetroColors.white.copy(alpha = LINE_ALPHA))
    }

private const val LINE_ALPHA = 0.5f
