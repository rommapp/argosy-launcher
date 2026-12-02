package com.nendo.argosy.ui.home.grid

import com.nendo.argosy.core.input.SoundType
import com.nendo.argosy.ui.input.InputHandler
import com.nendo.argosy.ui.input.InputResult

/**
 * Gamepad input for the full-screen picker open over the custom grid. It takes every button, so
 * nothing reaches the grid behind it.
 */
class GridPickerInput(private val picker: GridPickerController) : InputHandler {

    override fun onUp(): InputResult = moved(picker.move(-1))

    override fun onDown(): InputResult = moved(picker.move(1))

    override fun onLeft(): InputResult = sectioned(picker.moveSideways(-1))

    override fun onRight(): InputResult = sectioned(picker.moveSideways(1))

    override fun onPrevSection(): InputResult = sectioned(picker.cycleTab(-1))

    override fun onNextSection(): InputResult = sectioned(picker.cycleTab(1))

    override fun onPrevTrigger(): InputResult = moved(picker.jumpLetter(forward = false))

    override fun onNextTrigger(): InputResult = moved(picker.jumpLetter(forward = true))

    override fun onConfirm(): InputResult {
        picker.confirm()
        return InputResult.handled(SoundType.SELECT)
    }

    override fun onBack(): InputResult {
        picker.back()
        return InputResult.handled(SoundType.CLOSE_MODAL)
    }

    override fun onSecondaryAction(): InputResult =
        if (picker.openSearch()) InputResult.HANDLED else InputResult.handled(SoundType.BOUNDARY)

    override fun onMenu(): InputResult = InputResult.HANDLED
    override fun onContextMenu(): InputResult = InputResult.HANDLED
    override fun onSelect(): InputResult = InputResult.HANDLED
    override fun onLongSelect(): InputResult = InputResult.HANDLED
    override fun onLeftStickClick(): InputResult = InputResult.HANDLED
    override fun onRightStickClick(): InputResult = InputResult.HANDLED
    override fun onLongConfirm(): InputResult = InputResult.HANDLED

    private fun moved(done: Boolean): InputResult =
        if (done) InputResult.HANDLED else InputResult.handled(SoundType.BOUNDARY)

    private fun sectioned(done: Boolean): InputResult =
        if (done) InputResult.handled(SoundType.SECTION_CHANGE) else InputResult.handled(SoundType.BOUNDARY)
}
