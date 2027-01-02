package com.nendo.argosy.ui.retro

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import com.nendo.argosy.domain.model.RetroCoverColors
import kotlin.math.roundToInt
import kotlin.random.Random

/**
 * One cover shrunk to the grid with few colors, and the same cover in four greys.
 */
class PixelCover(val color: ImageBitmap, val grey: ImageBitmap) {
    val width: Int get() = color.width
    val height: Int get() = color.height

    val pile: PixelPile by lazy { PixelPile(columns = cells(width), rows = cells(height)) }

    private fun cells(length: Int) = (length + PixelPile.CELL - 1) / PixelPile.CELL
}

/**
 * The room a cover gets on the grid. [cropped] fills it, and the others fit inside it.
 */
enum class PixelCoverSize(val width: Int, val height: Int, val colors: Int, val cropped: Boolean = false) {
    FOCUSED(140, 128, 48),
    RESTING(104, 92, 48),
    TALL_FOCUSED(236, 236, 48),
    TALL_RESTING(164, 162, 48),
    TILE(48, 44, 32),
    TILE_MEDIUM(65, 60, 32),
    TILE_LARGE(98, 90, 48),
    TILE_HUGE(149, 136, 48),
    THUMB(14, 14, 12, cropped = true),
    SLOT(104, 78, 32, cropped = true),
    SLEEVE(96, 96, 48, cropped = true),
    SLEEVE_SMALL(64, 64, 32, cropped = true),
    SLEEVE_MEDIUM(80, 80, 32, cropped = true),
    SLEEVE_LARGE(120, 120, 48, cropped = true),
    SLEEVE_HUGE(184, 184, 48, cropped = true),
    BOOK_TINY(54, 81, 32, cropped = true),
    BOOK_SMALL(64, 96, 32, cropped = true),
    BOOK(72, 108, 48, cropped = true),
    BOOK_MEDIUM(96, 144, 48, cropped = true),
    BOOK_LARGE(85, 128, 48, cropped = true),
    BOOK_TALL(112, 168, 48, cropped = true),
    BOOK_HUGE(131, 196, 48, cropped = true),
    SCENE(320, 144, 48, cropped = true)
}

/**
 * The order falling pixels fill a cover in: each lands on a random column less than [SPREAD] above
 * the lowest one.
 */
class PixelPile(val columns: Int, val rows: Int) {
    val order: IntArray = pileOrder(columns, rows)

    companion object {
        const val CELL = 2
        const val SPREAD = 5
    }
}

fun pileOrder(columns: Int, rows: Int): IntArray {
    val random = Random(columns * 7919 + rows)
    val heights = IntArray(columns)
    val open = IntArray(columns)
    return IntArray(columns * rows) {
        val lowest = heights.min()
        var choices = 0
        for (column in heights.indices) {
            if (heights[column] < rows && heights[column] < lowest + PixelPile.SPREAD) open[choices++] = column
        }
        open[random.nextInt(choices)].also { heights[it]++ }
    }
}

private val bayer = intArrayOf(0, 8, 2, 10, 12, 4, 14, 6, 3, 11, 1, 9, 15, 7, 13, 5)
private val greys = intArrayOf(0xFF181626.toInt(), 0xFF484662.toInt(), 0xFF8280A0.toInt(), 0xFFC8C6DC.toInt())
private const val COLOR_DITHER = 22f
private const val GREY_DITHER = 0.55f
private const val GREY_GAMMA = 0.72

private fun threshold(index: Int, width: Int): Float =
    bayer[(index / width and 3) * 4 + (index % width and 3)] / 16f - 0.47f

/**
 * [source] drawn for [size] with no more than [colors]. A see-through part of the picture shows the
 * card color behind it.
 */
fun pixelCoverOf(source: Bitmap, size: PixelCoverSize, colors: RetroCoverColors): PixelCover {
    val small = shrunk(source, size)
    val pixels = IntArray(small.width * small.height)
    small.getPixels(pixels, 0, small.width, 0, 0, small.width, small.height)
    val color = colors.limit?.let { fromPalette(pixels, small.width, minOf(it, size.colors)) } ?: pixels
    val grey = IntArray(pixels.size) { greyOf(pixels[it], threshold(it, small.width)) }
    return PixelCover(bitmapOf(color, small.width, small.height), bitmapOf(grey, small.width, small.height))
}

private fun fromPalette(pixels: IntArray, width: Int, colors: Int): IntArray {
    val palette = medianCut(pixels, colors)
    return IntArray(pixels.size) { nearest(palette, nudged(pixels[it], threshold(it, width) * COLOR_DITHER)) }
}

private fun bitmapOf(pixels: IntArray, width: Int, height: Int): ImageBitmap =
    Bitmap.createBitmap(pixels, width, height, Bitmap.Config.ARGB_8888).asImageBitmap()

private fun shrunk(source: Bitmap, size: PixelCoverSize): Bitmap {
    val widthRatio = size.width / source.width.toFloat()
    val heightRatio = size.height / source.height.toFloat()
    val scale = if (size.cropped) maxOf(widthRatio, heightRatio) else minOf(widthRatio, heightRatio)
    val width = (source.width * scale).roundToInt().coerceAtLeast(1)
    val height = (source.height * scale).roundToInt().coerceAtLeast(1)
    var current = source
    while (current.width >= width * 2 && current.height >= height * 2) {
        current = Bitmap.createScaledBitmap(current, current.width / 2, current.height / 2, true)
    }
    val outWidth = if (size.cropped) size.width else width
    val outHeight = if (size.cropped) size.height else height
    val out = Bitmap.createBitmap(outWidth, outHeight, Bitmap.Config.ARGB_8888)
    val left = (outWidth - width) / 2
    val top = if (size.cropped) (outHeight - height) / 3 else 0
    Canvas(out).apply {
        drawColor(CARD_BEHIND)
        drawBitmap(current, null, Rect(left, top, left + width, top + height), Paint(Paint.FILTER_BITMAP_FLAG))
    }
    return out
}

private const val CARD_BEHIND = 0xFF120F1B.toInt()

private fun nudged(pixel: Int, by: Float): Int = Color.rgb(
    (Color.red(pixel) + by).roundToInt().coerceIn(0, 255),
    (Color.green(pixel) + by).roundToInt().coerceIn(0, 255),
    (Color.blue(pixel) + by).roundToInt().coerceIn(0, 255)
)

private fun greyOf(pixel: Int, threshold: Float): Int {
    val light = (Color.red(pixel) * 0.3 + Color.green(pixel) * 0.59 + Color.blue(pixel) * 0.11) / 255
    return greys[(Math.pow(light, GREY_GAMMA) * 3 + threshold * GREY_DITHER).roundToInt().coerceIn(0, 3)]
}

private fun nearest(palette: IntArray, pixel: Int): Int {
    var best = palette[0]
    var bestDistance = Int.MAX_VALUE
    for (candidate in palette) {
        val red = Color.red(candidate) - Color.red(pixel)
        val green = Color.green(candidate) - Color.green(pixel)
        val blue = Color.blue(candidate) - Color.blue(pixel)
        val distance = red * red + green * green + blue * blue
        if (distance < bestDistance) {
            bestDistance = distance
            best = candidate
        }
    }
    return best
}

/**
 * At most [count] colors that stand in for [pixels].
 */
fun medianCut(pixels: IntArray, count: Int): IntArray {
    val boxes = mutableListOf(pixels.copyOf())
    while (boxes.size < count) {
        val index = boxes.indices.filter { boxes[it].size > 1 }.maxByOrNull { widestRange(boxes[it]) * boxes[it].size.toLong() }
            ?: break
        val box = boxes[index]
        if (widestRange(box) == 0) break
        val shift = widestChannel(box)
        val sorted = box.sortedBy { it shr shift and 0xFF }.toIntArray()
        boxes[index] = sorted.copyOfRange(0, sorted.size / 2)
        boxes += sorted.copyOfRange(sorted.size / 2, sorted.size)
    }
    return IntArray(boxes.size) { average(boxes[it]) }
}

private val channelShifts = intArrayOf(16, 8, 0)

private fun rangeOf(box: IntArray, shift: Int): Int {
    var low = 255
    var high = 0
    for (pixel in box) {
        val value = pixel shr shift and 0xFF
        if (value < low) low = value
        if (value > high) high = value
    }
    return high - low
}

private fun widestRange(box: IntArray): Int = channelShifts.maxOf { rangeOf(box, it) }

private fun widestChannel(box: IntArray): Int = channelShifts.maxBy { rangeOf(box, it) }

private fun average(box: IntArray): Int {
    val sums = channelShifts.map { shift -> box.sumOf { (it shr shift and 0xFF).toLong() } / box.size }
    return Color.rgb(sums[0].toInt(), sums[1].toInt(), sums[2].toInt())
}
