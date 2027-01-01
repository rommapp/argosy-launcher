package com.nendo.argosy.ui.retro

import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import kotlin.math.min
import kotlin.math.roundToInt

private const val POUR_FALL_SECONDS = 0.45f
private const val DRIP_FALL_SECONDS = 0.9f
private const val SHORTEST_SECONDS = 2f
private const val FASTEST = 1f / (SHORTEST_SECONDS - POUR_FALL_SECONDS)
private const val POURS_FROM = FASTEST / 2
private const val CATCH_UP_SECONDS = 1f

/**
 * How far one cover's fill has got. A whole cover takes at least two seconds. Every pixel has its
 * own fall, longer while they drop a few at a time. With [falls] false the fill is always exactly as
 * far as the download.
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
    var landed: Float = from
        private set

    val isDone: Boolean get() = landed >= 1f

    private var clock = 0f
    private val falling = ArrayDeque<Burst>()

    private class Burst(val shares: Span, val drops: Span, val lands: Span) {
        fun fallen(share: Float, now: Float): Float {
            val at = shares.placeOf(share)
            val start = drops.at(at)
            return ((now - start) / (lands.at(at) - start)).coerceIn(0f, 1f)
        }
    }

    private class Span(val from: Float, val to: Float) {
        fun at(place: Float): Float = from + (to - from) * place

        fun placeOf(value: Float): Float = if (to > from) ((value - from) / (to - from)).coerceIn(0f, 1f) else 1f
    }

    /**
     * Moves [seconds] on, toward a download that is [target] done. No more pixels drop past it.
     */
    fun advance(seconds: Float, target: Float) {
        val before = clock
        clock += seconds
        val goal = target.coerceIn(dropped, 1f)
        if (!falls) {
            dropped = goal
            landed = goal
            return
        }
        val speed = if (goal >= 1f) FASTEST else min(FASTEST, (goal - dropped) / CATCH_UP_SECONDS)
        val next = min(dropped + speed * seconds, goal)
        if (next > dropped) {
            val fall = if (speed >= POURS_FROM) POUR_FALL_SECONDS else DRIP_FALL_SECONDS
            val first = maxOf(before + fall, falling.lastOrNull()?.lands?.to ?: 0f)
            falling.add(Burst(Span(dropped, next), Span(before, clock), Span(first, maxOf(first, clock + fall))))
            dropped = next
        }
        land()
    }

    private fun land() {
        while (falling.isNotEmpty() && falling.first().lands.to <= clock) landed = falling.removeFirst().shares.to
        val burst = falling.firstOrNull() ?: return
        if (clock > burst.lands.from) landed = burst.shares.at(burst.lands.placeOf(clock))
    }

    /**
     * Calls [block] for each of a cover's [pixels] in the air, in the order they dropped, with how much
     * of its way down it has gone.
     */
    fun eachFalling(pixels: Int, block: (index: Int, fallen: Float) -> Unit) {
        var burst = 0
        for (index in (landed * pixels).toInt() until (dropped * pixels).toInt()) {
            val share = (index + 1) / pixels.toFloat()
            while (burst < falling.lastIndex && falling[burst].shares.to < share) burst++
            val its = falling.getOrNull(burst) ?: return
            block(index, its.fallen(share, clock))
        }
    }
}

private fun easedFall(fallen: Float): Float = (fallen + fallen * fallen) / 2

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
    val heights = IntArray(pile.columns)
    for (index in 0 until landed) heights[pile.order[index]]++
    heights.forEachIndexed { column, count ->
        val x = column * PixelPile.CELL
        val y = (cover.height - count * PixelPile.CELL).coerceAtLeast(0)
        piece(cover.color, left, top, IntOffset(x, y), IntSize(min(PixelPile.CELL, cover.width - x), cover.height - y))
    }
    fill.eachFalling(pile.order.size) { index, fallen ->
        val column = pile.order[index]
        val x = column * PixelPile.CELL
        val y = cover.height - ++heights[column] * PixelPile.CELL
        if (y < 0) return@eachFalling
        val now = (easedFall(fallen) * y).roundToInt()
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
