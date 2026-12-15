package com.nendo.argosy.ui.components.overlay

import com.nendo.argosy.data.model.OverlayGroupPlacement
import com.nendo.argosy.data.preferences.NoticeCorner
import kotlin.math.roundToInt

data class GroupRect(val x: Int, val y: Int, val width: Int, val height: Int) {
    val right: Int get() = x + width
    val bottom: Int get() = y + height

    fun intersects(other: GroupRect): Boolean =
        x < other.right && other.x < right && y < other.bottom && other.y < bottom

    fun movedTo(x: Int, y: Int): GroupRect = copy(x = x, y = y)
}

/**
 * Screen geometry of the overlay groups, in pixels. Left and right follow [rtl]: a start corner is
 * on the right in a right-to-left layout.
 */
class OverlayGeometry(
    private val screenWidth: Int,
    private val screenHeight: Int,
    private val marginPx: Int,
    private val rtl: Boolean = false
) {
    private fun NoticeCorner.onLeft(): Boolean = isStart != rtl

    fun place(placement: OverlayGroupPlacement, width: Int, height: Int): GroupRect {
        val left = placement.corner.onLeft()
        val inset = if (placement.floating) marginPx + (placement.offsetX * screenWidth).roundToInt() else 0
        val x = if (left) inset else screenWidth - width - inset
        val down = marginPx + (placement.offsetY * screenHeight).roundToInt()
        val y = if (placement.corner.isTop) down else screenHeight - height - down
        return clamp(GroupRect(x, y, width, height))
    }

    /**
     * [moving] pushed clear of [fixed] along the vertical edge [moving]'s corner grows from: down
     * for a top corner, up for a bottom one. Unchanged when they do not overlap.
     */
    fun separate(fixed: GroupRect, moving: GroupRect, movingCorner: NoticeCorner, gapPx: Int): GroupRect {
        if (!fixed.intersects(moving)) return moving
        val y = if (movingCorner.isTop) fixed.bottom + gapPx else fixed.y - gapPx - moving.height
        return clamp(moving.movedTo(moving.x, y))
    }

    /**
     * The placement a group dropped at [rect] takes: the corner of the quarter its middle is in,
     * standing against the wall when its wall-side edge ends within [snapPx] of it.
     */
    fun placementFor(rect: GroupRect, snapPx: Int): OverlayGroupPlacement {
        val left = rect.x + rect.width / 2 < screenWidth / 2
        val top = rect.y + rect.height / 2 < screenHeight / 2
        val corner = NoticeCorner.entries.first { it.isTop == top && it.onLeft() == left }
        val wallGap = if (left) rect.x else screenWidth - rect.right
        val snapped = wallGap <= snapPx
        val edgeGap = if (top) rect.y else screenHeight - rect.bottom
        return OverlayGroupPlacement(
            corner = corner,
            floating = !snapped,
            offsetX = if (snapped) 0f else fraction(wallGap - marginPx, screenWidth),
            offsetY = fraction(edgeGap - marginPx, screenHeight)
        )
    }

    /**
     * How far from each corner's top or bottom edge the groups anchored there reach, for notices to
     * clear. A group reaching past [maxRatio] of the screen height claims nothing.
     */
    fun noticeClearance(groups: List<Pair<NoticeCorner, GroupRect>>, maxRatio: Float): Map<NoticeCorner, Int> =
        groups.mapNotNull { (corner, rect) ->
            val reach = if (corner.isTop) rect.bottom else screenHeight - rect.y
            (corner to reach).takeIf { reach <= screenHeight * maxRatio }
        }.groupBy({ it.first }, { it.second }).mapValues { (_, reaches) -> reaches.max() }

    private fun clamp(rect: GroupRect): GroupRect = rect.movedTo(
        x = rect.x.coerceIn(0, (screenWidth - rect.width).coerceAtLeast(0)),
        y = rect.y.coerceIn(0, (screenHeight - rect.height).coerceAtLeast(0))
    )

    private fun fraction(px: Int, total: Int): Float =
        if (total <= 0) 0f else (px.coerceAtLeast(0).toFloat() / total).coerceIn(0f, 1f)
}
