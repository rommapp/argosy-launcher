package com.nendo.argosy.ui.input

import com.nendo.argosy.core.input.SoundType

data class InputResult(
    val handled: Boolean,
    val soundOverride: SoundType? = null,
    val hapticOverride: HapticPattern? = null
) {
    companion object {
        val UNHANDLED = InputResult(handled = false)
        val HANDLED = InputResult(handled = true)

        fun handled(soundOverride: SoundType? = null) = InputResult(
            handled = true,
            soundOverride = soundOverride
        )

        fun toggled(enabled: Boolean, sound: SoundType = SoundType.TOGGLE) = InputResult(
            handled = true,
            soundOverride = sound,
            hapticOverride = if (enabled) HapticPattern.TOGGLE_ON else HapticPattern.TOGGLE_OFF
        )
    }
}

interface InputHandler {
    fun onUp(): InputResult = InputResult.UNHANDLED
    fun onDown(): InputResult = InputResult.UNHANDLED
    fun onLeft(): InputResult = InputResult.UNHANDLED
    fun onRight(): InputResult = InputResult.UNHANDLED
    fun onConfirm(): InputResult = InputResult.UNHANDLED
    fun onBack(): InputResult = InputResult.UNHANDLED
    fun onMenu(): InputResult = InputResult.UNHANDLED
    fun onSecondaryAction(): InputResult = InputResult.UNHANDLED
    fun onContextMenu(): InputResult = InputResult.UNHANDLED
    fun onPrevSection(): InputResult = InputResult.UNHANDLED
    fun onNextSection(): InputResult = InputResult.UNHANDLED
    fun onPrevTrigger(): InputResult = InputResult.UNHANDLED
    fun onNextTrigger(): InputResult = InputResult.UNHANDLED
    fun onSelect(): InputResult = InputResult.UNHANDLED
    fun onLeftStickClick(): InputResult = InputResult.UNHANDLED
    fun onRightStickClick(): InputResult = InputResult.UNHANDLED
    fun onRightStickUp(): InputResult = InputResult.UNHANDLED
    fun onRightStickDown(): InputResult = InputResult.UNHANDLED
    fun onRightStickLeft(): InputResult = InputResult.UNHANDLED
    fun onRightStickRight(): InputResult = InputResult.UNHANDLED
    fun onLongConfirm(): InputResult = InputResult.UNHANDLED
    fun onLongSelect(): InputResult = InputResult.UNHANDLED
    fun onLongSecondaryAction(): InputResult = InputResult.UNHANDLED
    fun onLongContextMenu(): InputResult = InputResult.UNHANDLED
    fun onLongBack(): InputResult = InputResult.UNHANDLED

    /**
     * True while this handler binds an action to holding the button behind [event]
     * ([GamepadEvent.SecondaryAction], [GamepadEvent.ContextMenu] or [GamepadEvent.Back]). The
     * press is then delivered on release, and a hold past the threshold arrives as the matching
     * long event instead. Back is asked only while the app-wide hold for the quick panel is off.
     */
    fun armsHold(event: GamepadEvent): Boolean = false
}
