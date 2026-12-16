package com.nendo.argosy.ui.inputtour

import com.nendo.argosy.core.input.SoundType
import com.nendo.argosy.ui.components.InputButton
import com.nendo.argosy.ui.input.GamepadEvent
import com.nendo.argosy.ui.input.InputHandler
import com.nendo.argosy.ui.input.InputResult

/**
 * The tour's gamepad input while it is open. It claims every button, so nothing reaches the
 * screen under it; a taught button pulses on the drawing and drives the card's demo.
 */
class InputTourInputHandler(
    private val tour: InputTourController,
    private val onFinish: () -> Unit,
    private val onOpenControls: () -> Unit
) : InputHandler {

    override fun onUp(): InputResult = moved(tour.moveVertical(-1))

    override fun onDown(): InputResult = moved(tour.moveVertical(1))

    override fun onLeft(): InputResult = moved(tour.moveHorizontal(-1))

    override fun onRight(): InputResult = moved(tour.moveHorizontal(1))

    override fun onConfirm(): InputResult {
        tour.press(InputButton.A)
        return when (tour.state.value.focus) {
            TourFocus.ICONS, TourFocus.VIEW -> InputResult.handled(SoundType.SILENT)
            TourFocus.PANEL_TOGGLE -> tour.togglePanelInEmulators()?.let { InputResult.toggled(it) } ?: InputResult.HANDLED
            TourFocus.BACK, TourFocus.CONTROLS, TourFocus.NEXT -> {
                when (tour.confirm()) {
                    TourExit.DONE -> onFinish()
                    TourExit.CONTROLS -> onOpenControls()
                    null -> Unit
                }
                InputResult.HANDLED
            }
        }
    }

    override fun onLongConfirm(): InputResult = pulse(InputButton.A, hold = true)

    override fun onBack(): InputResult {
        tour.press(InputButton.B)
        return if (tour.back()) InputResult.HANDLED else InputResult.handled(SoundType.BOUNDARY)
    }

    override fun onLongBack(): InputResult = pulse(InputButton.B, hold = true)

    override fun armsHold(event: GamepadEvent): Boolean = event == GamepadEvent.Back

    override fun onContextMenu(): InputResult = pulse(InputButton.X)

    override fun onSecondaryAction(): InputResult = pulse(InputButton.Y)

    override fun onSelect(): InputResult = pulse(InputButton.SELECT)

    override fun onLongSelect(): InputResult = InputResult.HANDLED

    override fun onMenu(): InputResult = InputResult.HANDLED

    override fun onPrevSection(): InputResult = pulse(InputButton.LB)

    override fun onNextSection(): InputResult = pulse(InputButton.RB)

    override fun onPrevTrigger(): InputResult = pulse(InputButton.LT)

    override fun onNextTrigger(): InputResult = pulse(InputButton.RT)

    override fun onLeftStickClick(): InputResult = pulse(InputButton.LEFT_STICK_CLICK)

    override fun onRightStickClick(): InputResult = pulse(InputButton.RIGHT_STICK_CLICK)

    override fun onRightStickUp(): InputResult = InputResult.HANDLED

    override fun onRightStickDown(): InputResult = InputResult.HANDLED

    override fun onRightStickLeft(): InputResult = InputResult.HANDLED

    override fun onRightStickRight(): InputResult = InputResult.HANDLED

    private fun pulse(button: InputButton, hold: Boolean = false): InputResult {
        tour.press(button, hold)
        return InputResult.HANDLED
    }

    private fun moved(changed: Boolean): InputResult =
        if (changed) InputResult.HANDLED else InputResult.handled(SoundType.BOUNDARY)
}
