package com.nendo.argosy.ui.retro

import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import kotlin.math.min
import kotlin.math.roundToInt

private const val FALL_SECONDS = 0.32f
private const val SHORTEST_SECONDS = 2f

/**
 * How far one cover's fill has got. A whole cover takes at least two seconds, and a pixel lands
 * [FALL_SECONDS] after it drops. With [falls] false the fill is always exactly as far as the download.
 */
class PixelFill(from: Float, private val falls: Boolean = true) {
    /**
     * The share of the cover's pixels that have dropped, landed ones included.
     */
    var dropped: Float = from
        private set

    /**
     * The share of the cover's pixels that have landed.
     */
    val landed: Float get() = if (falls) shareAt(clock - FALL_SECONDS) else dropped

    val isDone: Boolean get() = landed >= 1f

    private var clock = 0f
    private val drops = ArrayDeque<Drop>().apply { add(Drop(-FALL_SECONDS, from)) }

    private class Drop(val at: Float, val share: Float)

    /**
     * Moves [seconds] on, toward a download that is [target] done. No more pixels drop past it.
     */
    fun advance(seconds: Float, target: Float) {
        clock += seconds
        val goal = target.coerceIn(dropped, 1f)
        dropped = if (falls) min(dropped + seconds / (SHORTEST_SECONDS - FALL_SECONDS), goal) else goal
        drops.add(Drop(clock, dropped))
        while (drops.size > 2 && drops[1].at <= clock - FALL_SECONDS) drops.removeFirst()
    }

    private fun shareAt(moment: Float): Float {
        val after = drops.indexOfFirst { it.at > moment }
        if (after < 0) return drops.last().share
        if (after == 0) return drops.first().share
        val before = drops[after - 1]
        val next = drops[after]
        return before.share + (next.share - before.share) * (moment - before.at) / (next.at - before.at)
    }
}

/**
 * [cover] with its top left at [left] and [top]: in full color, in grey, or part way through [fill].
 */
fun DrawScope.pixelCover(cover: PixelCover, left: Int, top: Int, grey: Boolean, fill: PixelFill?) {
    if (fill == null) {
        piece(if (grey) cover.grey else cover.color, left, top, IntOffset.Zero, IntSize(cover.width, cover.height))
        return
    }
    piece(cover.grey, left, top, IntOffset.Zero, IntSize(cover.width, cover.height))
    val pile = cover.pile
    val landed = (fill.landed * pile.order.size).toInt()
    val dropped = (fill.dropped * pile.order.size).toInt()
    val heights = IntArray(pile.columns)
    for (index in 0 until landed) heights[pile.order[index]]++
    heights.forEachIndexed { column, count ->
        val x = column * PixelPile.CELL
        val y = (cover.height - count * PixelPile.CELL).coerceAtLeast(0)
        piece(cover.color, left, top, IntOffset(x, y), IntSize(min(PixelPile.CELL, cover.width - x), cover.height - y))
    }
    for (index in landed until dropped) {
        val column = pile.order[index]
        val x = column * PixelPile.CELL
        val y = cover.height - ++heights[column] * PixelPile.CELL
        if (y < 0) continue
        val fallen = 1f - (index - landed) / (dropped - landed).toFloat()
        val now = (fallen * fallen * y / PixelPile.CELL).roundToInt() * PixelPile.CELL
        val size = IntSize(min(PixelPile.CELL, cover.width - x), PixelPile.CELL)
        piece(cover.color, left, top - y + now, IntOffset(x, y), size)
    }
}

private fun DrawScope.piece(image: ImageBitmap, left: Int, top: Int, at: IntOffset, size: IntSize) {
    if (size.width <= 0 || size.height <= 0) return
    val step = density.roundToInt()
    drawImage(
        image = image,
        srcOffset = at,
        srcSize = size,
        dstOffset = IntOffset((left + at.x) * step, (top + at.y) * step),
        dstSize = IntSize(size.width * step, size.height * step),
        filterQuality = FilterQuality.None
    )
}
