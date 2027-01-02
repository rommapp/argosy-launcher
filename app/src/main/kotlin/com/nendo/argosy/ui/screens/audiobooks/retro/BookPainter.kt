package com.nendo.argosy.ui.screens.audiobooks.retro

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.lerp
import com.nendo.argosy.ui.retro.LocalPixelLines
import com.nendo.argosy.ui.retro.PixelCover
import com.nendo.argosy.ui.retro.PixelCoverSize
import com.nendo.argosy.ui.retro.PixelCoverStore
import com.nendo.argosy.ui.retro.PixelFont
import com.nendo.argosy.ui.retro.PixelLine
import com.nendo.argosy.ui.retro.PixelLines
import com.nendo.argosy.ui.retro.PixelMark
import com.nendo.argosy.ui.retro.RetroColors
import com.nendo.argosy.ui.retro.pixelCover
import com.nendo.argosy.ui.retro.pixelMark
import com.nendo.argosy.ui.retro.pixelRect
import com.nendo.argosy.ui.retro.pixelRound
import com.nendo.argosy.ui.retro.rememberPixelCoverStore
import com.nendo.argosy.ui.screens.audiobooks.BookUi
import com.nendo.argosy.ui.screens.music.retro.plainSleeveColor
import com.nendo.argosy.ui.screens.music.retro.wrapped
import android.graphics.Color as AndroidColor

private const val RING = 4
private const val PLAIN_PAD = 6
private const val MOST_TITLE_ROWS = 5
private const val EDGE_ALPHA = 0.35f
private const val HINGE_ALPHA = 0.35f
private const val SPINE_BAND = 6
private const val SPINE_ROOM = 13
private const val LABEL_PITCH = 9
private const val BODY_THICKNESS = 13
private const val BODY_RISE = 3
private const val LABEL_RISE = 1
private const val MOST_SPINE_ROWS = 3
private const val RIBBON_UP = 6
private const val LEAST_SATURATION = 0.35f
private const val LEAST_VALUE = 0.22f
private const val MOST_VALUE = 0.5f
private const val LIGHT_SIDE = 0.22f
private const val DARK_SIDE = 0.35f
private const val PRINT = 0.72f
private const val KEPT_SPINES = 300

private class SpineText(val rows: List<PixelLine>)

internal class BookPainter(private val store: PixelCoverStore, private val lines: PixelLines) {
    private val colors = HashMap<PixelCover, Color>()
    private val spines = HashMap<Triple<String, Int, Int>, SpineText>()

    fun prepare(book: BookUi, size: PixelCoverSize) {
        book.coverUrl?.let { store.prepareRemote(it, it, size) }
    }

    private fun faceColor(book: BookUi): Color {
        val cover = store.cover(book.coverUrl, PixelCoverSize.THUMB) ?: return plainSleeveColor(book.title)
        return colors.getOrPut(cover) { spineColorOf(cover) }
    }

    fun DrawScope.front(book: BookUi, x: Int, y: Int, size: PixelCoverSize, ring: Color?) {
        val width = size.width
        val height = size.height
        if (ring != null) pixelRound(x - RING, y - RING, width + PAGES_DEPTH + 2 * RING, height + RING, 3, ring)
        pixelRect(x - 1, y - 1, width + PAGES_DEPTH + 1, height + 1, RetroColors.well)
        pixelRect(x + width, y + 2, PAGES_DEPTH - 1, height - 2, RetroColors.paperSeries)
        for (line in y + 4 until y + height step 3) pixelRect(x + width, line, PAGES_DEPTH - 1, 1, RetroColors.hint)
        val cover = store.cover(book.coverUrl, size)
        if (cover != null) pixelCover(cover, x, y, grey = false, fill = null) else plain(book, x, y, size)
        pixelRect(x, y, 1, height, RetroColors.white.copy(alpha = EDGE_ALPHA))
        pixelRect(x + 4, y, 1, height, RetroColors.ink.copy(alpha = HINGE_ALPHA))
    }

    private fun DrawScope.plain(book: BookUi, x: Int, y: Int, size: PixelCoverSize) {
        pixelRect(x, y, size.width, size.height, plainSleeveColor(book.title))
        val rows = lines.wrapped(book.title, PixelFont.LABEL, size.width - 2 * PLAIN_PAD, MOST_TITLE_ROWS)
        rows.forEachIndexed { row, line ->
            line.drawShadowed(this, x + (size.width - line.width) / 2, y + size.height / 4 + row * LABEL_PITCH, RetroColors.white)
        }
    }

    fun DrawScope.spine(book: BookUi, x: Int, bottom: Int, width: Int, height: Int) {
        val y = bottom - height
        val face = faceColor(book)
        val print = lerp(face, RetroColors.white, PRINT)
        pixelRect(x, y, width, height, RetroColors.ink)
        pixelRect(x + 1, y + 1, width - 2, height - 1, face)
        pixelRect(x + 1, y + 1, 2, height - 1, lerp(face, RetroColors.white, LIGHT_SIDE))
        pixelRect(x + width - 3, y + 1, 2, height - 1, lerp(face, RetroColors.ink, DARK_SIDE))
        for (band in listOf(y + SPINE_BAND, y + height - 2 * SPINE_BAND)) {
            pixelRect(x + 1, band, width - 2, 2, print)
            pixelRect(x + 1, band + 4, width - 2, 1, print)
        }
        title(book, x, y, width, height, print)
        if (book.isStarted) {
            pixelRect(x + 4, y - RIBBON_UP, 5, RIBBON_UP + 2, RetroColors.ink)
            pixelRect(x + 5, y - RIBBON_UP + 1, 3, RIBBON_UP + 1, RetroColors.low)
        }
        if (book.isFinished) {
            pixelMark(PixelMark.STAR, x + (width - PixelMark.STAR.width) / 2, y - PixelMark.STAR.rows.size - 2, RetroColors.signal)
        }
    }

    private fun DrawScope.title(book: BookUi, x: Int, y: Int, width: Int, height: Int, print: Color) {
        val room = height - 2 * SPINE_ROOM
        val rows = spineText(spineTitle(book), width, room).rows
        val isBody = rows.first().font == PixelFont.BODY
        val thickness = if (isBody) BODY_THICKNESS else rows.size * LABEL_PITCH
        val right = x + (width + thickness) / 2
        rows.forEachIndexed { row, line ->
            val top = y + SPINE_ROOM + (room - line.width) / 2
            val across = right - row * LABEL_PITCH
            rotate(degrees = 90f, pivot = Offset(across * density, top * density)) {
                line.drawShadowed(this, across, top - if (isBody) BODY_RISE else LABEL_RISE, print)
            }
        }
    }

    private fun spineText(title: String, width: Int, room: Int): SpineText {
        if (spines.size > KEPT_SPINES) spines.clear()
        return spines.getOrPut(Triple(title, width, room)) {
            val whole = lines.line(title, PixelFont.BODY)
            if (whole.width <= room) return@getOrPut SpineText(listOf(whole))
            val most = ((width - 4) / LABEL_PITCH).coerceIn(1, MOST_SPINE_ROWS)
            SpineText(lines.wrapped(title, PixelFont.LABEL, room, most))
        }
    }
}

private fun spineColorOf(cover: PixelCover): Color {
    val pixels = IntArray(cover.width * cover.height)
    cover.color.asAndroidBitmap().getPixels(pixels, 0, cover.width, 0, 0, cover.width, cover.height)
    val hsv = FloatArray(3)
    val sums = FloatArray(3)
    var weights = 0f
    pixels.forEach { pixel ->
        AndroidColor.colorToHSV(pixel, hsv)
        val weight = hsv[1] * hsv[2] + 0.01f
        sums[0] += AndroidColor.red(pixel) * weight
        sums[1] += AndroidColor.green(pixel) * weight
        sums[2] += AndroidColor.blue(pixel) * weight
        weights += weight
    }
    val mean = AndroidColor.rgb((sums[0] / weights).toInt(), (sums[1] / weights).toInt(), (sums[2] / weights).toInt())
    AndroidColor.colorToHSV(mean, hsv)
    return Color.hsv(hsv[0], hsv[1].coerceAtLeast(LEAST_SATURATION), hsv[2].coerceIn(LEAST_VALUE, MOST_VALUE))
}

@Composable
internal fun rememberBookPainter(): BookPainter {
    val store = rememberPixelCoverStore()
    val lines = LocalPixelLines.current
    return remember(store, lines) { BookPainter(store, lines) }
}
