package com.nendo.argosy.debugtools.retro

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import java.io.File
import kotlin.math.roundToInt
import kotlin.random.Random

/**
 * One cover shrunk to the grid, with its grey version and the order the falling pixels fill it in.
 */
class PixelCover(val color: ImageBitmap, val grey: ImageBitmap) {
    val columns: Int = (color.width + CELL - 1) / CELL
    val rows: Int = (color.height + CELL - 1) / CELL
    val order: IntArray = pileOrder(columns, rows)

    companion object {
        const val CELL = 2

        fun load(file: File, maxWidth: Int, maxHeight: Int): PixelCover? {
            val source = BitmapFactory.decodeFile(file.path) ?: return null
            val scale = minOf(maxWidth / source.width.toFloat(), maxHeight / source.height.toFloat())
            val width = (source.width * scale).roundToInt().coerceAtLeast(1)
            val height = (source.height * scale).roundToInt().coerceAtLeast(1)
            val small = halved(source, width, height)
            return PixelCover(reduced(small, ::fewerColors), reduced(small, ::fourGreys))
        }
    }
}

private const val SPREAD = 5
private const val LEVELS = 6
private val bayer = intArrayOf(0, 8, 2, 10, 12, 4, 14, 6, 3, 11, 1, 9, 15, 7, 13, 5)
private val greys = intArrayOf(0xFF181626.toInt(), 0xFF484662.toInt(), 0xFF8280A0.toInt(), 0xFFC8C6DC.toInt())

/**
 * Column indices in the order pixels land: always a random column less than [SPREAD] above the lowest.
 */
fun pileOrder(columns: Int, rows: Int): IntArray {
    val random = Random(columns * 7919 + rows)
    val heights = IntArray(columns)
    return IntArray(columns * rows) {
        val lowest = heights.min()
        val open = heights.indices.filter { heights[it] < rows && heights[it] < lowest + SPREAD }
        open[random.nextInt(open.size)].also { heights[it]++ }
    }
}

private fun halved(source: Bitmap, width: Int, height: Int): Bitmap {
    var current = source
    while (current.width >= width * 2 && current.height >= height * 2) {
        current = Bitmap.createScaledBitmap(current, current.width / 2, current.height / 2, true)
    }
    return Bitmap.createScaledBitmap(current, width, height, true)
}

private fun reduced(source: Bitmap, pick: (pixel: Int, threshold: Float) -> Int): ImageBitmap {
    val pixels = IntArray(source.width * source.height)
    source.getPixels(pixels, 0, source.width, 0, 0, source.width, source.height)
    for (index in pixels.indices) {
        val x = index % source.width
        val y = index / source.width
        pixels[index] = pick(pixels[index], bayer[(y and 3) * 4 + (x and 3)] / 16f - 0.47f)
    }
    return Bitmap.createBitmap(pixels, source.width, source.height, Bitmap.Config.ARGB_8888).asImageBitmap()
}

private fun fewerColors(pixel: Int, threshold: Float): Int {
    fun channel(value: Int) =
        ((value / 255f * LEVELS + threshold * 0.6f).roundToInt().coerceIn(0, LEVELS) * 255f / LEVELS).roundToInt()
    return Color.rgb(channel(Color.red(pixel)), channel(Color.green(pixel)), channel(Color.blue(pixel)))
}

private fun fourGreys(pixel: Int, threshold: Float): Int {
    val light = (Color.red(pixel) * 0.3f + Color.green(pixel) * 0.59f + Color.blue(pixel) * 0.11f) / 255f
    return greys[(light * 3 + threshold * 0.55f).roundToInt().coerceIn(0, 3)]
}
