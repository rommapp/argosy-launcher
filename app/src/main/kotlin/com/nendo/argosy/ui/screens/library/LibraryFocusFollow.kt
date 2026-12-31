package com.nendo.argosy.ui.screens.library

/**
 * Where the cursor goes when the games on screen change from [before] to [after]. In the
 * [sameView] it stays on its game, which a finished download can move. A game that is gone, or a
 * new view, leaves the cursor at its place in the list.
 */
fun focusAfterChange(before: List<Long>, focusedIndex: Int, after: List<Long>, sameView: Boolean): Int {
    if (before.isEmpty() || after.isEmpty()) return 0
    val moved = if (sameView) before.getOrNull(focusedIndex)?.let(after::indexOf) ?: -1 else -1
    return if (moved >= 0) moved else focusedIndex.coerceAtMost(after.lastIndex)
}
