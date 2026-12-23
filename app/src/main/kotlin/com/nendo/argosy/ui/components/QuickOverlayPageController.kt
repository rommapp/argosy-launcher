package com.nendo.argosy.ui.components

import com.nendo.argosy.core.input.SoundType
import com.nendo.argosy.data.model.OverlayGroup
import com.nendo.argosy.data.preferences.MenuWrapMode
import com.nendo.argosy.data.repository.GameOverlayLayoutRepository
import com.nendo.argosy.ui.common.OverlayPageActions
import com.nendo.argosy.ui.common.OverlayPageCommand
import com.nendo.argosy.ui.common.OverlayPageFocus
import com.nendo.argosy.ui.common.OverlayPageNavigation
import com.nendo.argosy.ui.common.OverlayPageRow
import com.nendo.argosy.ui.common.OverlayPageUi
import com.nendo.argosy.ui.common.OverlayPlace
import com.nendo.argosy.ui.common.OverlayReadout
import com.nendo.argosy.ui.common.OverlayScope
import com.nendo.argosy.ui.common.applyScope
import com.nendo.argosy.ui.common.editIn
import com.nendo.argosy.ui.input.InputResult
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * The game overlay page of the quick panel: whether it is open, its scope, focus and Clear prompt,
 * and what each button does on it. [overlay] reads the panel's current overlay state.
 */
class QuickOverlayPageController(
    private val overlayLayouts: GameOverlayLayoutRepository,
    private val wrapMode: () -> MenuWrapMode,
    private val scope: CoroutineScope,
    private val overlay: () -> QuickOverlayUi
) {
    private val _open = MutableStateFlow(false)
    val open: StateFlow<Boolean> = _open.asStateFlow()

    private val _chosenScope = MutableStateFlow<OverlayScope?>(null)
    val chosenScope: StateFlow<OverlayScope?> = _chosenScope.asStateFlow()

    private val _focus = MutableStateFlow(OverlayPageFocus())
    val focus: StateFlow<OverlayPageFocus> = _focus.asStateFlow()

    private val _clearPrompt = MutableStateFlow(false)
    val clearPrompt: StateFlow<Boolean> = _clearPrompt.asStateFlow()

    private val page: OverlayPageUi get() = overlay().page

    fun openPage() {
        _chosenScope.update { null }
        _focus.update { OverlayPageFocus() }
        _clearPrompt.update { false }
        _open.update { true }
    }

    fun close() {
        _open.update { false }
        _clearPrompt.update { false }
    }

    fun focusRow(row: OverlayPageRow, chip: Int = 0) {
        val index = page.rows.indexOf(row)
        if (index >= 0) _focus.update { OverlayPageNavigation.clamp(page, OverlayPageFocus(index, chip)) }
    }

    fun retarget(previous: OverlayPageUi, next: OverlayPageUi) {
        _focus.update { OverlayPageNavigation.retarget(previous, next, it) }
    }

    fun run(command: OverlayPageCommand?) {
        val current = overlay()
        when (command) {
            null, is OverlayPageCommand.OpenPlaces -> Unit
            is OverlayPageCommand.SetScope -> {
                _chosenScope.update { command.scope }
                current.gameId?.let { id -> scope.launch { overlayLayouts.applyScope(command.scope, id) } }
            }
            is OverlayPageCommand.Edit -> scope.launch {
                overlayLayouts.editIn(current.page.scope, current.gameId, command.transform)
            }
            OverlayPageCommand.AskClear -> _clearPrompt.update { true }
        }
    }

    fun select(row: OverlayPageRow, index: Int) = run(OverlayPageActions.select(row, index, page))

    fun pickPlace(group: OverlayGroup, place: OverlayPlace) = run(OverlayPageActions.pickPlace(group, place))

    fun setReadout(readout: OverlayReadout, on: Boolean) = run(OverlayPageActions.setReadout(readout, on))

    fun setDraggable(on: Boolean) = run(OverlayPageActions.setDraggable(on))

    fun confirmClear() {
        _clearPrompt.update { false }
        val gameId = overlay().gameId ?: return
        _chosenScope.update { null }
        scope.launch { overlayLayouts.clearPerGame(gameId) }
    }

    fun dismissClear() {
        _clearPrompt.update { false }
    }

    private fun moveTo(next: OverlayPageFocus?): InputResult {
        if (next == null) return InputResult.handled(SoundType.BOUNDARY)
        _focus.update { next }
        return InputResult.HANDLED
    }

    fun onUp(): InputResult = moveTo(OverlayPageNavigation.up(page, _focus.value, wrapMode()))

    fun onDown(): InputResult = moveTo(OverlayPageNavigation.down(page, _focus.value, wrapMode()))

    fun onLeft(): InputResult = adjustOrMove(-1, OverlayPageNavigation.left(page, _focus.value))

    /**
     * A Right press that moved nothing answers with a boundary, which the panel settles by moving
     * focus to its rail.
     */
    fun onRight(): InputResult = adjustOrMove(1, OverlayPageNavigation.right(page, _focus.value))

    private fun adjustOrMove(delta: Int, chip: OverlayPageFocus?): InputResult {
        if (chip != null) return moveTo(chip)
        val command = OverlayPageActions.adjust(page, _focus.value, delta, wrapMode())
            ?: return InputResult.handled(SoundType.BOUNDARY)
        run(command)
        return InputResult.HANDLED
    }

    fun onConfirm(): InputResult {
        val command = OverlayPageActions.confirm(page, _focus.value)
        run(command)
        return when (command) {
            null -> InputResult.handled(SoundType.SILENT)
            is OverlayPageCommand.OpenPlaces, OverlayPageCommand.AskClear -> InputResult.handled(SoundType.OPEN_MODAL)
            is OverlayPageCommand.Edit -> command.turnedOn?.let { InputResult.toggled(it) } ?: InputResult.HANDLED
            else -> InputResult.HANDLED
        }
    }

    fun onBack(): InputResult {
        close()
        return InputResult.handled(SoundType.BACK)
    }
}
