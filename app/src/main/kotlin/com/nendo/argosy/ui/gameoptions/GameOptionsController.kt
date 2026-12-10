package com.nendo.argosy.ui.gameoptions

import com.nendo.argosy.data.preferences.MenuWrapMode
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * The one holder of a game Options menu's focus. [focusIndex] is null while the menu is closed
 * and indexes the host's built rows while it is open.
 */
class GameOptionsController {
    private val _focusIndex = MutableStateFlow<Int?>(null)
    val focusIndex: StateFlow<Int?> = _focusIndex.asStateFlow()

    val isOpen: Boolean get() = _focusIndex.value != null

    fun open(focusIndex: Int = 0) {
        _focusIndex.value = focusIndex.coerceAtLeast(0)
    }

    fun close() {
        _focusIndex.value = null
    }

    /**
     * Moves focus [delta] rows over [rows]. False when focus stayed where it was.
     */
    fun move(delta: Int, rows: List<GameOptionRow>, wrapMode: MenuWrapMode): Boolean {
        val current = _focusIndex.value ?: return false
        val next = moveGameOptionsFocus(rows, current.coerceIn(0, rows.lastIndex.coerceAtLeast(0)), delta, wrapMode)
        _focusIndex.update { if (it == null) null else next }
        return next != current
    }

    fun focus(index: Int) {
        _focusIndex.update { if (it == null) null else index.coerceAtLeast(0) }
    }

    fun focusedRow(rows: List<GameOptionRow>): GameOptionRow? =
        _focusIndex.value?.let(rows::getOrNull)
}
