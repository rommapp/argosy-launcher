package com.nendo.argosy.data.cache

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/**
 * Counts the lines of small text in a picture without reading them. [lineCount] takes ARGB pixels,
 * row-major, with a long side of about [ANALYSIS_LONG_SIDE]. A line is a run of letter-sized shapes
 * of one height, stroke width and brightness on a shared baseline. Large logos are not counted.
 */
object TextLineDetector {

    const val ANALYSIS_LONG_SIDE = 800

    private const val CONTRAST = 30f
    private const val EDGE_CONTRAST = 45.0
    private const val MIN_HEIGHT = 7
    private const val MAX_HEIGHT_RATIO = 0.08f
    private const val MAX_BRIGHTNESS_SPREAD = 26.0
    private const val MIN_AREA = 6
    private const val MAX_WIDTH_RATIO = 4
    private const val MIN_FILL = 0.12f
    private const val SOLID_FILL = 0.92f
    private const val MAX_STROKE_RATIO = 0.42
    private const val MIN_LETTERS = 4
    private const val MAX_GAP_RATIO = 0.9f
    private const val MAX_HEIGHT_CHANGE = 1.7f
    private const val MAX_STROKE_CHANGE = 1.8
    private const val MAX_BRIGHTNESS_CHANGE = 36.0
    private const val MIN_ROW_OVERLAP = 0.6f
    private const val MIN_RUN_RATIO = 2.2f
    private const val LEVEL_TOLERANCE = 0.18f
    private const val MIN_LEVEL_SHARE = 0.65f
    private const val MIN_OTHER_LEVEL_SHARE = 0.4f
    private val NEIGHBOURHOOD_DIVISORS = intArrayOf(24, 8)

    fun lineCount(pixels: IntArray, width: Int, height: Int): Int {
        if (width <= 0 || height <= 0 || pixels.size < width * height) return 0
        val picture = Picture(width, height, FloatArray(width * height) { luma(pixels[it]) })
        return NEIGHBOURHOOD_DIVISORS.sumOf { divisor ->
            val radius = max(1, height / divisor)
            linesIn(picture.letters(radius, sign = 1f)) + linesIn(picture.letters(radius, sign = -1f))
        }
    }

    private fun luma(pixel: Int): Float =
        0.299f * ((pixel shr 16) and 0xFF) + 0.587f * ((pixel shr 8) and 0xFF) + 0.114f * (pixel and 0xFF)

    private class Letter(
        val left: Int,
        val top: Int,
        val right: Int,
        val bottom: Int,
        val brightness: Double,
        val stroke: Double
    ) {
        val height: Int get() = bottom - top + 1
    }

    private class Picture(val width: Int, val height: Int, val luma: FloatArray) {
        private val stride = width + 1
        private val sums = DoubleArray(stride * (height + 1)).also { sums ->
            for (y in 0 until height) for (x in 0 until width) {
                sums[(y + 1) * stride + x + 1] = luma[y * width + x] + sums[y * stride + x + 1] +
                    sums[(y + 1) * stride + x] - sums[y * stride + x]
            }
        }

        fun letters(radius: Int, sign: Float): List<Letter> {
            val open = standsOut(radius, sign)
            val inShape = open.copyOf()
            val stack = IntArray(width * height)
            val found = mutableListOf<Letter>()
            for (start in open.indices) {
                if (open[start]) shapeAt(start, open, inShape, stack, sign)?.let(found::add)
            }
            return found
        }

        private fun standsOut(radius: Int, sign: Float): BooleanArray = BooleanArray(width * height) { i ->
            val x = i % width
            val y = i / width
            val left = max(0, x - radius)
            val right = min(width, x + radius + 1)
            val top = max(0, y - radius)
            val bottom = min(height, y + radius + 1)
            val total = sums[bottom * stride + right] - sums[top * stride + right] -
                sums[bottom * stride + left] + sums[top * stride + left]
            sign * (luma[i] - total / ((right - left) * (bottom - top))) > CONTRAST
        }

        private fun shapeAt(start: Int, open: BooleanArray, inShape: BooleanArray, stack: IntArray, sign: Float): Letter? {
            var depth = 0
            var area = 0
            var left = width
            var right = 0
            var top = height
            var bottom = 0
            var sum = 0.0
            var squares = 0.0
            var perimeter = 0
            var edges = 0
            var edgeContrast = 0.0
            stack[depth++] = start
            open[start] = false
            while (depth > 0) {
                val i = stack[--depth]
                val x = i % width
                val y = i / width
                area++
                sum += luma[i]
                squares += luma[i].toDouble() * luma[i]
                left = min(left, x)
                right = max(right, x)
                top = min(top, y)
                bottom = max(bottom, y)
                for (side in 0 until SIDES) {
                    val nextX = x + STEP_X[side]
                    val nextY = y + STEP_Y[side]
                    if (nextX !in 0 until width || nextY !in 0 until height) {
                        perimeter++
                        continue
                    }
                    val next = nextY * width + nextX
                    if (open[next]) {
                        open[next] = false
                        stack[depth++] = next
                    } else if (!inShape[next]) {
                        perimeter++
                        edges++
                        val beyondX = (x + 2 * STEP_X[side]).coerceIn(0, width - 1)
                        val beyondY = (y + 2 * STEP_Y[side]).coerceIn(0, height - 1)
                        edgeContrast += sign * (luma[i] - luma[beyondY * width + beyondX])
                    }
                }
            }
            val shapeWidth = right - left + 1
            val shapeHeight = bottom - top + 1
            if (shapeHeight < MIN_HEIGHT || shapeHeight > height * MAX_HEIGHT_RATIO) return null
            if (shapeWidth > shapeHeight * MAX_WIDTH_RATIO || area < MIN_AREA) return null
            val brightness = sum / area
            val spread = sqrt(max(0.0, squares / area - brightness * brightness))
            val stroke = 2.0 * area / max(1, perimeter)
            val fill = area.toFloat() / (shapeWidth * shapeHeight)
            val isLetter = spread <= MAX_BRIGHTNESS_SPREAD && fill >= MIN_FILL &&
                stroke <= shapeHeight * MAX_STROKE_RATIO &&
                edges > 0 && edgeContrast / edges >= EDGE_CONTRAST &&
                !(fill > SOLID_FILL && shapeWidth > shapeHeight / 2f)
            return if (isLetter) Letter(left, top, right, bottom, brightness, stroke) else null
        }
    }

    private fun linesIn(shapes: List<Letter>): Int {
        val letters = shapes.sortedBy { it.left }
        val used = BooleanArray(letters.size)
        val reach = (letters.maxOfOrNull { it.height } ?: 0) * MAX_GAP_RATIO + 1
        var lines = 0
        for (first in letters.indices) {
            if (used[first]) continue
            val run = mutableListOf(first)
            var last = letters[first]
            for (next in first + 1 until letters.size) {
                val letter = letters[next]
                if (letter.left - last.right > reach) break
                if (!used[next] && follows(last, letter)) {
                    run += next
                    last = letter
                }
            }
            if (isLine(run.map(letters::get))) {
                run.forEach { used[it] = true }
                lines++
            }
        }
        return lines
    }

    private fun follows(last: Letter, next: Letter): Boolean {
        val small = min(last.height, next.height)
        val overlap = min(last.bottom, next.bottom) - max(last.top, next.top) + 1
        return next.right > last.right &&
            next.left - last.right <= MAX_GAP_RATIO * small + 1 &&
            max(last.height, next.height) <= MAX_HEIGHT_CHANGE * small &&
            overlap >= MIN_ROW_OVERLAP * small &&
            max(last.stroke, next.stroke) <= MAX_STROKE_CHANGE * min(last.stroke, next.stroke) &&
            abs(last.brightness - next.brightness) <= MAX_BRIGHTNESS_CHANGE
    }

    private fun isLine(run: List<Letter>): Boolean {
        if (run.size < MIN_LETTERS) return false
        val height = run.map { it.height }.middle()
        if (run.last().right - run.first().left + 1 < MIN_RUN_RATIO * height) return false
        val tolerance = max(1f, LEVEL_TOLERANCE * height)
        val bottom = run.map { it.bottom }.middle()
        val top = run.map { it.top }.middle()
        val onBottom = run.count { abs(it.bottom - bottom) <= tolerance }
        val onTop = run.count { abs(it.top - top) <= tolerance }
        return max(onBottom, onTop) >= MIN_LEVEL_SHARE * run.size &&
            min(onBottom, onTop) >= MIN_OTHER_LEVEL_SHARE * run.size
    }

    private fun List<Int>.middle(): Int = sorted()[size / 2]

    private const val SIDES = 4
    private val STEP_X = intArrayOf(-1, 1, 0, 0)
    private val STEP_Y = intArrayOf(0, 0, -1, 1)
}
