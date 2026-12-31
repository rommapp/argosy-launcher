package com.nendo.argosy.ui.screens.music.retro

import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import com.nendo.argosy.domain.model.MusicArt
import com.nendo.argosy.ui.retro.PixelCoverSize
import com.nendo.argosy.ui.retro.PixelFont
import com.nendo.argosy.ui.retro.PixelLine
import com.nendo.argosy.ui.retro.PixelLines
import com.nendo.argosy.ui.retro.PixelMark
import com.nendo.argosy.ui.retro.RetroAccent
import com.nendo.argosy.ui.retro.RetroColors
import com.nendo.argosy.ui.retro.pixelCover
import com.nendo.argosy.ui.retro.pixelMark
import com.nendo.argosy.ui.retro.pixelRect
import com.nendo.argosy.ui.retro.pixelRound
import com.nendo.argosy.ui.retro.shadeAt
import kotlin.math.roundToInt

internal const val BODY_ROW = 15
internal const val BUTTON_HEIGHT = 18
internal const val BUTTON_PAD = 8
internal const val BUTTON_MARK_GAP = 5
internal const val BARS_WIDTH = 11

private const val HUES = 360
private const val PLAIN_SATURATION = 0.5f
private const val PLAIN_LUMINANCE = 0.09f
private const val PLAIN_PAD = 6
private const val EDGE_ALPHA = 0.35f
private const val SMALL_ROW = 10
private const val MOST_ROWS = 4
private const val KEPT_NAMES = 200
private const val TAG_HEIGHT = 11
private const val BAR_ROOM = 9

internal fun PixelLines.wrapped(text: String, font: PixelFont, width: Int, most: Int): List<PixelLine> =
    wrapWords(text, most) { line(it, font).width <= width }.map { fitting(it, font, width) }

internal fun plainSleeveColor(name: String): Color =
    shadeAt(name.hashCode().mod(HUES).toFloat(), PLAIN_SATURATION, PLAIN_LUMINANCE)

@Composable
internal fun Modifier.retroTaps(
    onHold: (x: Int, y: Int) -> Unit = { _, _ -> },
    onTap: (x: Int, y: Int) -> Unit
): Modifier {
    val currentOnHold by rememberUpdatedState(onHold)
    val currentOnTap by rememberUpdatedState(onTap)
    return pointerInput(Unit) {
        detectTapGestures(
            onLongPress = { at -> currentOnHold((at.x / density).toInt(), (at.y / density).toInt()) },
            onTap = { at -> currentOnTap((at.x / density).toInt(), (at.y / density).toInt()) }
        )
    }
}

internal fun DrawScope.playingBars(x: Int, y: Int, step: Int, color: Color) = repeat(3) { bar ->
    val tall = 2 + (step * (bar * 3 + 5) + bar * 4) % 8
    pixelRect(x + bar * 4, y + BAR_ROOM - tall, 3, tall, color)
}

internal class RetroButtonText(val name: PixelLine, val mark: PixelMark? = null) {
    val width: Int get() = name.width + if (mark != null) mark.width + BUTTON_MARK_GAP else 0
}

internal fun DrawScope.retroButton(x: Int, y: Int, width: Int, text: RetroButtonText, ring: Color?, accent: RetroAccent) {
    if (ring != null) pixelRound(x - 2, y - 2, width + 4, BUTTON_HEIGHT + 4, 4, ring)
    pixelRound(x, y, width, BUTTON_HEIGHT, 3, if (ring != null) accent.button else accent.well)
    val left = x + (width - text.width) / 2
    text.mark?.let { pixelMark(it, left, y + (BUTTON_HEIGHT - it.rows.size) / 2, RetroColors.white) }
    text.name.drawShadowed(this, left + text.width - text.name.width, y + 1, RetroColors.white)
}

internal class RetroSleevePainter(private val art: RetroSleeveArt, private val lines: PixelLines) {
    private val names = HashMap<Pair<String, Int>, List<PixelLine>>()

    private fun nameOn(name: String, side: Int): List<PixelLine> {
        if (names.size > KEPT_NAMES) names.clear()
        return names.getOrPut(name to side) {
            val font = if (side == SLEEVE_SIDE) PixelFont.BODY else PixelFont.LABEL
            lines.wrapped(name, font, side - 2 * PLAIN_PAD, MOST_ROWS)
        }
    }

    fun DrawScope.sleeve(picture: MusicArt?, name: String, x: Int, y: Int, side: Int) {
        pixelRect(x - 1, y - 1, side + 2, side + 2, RetroColors.well)
        val cover = art.cover(picture, if (side == SLEEVE_SIDE) PixelCoverSize.SLEEVE else PixelCoverSize.SLEEVE_SMALL)
        if (cover != null) {
            pixelCover(cover, x, y, grey = false, fill = null)
        } else {
            plain(name, x, y, side)
        }
        pixelRect(x, y, 1, side, RetroColors.white.copy(alpha = EDGE_ALPHA))
    }

    private fun DrawScope.plain(name: String, x: Int, y: Int, side: Int) {
        pixelRect(x, y, side, side, plainSleeveColor(name))
        val rows = nameOn(name, side)
        val pitch = if (side == SLEEVE_SIDE) BODY_ROW else SMALL_ROW
        val top = y + (side - rows.size * pitch) / 2
        rows.forEachIndexed { row, line ->
            line.drawShadowed(this, x + (side - line.width) / 2, top + row * pitch, RetroColors.white)
        }
    }

    fun DrawScope.tag(tag: String, x: Int, y: Int, side: Int) {
        val line = tagLine(tag, side - 4)
        pixelRect(x, y + side - TAG_HEIGHT, side, TAG_HEIGHT, RetroColors.track)
        line.drawTo(this, x + (side - line.width) / 2, y + side - TAG_HEIGHT + 2, RetroColors.white)
    }

    private fun tagLine(tag: String, width: Int): PixelLine =
        names.getOrPut(tag to -width) { listOf(lines.fitting(tag, PixelFont.LABEL, width)) }.first()

    fun DrawScope.record(frames: List<ImageBitmap>, x: Int, y: Int, step: Int) {
        if (frames.isEmpty()) return
        val scale = density.roundToInt()
        drawImage(
            image = frames[step.mod(frames.size)],
            dstOffset = IntOffset(x * scale, y * scale),
            dstSize = IntSize(SLEEVE_SIDE * scale, SLEEVE_SIDE * scale),
            filterQuality = FilterQuality.None
        )
    }
}
