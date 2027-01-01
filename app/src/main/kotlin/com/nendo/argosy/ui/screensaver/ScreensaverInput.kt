package com.nendo.argosy.ui.screensaver

import com.nendo.argosy.ui.input.InputHandler
import com.nendo.argosy.ui.input.InputResult

/**
 * Takes every button while the screensaver is up. Each one calls [onWake], and confirm [onOpenGame].
 */
class ScreensaverInput(private val onWake: () -> Unit, private val onOpenGame: () -> Unit) : InputHandler {
    private fun wake(): InputResult {
        onWake()
        return InputResult.HANDLED
    }

    override fun onConfirm(): InputResult {
        onOpenGame()
        return wake()
    }

    override fun onUp(): InputResult = wake()
    override fun onDown(): InputResult = wake()
    override fun onLeft(): InputResult = wake()
    override fun onRight(): InputResult = wake()
    override fun onBack(): InputResult = wake()
    override fun onMenu(): InputResult = wake()
    override fun onSecondaryAction(): InputResult = wake()
    override fun onContextMenu(): InputResult = wake()
    override fun onPrevSection(): InputResult = wake()
    override fun onNextSection(): InputResult = wake()
    override fun onPrevTrigger(): InputResult = wake()
    override fun onNextTrigger(): InputResult = wake()
    override fun onSelect(): InputResult = wake()
    override fun onLeftStickClick(): InputResult = wake()
    override fun onRightStickClick(): InputResult = wake()
    override fun onRightStickUp(): InputResult = wake()
    override fun onRightStickDown(): InputResult = wake()
    override fun onRightStickLeft(): InputResult = wake()
    override fun onRightStickRight(): InputResult = wake()
    override fun onLongConfirm(): InputResult = wake()
    override fun onLongSelect(): InputResult = wake()
    override fun onLongSecondaryAction(): InputResult = wake()
    override fun onLongContextMenu(): InputResult = wake()
    override fun onLongBack(): InputResult = wake()
}
