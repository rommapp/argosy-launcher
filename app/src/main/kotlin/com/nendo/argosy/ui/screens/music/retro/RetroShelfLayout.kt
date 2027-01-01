package com.nendo.argosy.ui.screens.music.retro

import com.nendo.argosy.ui.retro.PixelCoverSize
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.roundToInt

internal const val SLEEVE_SIDE = 96
internal const val PLANK_HEIGHT = 14
internal const val WINDOW_GAP = 4

private const val DRAWN_HEIGHT = 287
private const val UPRIGHT_HEIGHT = 536
private const val HUGE_TALLER = 72
private const val PLANK_TOP = 163
private const val WINDOW_TOP = 183
private const val MARGIN_SHARE = 40
private const val SLEEVES_GAP = 10
private const val FOCUS_GAP = 8
private const val STANDS_OUT_FROM = 0.6f
private const val SLEEVE_LIFT = 2

internal enum class ShelfSize(val out: PixelCoverSize, val resting: PixelCoverSize, val left: Int) {
    SMALL(PixelCoverSize.SLEEVE, PixelCoverSize.SLEEVE_SMALL, 64),
    LARGE(PixelCoverSize.SLEEVE_LARGE, PixelCoverSize.SLEEVE_MEDIUM, 80),
    HUGE(PixelCoverSize.SLEEVE_HUGE, PixelCoverSize.SLEEVE_LARGE, 136);

    val recordOut = out.width * 7 / 12
    val pitch = resting.width + SLEEVES_GAP
    val outPitch = out.width * 5 / 4
    val restLeft = resting.width * 3 / 4
    val roomBefore = left + FOCUS_GAP + resting.width - restLeft - pitch
    val roomAfter = out.width + recordOut + FOCUS_GAP + restLeft - left - pitch
}

internal class RetroShelfLayout(val width: Int, val height: Int) {
    val isUpright = isUpright(width, height)
    val size = when {
        isUpright && height >= UPRIGHT_HEIGHT + HUGE_TALLER -> ShelfSize.HUGE
        isUpright || height >= DRAWN_HEIGHT -> ShelfSize.LARGE
        else -> ShelfSize.SMALL
    }
    private val taller = if (size == ShelfSize.HUGE) HUGE_TALLER else 0
    private val spare = height - if (isUpright) UPRIGHT_HEIGHT + taller else DRAWN_HEIGHT
    private val drop = if (spare > 0) spare / 2 else spare
    val margin = marginOf(width)
    val plankTop = PLANK_TOP + taller + drop
    val windowTop = WINDOW_TOP + taller + drop
    val windowWidth = width - 2 * margin
    private val windowRoom = height - WINDOW_GAP - windowTop
    val windowHeight = if (isUpright) minOf(UPRIGHT_HEIGHT - WINDOW_TOP, windowRoom) else windowRoom

    fun around(focus: Int, count: Int, loops: Boolean): List<Int> {
        if (count <= 0) return emptyList()
        val reach = ceil(width / 2f / size.pitch).toInt() + 1
        val near = (0..reach).flatMap { listOf(focus + it, focus - it) }
        return near.mapNotNull { index -> if (loops) index.mod(count) else index.takeIf { it in 0 until count } }.distinct()
    }

    companion object {
        fun marginOf(width: Int): Int = width / MARGIN_SHARE

        /**
         * Whether a page is tall enough to have its text above its tracks.
         */
        fun isUpright(width: Int, height: Int): Boolean = height > width && height > UPRIGHT_HEIGHT
    }
}

internal class ShelfPlace(offset: Float, layout: RetroShelfLayout) {
    val near = (1 - abs(offset)).coerceAtLeast(0f)
    val standsOut = near > STANDS_OUT_FROM
    private val size = layout.size
    val cover = if (standsOut) size.out else size.resting
    val side = cover.width
    val recordOut = size.recordOut
    val left = if (standsOut) {
        (layout.width / 2 - size.left + offset * size.outPitch).roundToInt()
    } else {
        val room = if (offset > 0) size.roomAfter else -size.roomBefore
        (layout.width / 2 - size.restLeft + offset * size.pitch + room * (1 - near)).roundToInt()
    }
    val top = layout.plankTop - side - if (standsOut) SLEEVE_LIFT else 0

    fun holds(x: Int, y: Int): Boolean = x in left until left + side && y in top until top + side
}

internal fun stepsBetween(focus: Int, index: Int, count: Int, loops: Boolean): Int {
    if (!loops || count <= 0) return index - focus
    val ahead = (index - focus).mod(count)
    return if (ahead <= count / 2) ahead else ahead - count
}

internal fun firstRow(focus: Int, shown: Int, count: Int): Int =
    (focus - shown / 2).coerceIn(0, (count - shown).coerceAtLeast(0))

internal fun sharedWidths(natural: List<Int>, room: Int): List<Int> {
    if (natural.isEmpty()) return emptyList()
    val space = room.coerceAtLeast(0)
    var most = natural.max()
    while (natural.sumOf { minOf(it, most) } > space) most--
    val fitted = natural.map { minOf(it, most) }
    val spare = space - fitted.sum()
    return fitted.mapIndexed { index, width -> width + spare / natural.size + if (index < spare % natural.size) 1 else 0 }
}

internal fun wrapWords(text: String, most: Int, fits: (String) -> Boolean): List<String> {
    val rows = mutableListOf<String>()
    var rest = text.trim()
    while (rest.isNotEmpty() && rows.size < most - 1 && !fits(rest)) {
        val cut = breakIn(rest, fits)
        rows += rest.take(cut).trimEnd()
        rest = rest.drop(cut).trimStart()
    }
    if (rest.isNotEmpty()) rows += rest
    return rows
}

private fun breakIn(text: String, fits: (String) -> Boolean): Int {
    val longest = (1 until text.length).takeWhile { fits(text.take(it)) }.lastOrNull() ?: 1
    val space = text.lastIndexOf(' ', startIndex = longest)
    return if (space > 0) space else longest
}
