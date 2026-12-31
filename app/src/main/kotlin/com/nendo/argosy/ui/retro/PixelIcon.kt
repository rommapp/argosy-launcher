package com.nendo.argosy.ui.retro

import android.graphics.Bitmap
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.isSpecified
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.isSpecified
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import kotlin.math.roundToInt

private const val DRAWN_ALPHA = 0x60
private const val OPAQUE = 0xFF

/**
 * Draws [painter] in this space in pixels as large as the body text's, each either there or not. An
 * unspecified [tint] keeps the picture's own colors.
 */
fun Modifier.pixelated(painter: Painter, tint: Color): Modifier = drawWithCache {
    val step = textStep(density)
    val columns = (size.width / step).toInt()
    val rows = (size.height / step).toInt()
    if (columns < 1 || rows < 1) return@drawWithCache onDrawBehind {}
    val picture = painter.toPixels(columns, rows, layoutDirection)
    val left = ((size.width - columns * step) / 2).roundToInt()
    val top = ((size.height - rows * step) / 2).roundToInt()
    val filter = if (tint.isSpecified) ColorFilter.tint(tint) else null
    onDrawBehind {
        drawImage(
            image = picture,
            dstOffset = IntOffset(left, top),
            dstSize = IntSize(columns * step, rows * step),
            colorFilter = filter,
            filterQuality = FilterQuality.None
        )
    }
}

private fun Painter.toPixels(columns: Int, rows: Int, direction: LayoutDirection): ImageBitmap {
    val soft = ImageBitmap(columns, rows)
    val room = Size(columns.toFloat(), rows.toFloat())
    val drawn = fittedSize(room)
    CanvasDrawScope().draw(Density(1f), direction, Canvas(soft), room) {
        translate((room.width - drawn.width) / 2, (room.height - drawn.height) / 2) {
            with(this@toPixels) { draw(drawn) }
        }
    }
    val pixels = IntArray(columns * rows)
    soft.asAndroidBitmap().getPixels(pixels, 0, columns, 0, 0, columns, rows)
    for (index in pixels.indices) pixels[index] = hardened(pixels[index])
    return Bitmap.createBitmap(pixels, columns, rows, Bitmap.Config.ARGB_8888).asImageBitmap()
}

private fun Painter.fittedSize(room: Size): Size {
    val own = intrinsicSize
    if (!own.isSpecified || own.width <= 0f || own.height <= 0f) return room
    val scale = minOf(room.width / own.width, room.height / own.height)
    return Size(own.width * scale, own.height * scale)
}

internal fun hardened(pixel: Int): Int {
    val alpha = pixel ushr 24
    return if (alpha < DRAWN_ALPHA) 0 else (OPAQUE shl 24) or (pixel and 0xFFFFFF)
}
