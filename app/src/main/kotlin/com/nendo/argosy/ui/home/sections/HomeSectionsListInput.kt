package com.nendo.argosy.ui.home.sections

import com.nendo.argosy.core.input.SoundType
import com.nendo.argosy.data.preferences.MenuWrapMode
import com.nendo.argosy.ui.input.GamepadEvent
import com.nendo.argosy.ui.input.InputDispatcher
import com.nendo.argosy.ui.input.InputHandler
import com.nendo.argosy.ui.input.InputResult

/**
 * Gamepad input for the sections as one vertical list.
 */
class HomeSectionsListInput(
    private val editor: HomeSectionsEditor,
    private val wrapMode: () -> MenuWrapMode
) : InputHandler {
    private val state get() = editor.state.value

    override fun onUp(): InputResult = move(-1)

    override fun onDown(): InputResult = move(1)

    private fun move(delta: Int): InputResult {
        val moved = if (state.isHolding) {
            editor.moveHeldBy(delta)
        } else {
            val last = (state.offered.size - 1).coerceAtLeast(0)
            editor.focus(InputDispatcher.computeWrappedIndex(state.focusedIndex, delta, last, wrapMode()))
        }
        return heardAs(moved)
    }

    override fun onLeft(): InputResult = if (state.isHolding) InputResult.handled(SoundType.SILENT) else InputResult.UNHANDLED

    override fun onConfirm(): InputResult = if (state.isHolding) drop() else heardAs(editor.swapFocused(), SoundType.TOGGLE)

    override fun onLongConfirm(): InputResult = lift()

    override fun onContextMenu(): InputResult =
        if (state.isHolding) InputResult.handled(SoundType.SILENT) else heardAs(editor.swapFocused(), SoundType.TOGGLE)

    override fun onLongContextMenu(): InputResult =
        if (state.isHolding) {
            InputResult.handled(SoundType.SILENT)
        } else {
            heardAs(editor.swapFocused(wholeKind = true), SoundType.TOGGLE)
        }

    override fun armsHold(event: GamepadEvent): Boolean =
        event == GamepadEvent.ContextMenu && state.focused?.key?.group?.repeat == true

    override fun onSecondaryAction(): InputResult = if (state.isHolding) drop() else lift()

    override fun onPrevSection(): InputResult = jump(shown = true)

    override fun onNextSection(): InputResult = jump(shown = false)

    private fun jump(shown: Boolean): InputResult =
        if (state.isHolding) InputResult.handled(SoundType.SILENT) else heardAs(editor.jumpToPart(shown))

    private fun lift(): InputResult = heardAs(editor.lift(), SoundType.SELECT)

    private fun drop(): InputResult {
        editor.drop()
        return InputResult.handled(SoundType.SELECT)
    }

    private fun heardAs(changed: Boolean, sound: SoundType? = null): InputResult = when {
        !changed -> InputResult.handled(SoundType.BOUNDARY)
        sound == null -> InputResult.HANDLED
        else -> InputResult.handled(sound)
    }
}
