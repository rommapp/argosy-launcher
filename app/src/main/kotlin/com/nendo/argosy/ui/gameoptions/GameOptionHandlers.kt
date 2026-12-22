package com.nendo.argosy.ui.gameoptions

import com.nendo.argosy.core.input.SoundType
import com.nendo.argosy.ui.input.InputResult

/**
 * What each row of one open Options menu does. A row closes the menu and then acts, except the rows
 * in [keepsMenuOpen]. Handlers hold the menu state they need from the moment they are built.
 */
class GameOptionHandlers(
    private val closeMenu: () -> Unit,
    private val handlers: Map<GameOptionId, (GameOptionRow) -> Unit>,
    private val keepsMenuOpen: Set<GameOptionId> = emptySet()
) {
    val handledIds: Set<GameOptionId> get() = handlers.keys

    fun run(row: GameOptionRow): InputResult {
        if (!row.isEnabled) return InputResult.handled(SoundType.SILENT)
        val handler = handlers[row.id] ?: return InputResult.handled(SoundType.BOUNDARY)
        if (row.id !in keepsMenuOpen) closeMenu()
        handler(row)
        return if (row.id == GameOptionId.FAVORITE) InputResult.handled(SoundType.SILENT) else InputResult.HANDLED
    }
}
