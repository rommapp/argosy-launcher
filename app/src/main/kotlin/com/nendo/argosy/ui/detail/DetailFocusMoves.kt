package com.nendo.argosy.ui.detail

enum class DetailZone { RAIL, SECTION }

/**
 * Where one d-pad press takes focus among the stops of a detail page section.
 */
sealed interface StopMove {
    data object ToRail : StopMove
    data object Blocked : StopMove
    data class To(val index: Int) : StopMove
}

/**
 * A press inside a grid of [count] stops laid [columns] to a row. Left at the leading column
 * returns to the rail, and Down from a full row onto a short last row lands on its last stop.
 */
fun gridStopMove(index: Int, dx: Int, dy: Int, count: Int, columns: Int): StopMove {
    val perRow = columns.coerceAtLeast(1)
    if (dx != 0) {
        val column = index % perRow
        return when {
            dx < 0 && column == 0 -> StopMove.ToRail
            dx > 0 && (column == perRow - 1 || index + 1 >= count) -> StopMove.Blocked
            else -> StopMove.To(index + dx)
        }
    }
    val target = index + dy * perRow
    return when {
        target in 0 until count -> StopMove.To(target)
        dy > 0 && index / perRow < (count - 1) / perRow -> StopMove.To(count - 1)
        else -> StopMove.Blocked
    }
}

/**
 * A press inside a vertical list of [count] stops. Left returns to the rail.
 */
fun listStopMove(index: Int, dx: Int, dy: Int, count: Int): StopMove = when {
    dx < 0 -> StopMove.ToRail
    dx > 0 -> StopMove.Blocked
    else -> (index + dy).takeIf { it in 0 until count }?.let { StopMove.To(it) } ?: StopMove.Blocked
}

/**
 * A press inside one row of [count] stops side by side. Left at the first stop returns to the
 * rail.
 */
fun rowStopMove(index: Int, dx: Int, count: Int): StopMove {
    val target = index + dx
    return when {
        dx == 0 -> StopMove.Blocked
        target < 0 -> StopMove.ToRail
        target >= count -> StopMove.Blocked
        else -> StopMove.To(target)
    }
}

/**
 * The rail row a vertical press reaches from row [at] of [size], or null at either end.
 */
fun railRowAfter(at: Int, dy: Int, size: Int): Int? =
    (at + dy).coerceIn(0, (size - 1).coerceAtLeast(0)).takeIf { it != at }

/**
 * The rail row a shoulder press reaches from row [at], wrapping at either end. Null when the rail
 * has fewer than two rows.
 */
fun railRowStepped(at: Int, delta: Int, size: Int): Int? =
    if (size < 2) null else (at + delta).mod(size)
