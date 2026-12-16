package com.nendo.argosy.ui.gamesview

import kotlin.math.abs

/**
 * The game index one step [direction] from [index] in a grid of [count] games laid [lanes] across
 * its scroll axis, or null at an edge. A step along the scroll axis that overshoots a short last
 * line lands on the last game.
 */
fun gamesViewLaneMove(
    index: Int,
    count: Int,
    lanes: Int,
    direction: GamesViewDirection,
    horizontal: Boolean
): Int? {
    if (count <= 0) return null
    val across = lanes.coerceAtLeast(1)
    val last = count - 1
    val current = index.coerceIn(0, last)
    val forward = direction == GamesViewDirection.RIGHT || direction == GamesViewDirection.DOWN
    val alongScroll = when (direction) {
        GamesViewDirection.UP, GamesViewDirection.DOWN -> !horizontal
        GamesViewDirection.LEFT, GamesViewDirection.RIGHT -> horizontal
    }
    if (!alongScroll) {
        val lane = current % across
        val atEdge = if (forward) lane == across - 1 else lane == 0
        val target = if (forward) current + 1 else current - 1
        return target.takeIf { !atEdge && it in 0..last }
    }
    val target = if (forward) current + across else current - across
    return when {
        target in 0..last -> target
        forward && current / across < last / across -> last
        else -> null
    }
}

fun gamesViewMasonryMove(
    cells: List<GamesViewCellBounds>,
    currentIndex: Int,
    direction: GamesViewDirection,
    columns: Int,
    gamesCount: Int
): Int? {
    val cur = cells.find { it.gameIndex == currentIndex } ?: return null
    val cx = (cur.left + cur.right) / 2f
    val cy = (cur.top + cur.bottom) / 2f
    fun cxOf(c: GamesViewCellBounds) = (c.left + c.right) / 2f
    fun cyOf(c: GamesViewCellBounds) = (c.top + c.bottom) / 2f
    fun vOverlap(c: GamesViewCellBounds) = c.top < cur.bottom && c.bottom > cur.top
    fun hOverlap(c: GamesViewCellBounds) = c.left < cur.right && c.right > cur.left
    val others = cells.filter { it.gameIndex != currentIndex }

    val pick = when (direction) {
        GamesViewDirection.LEFT, GamesViewDirection.RIGHT -> others
            .filter { if (direction == GamesViewDirection.LEFT) cxOf(it) < cx - 1f else cxOf(it) > cx + 1f }
            .minWithOrNull(
                compareByDescending<GamesViewCellBounds> { vOverlap(it) }
                    .thenBy { abs(cxOf(it) - cx) }
                    .thenBy { abs(cyOf(it) - cy) }
            )
        GamesViewDirection.UP, GamesViewDirection.DOWN -> others
            .filter { if (direction == GamesViewDirection.UP) cyOf(it) < cy - 1f else cyOf(it) > cy + 1f }
            .minWithOrNull(
                compareByDescending<GamesViewCellBounds> { hOverlap(it) }
                    .thenBy { abs(cyOf(it) - cy) }
                    .thenBy { abs(cxOf(it) - cx) }
            )
    }
    if (pick != null) return pick.gameIndex

    return when (direction) {
        GamesViewDirection.DOWN -> (currentIndex + columns).takeIf { it < gamesCount }
        GamesViewDirection.UP -> (currentIndex - columns).takeIf { it >= 0 }
        GamesViewDirection.LEFT, GamesViewDirection.RIGHT -> null
    }
}

fun <T> gamesViewCounted(games: List<T>, count: GamesViewCount): List<T> =
    count.limit?.let { games.take(it) } ?: games

fun gamesViewAdjacentJumpLabel(labels: List<String>, current: String, delta: Int): String? {
    val index = labels.indexOf(current)
    if (index < 0) return labels.firstOrNull()
    return labels.getOrNull(index + delta)
}
