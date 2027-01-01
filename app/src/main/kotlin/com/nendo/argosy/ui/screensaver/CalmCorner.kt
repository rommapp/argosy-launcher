package com.nendo.argosy.ui.screensaver

import kotlin.math.abs

private const val GROUP_WIDTH_SHARE = 0.55f
private const val GROUP_HEIGHT_SHARE = 0.36f
private const val NEAR_SHARE = 1.15f
private const val NEAR_ROOM = 3f

enum class ScreenCorner(val isTop: Boolean, val isLeft: Boolean) {
    TOP_LEFT(true, true), TOP_RIGHT(true, false), BOTTOM_LEFT(false, true), BOTTOM_RIGHT(false, false)
}

/**
 * How much the brightness changes from pixel to pixel in each corner of a picture, as it is cropped to
 * a screen of [screenAspect]. [pixels] are ARGB, row by row.
 */
fun cornerBusyness(pixels: IntArray, width: Int, height: Int, screenAspect: Float): Map<ScreenCorner, Float> {
    val shownWidth = (height * screenAspect).toInt().coerceIn(2, width)
    val shownHeight = (width / screenAspect).toInt().coerceIn(2, height)
    val left = (width - shownWidth) / 2
    val top = (height - shownHeight) / 2
    val wide = (shownWidth * GROUP_WIDTH_SHARE).toInt().coerceAtLeast(2)
    val tall = (shownHeight * GROUP_HEIGHT_SHARE).toInt().coerceAtLeast(2)
    return ScreenCorner.entries.associateWith { corner ->
        val startX = if (corner.isLeft) left else left + shownWidth - wide
        val startY = if (corner.isTop) top else top + shownHeight - tall
        var total = 0L
        for (y in startY until startY + tall - 1) for (x in startX until startX + wide - 1) {
            val here = brightness(pixels[y * width + x])
            total += abs(here - brightness(pixels[y * width + x + 1])) + abs(here - brightness(pixels[(y + 1) * width + x]))
        }
        total.toFloat() / (wide * tall)
    }
}

private fun brightness(argb: Int): Int =
    ((argb shr 16 and 0xFF) * 299 + (argb shr 8 and 0xFF) * 587 + (argb and 0xFF) * 114) / 1000

/**
 * The least busy corner of [busyness]. Of corners that are about as calm, one other than [last].
 */
fun calmestCorner(busyness: Map<ScreenCorner, Float>, last: ScreenCorner?): ScreenCorner {
    val lowest = busyness.values.min()
    val near = busyness.entries.filter { it.value <= lowest * NEAR_SHARE + NEAR_ROOM }.sortedBy { it.value }.map { it.key }
    return near.firstOrNull { it != last } ?: near.first()
}
