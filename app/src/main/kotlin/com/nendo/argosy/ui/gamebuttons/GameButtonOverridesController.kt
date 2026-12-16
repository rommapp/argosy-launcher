package com.nendo.argosy.ui.gamebuttons

import com.nendo.argosy.core.input.SoundType
import com.nendo.argosy.data.model.GameButtonAction
import com.nendo.argosy.data.model.GameButtonSlot
import com.nendo.argosy.data.model.GameButtonView
import com.nendo.argosy.data.model.GameButtons
import com.nendo.argosy.data.preferences.ControlsPreferencesRepository
import com.nendo.argosy.data.preferences.UserPreferencesRepository
import com.nendo.argosy.ui.input.CapturingInputHandler
import com.nendo.argosy.ui.input.InputHandler
import com.nendo.argosy.ui.input.InputResult
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * One view's open overrides page. [buttons] is the whole table as the page shows it, [row] the
 * focused slot, and [picking] whether that slot's action picker is open, with [pickerIndex] on
 * one of [choices].
 */
data class GameButtonOverridesState(
    val view: GameButtonView,
    val buttons: GameButtons,
    val row: Int = 0,
    val picking: Boolean = false,
    val pickerIndex: Int = 0
) {
    val slots: List<GameButtonSlot> get() = GameButtonSlot.ALL

    val slot: GameButtonSlot get() = slots[row]

    /**
     * What the picker offers. Null is "Same as Everywhere", which drops the slot's override.
     */
    val choices: List<GameButtonAction?> get() = listOf<GameButtonAction?>(null) + view.actions

    fun overrideOf(slot: GameButtonSlot): GameButtonAction? = buttons.overrides[view]?.get(slot)

    fun isAllowed(choice: GameButtonAction?): Boolean =
        choice == overrideOf(slot) || buttons.withOverride(view, slot, choice) != null
}

/**
 * The page that edits what the game buttons do in [view] alone. Its state is null while closed,
 * and every accepted choice is stored at once.
 */
class GameButtonOverridesController(
    private val view: GameButtonView,
    private val scope: CoroutineScope,
    private val preferences: UserPreferencesRepository,
    private val controlsPreferences: ControlsPreferencesRepository
) {
    private val _state = MutableStateFlow<GameButtonOverridesState?>(null)
    val state: StateFlow<GameButtonOverridesState?> = _state.asStateFlow()

    fun open() {
        _state.value = GameButtonOverridesState(view = view, buttons = preferences.gameButtons)
    }

    fun close() {
        _state.value = null
    }

    fun closePicker() = _state.update { it?.copy(picking = false) }

    fun openPicker(row: Int) = _state.update { state ->
        if (state == null || row !in state.slots.indices) return@update state
        val onRow = state.copy(row = row, picking = true)
        onRow.copy(pickerIndex = onRow.choices.indexOf(onRow.overrideOf(onRow.slot)).coerceAtLeast(0))
    }

    /**
     * Binds [choice] to the slot the open picker edits and closes the picker. False, with the
     * picker left open, when the table refuses the binding.
     */
    fun pick(choice: GameButtonAction?): Boolean {
        val state = _state.value?.takeIf { it.picking } ?: return false
        if (choice != state.overrideOf(state.slot)) {
            val next = state.buttons.withOverride(view, state.slot, choice) ?: return false
            _state.update { it?.copy(buttons = next) }
            scope.launch { controlsPreferences.setGameButtons(next) }
        }
        closePicker()
        return true
    }

    private fun move(delta: Int): InputResult {
        var result = InputResult.HANDLED
        _state.update { state ->
            val next = state?.let { stepped(it, delta) }
            result = if (state != null && next == null) InputResult.handled(SoundType.BOUNDARY) else InputResult.HANDLED
            next ?: state
        }
        return result
    }

    private fun stepped(state: GameButtonOverridesState, delta: Int): GameButtonOverridesState? =
        if (state.picking) {
            generateSequence(state.pickerIndex + delta) { it + delta }
                .takeWhile { it in state.choices.indices }
                .firstOrNull { state.isAllowed(state.choices[it]) }
                ?.let { state.copy(pickerIndex = it) }
        } else {
            (state.row + delta).takeIf { it in state.slots.indices }?.let { state.copy(row = it) }
        }

    val input: InputHandler = object : CapturingInputHandler {
        override fun onUp(): InputResult = move(-1)
        override fun onDown(): InputResult = move(1)

        override fun onConfirm(): InputResult {
            val state = _state.value ?: return InputResult.HANDLED
            if (!state.picking) {
                openPicker(state.row)
                return InputResult.handled(SoundType.OPEN_MODAL)
            }
            return if (pick(state.choices[state.pickerIndex])) {
                InputResult.HANDLED
            } else {
                InputResult.handled(SoundType.BOUNDARY)
            }
        }

        override fun onBack(): InputResult {
            if (_state.value?.picking == true) closePicker() else close()
            return InputResult.HANDLED
        }

        override fun onMenu(): InputResult {
            close()
            return InputResult.UNHANDLED
        }
    }
}
