package com.nendo.argosy.ui.home.sections

import com.nendo.argosy.core.input.SoundType
import com.nendo.argosy.data.preferences.MenuWrapMode
import com.nendo.argosy.domain.model.GridDirection2D
import com.nendo.argosy.ui.input.GamepadEvent
import com.nendo.argosy.ui.input.InputDispatcher
import com.nendo.argosy.ui.input.InputHandler
import com.nendo.argosy.ui.input.InputResult

/**
 * The buttons that hide, show and move sections, whichever way the sections are laid out.
 */
abstract class HomeSectionsInput(protected val editor: HomeSectionsEditor) : InputHandler {
    protected val state get() = editor.state.value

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

    override fun armsHold(event: GamepadEvent): Boolean = event == GamepadEvent.ContextMenu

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

    protected fun heardAs(changed: Boolean, sound: SoundType? = null): InputResult = when {
        !changed -> InputResult.handled(SoundType.BOUNDARY)
        sound == null -> InputResult.HANDLED
        else -> InputResult.handled(sound)
    }
}

class HomeSectionsListInput(
    editor: HomeSectionsEditor,
    private val wrapMode: () -> MenuWrapMode
) : HomeSectionsInput(editor) {

    override fun onUp(): InputResult = move(-1)

    override fun onDown(): InputResult = move(1)

    override fun onLeft(): InputResult = if (state.isHolding) InputResult.handled(SoundType.SILENT) else InputResult.UNHANDLED

    private fun move(delta: Int): InputResult {
        val moved = if (state.isHolding) {
            editor.moveHeldBy(delta)
        } else {
            val last = (state.offered.size - 1).coerceAtLeast(0)
            editor.focus(InputDispatcher.computeWrappedIndex(state.focusedIndex, delta, last, wrapMode()))
        }
        return heardAs(moved)
    }
}

/**
 * The sections as two grids of cards on a page of their own, which [onDone] closes.
 */
class HomeSectionsGridInput(
    editor: HomeSectionsEditor,
    private val columns: () -> Int,
    private val onDone: () -> Unit
) : HomeSectionsInput(editor) {

    override fun onUp(): InputResult = step(GridDirection2D.UP)

    override fun onDown(): InputResult = step(GridDirection2D.DOWN)

    override fun onLeft(): InputResult = step(GridDirection2D.LEFT)

    override fun onRight(): InputResult = step(GridDirection2D.RIGHT)

    private fun step(direction: GridDirection2D): InputResult = heardAs(editor.stepOnGrid(direction, columns()))

    override fun onBack(): InputResult {
        if (state.isHolding) editor.putBack() else onDone()
        return InputResult.handled(SoundType.BACK)
    }

    override fun onPrevTrigger(): InputResult = onPrevSection()

    override fun onNextTrigger(): InputResult = onNextSection()

    override fun onMenu(): InputResult = InputResult.handled(SoundType.SILENT)

    override fun onSelect(): InputResult = InputResult.handled(SoundType.SILENT)
}
