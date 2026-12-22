package com.nendo.argosy.hardware.vpad

import android.view.KeyEvent
import android.view.MotionEvent
import com.nendo.argosy.data.repository.InputSource
import com.nendo.argosy.data.repository.MappedKeys

/**
 * Android keycodes and axis ids for the key layout labels a pad reports, so daemon decisions run
 * on the same values the app's mapping stores.
 */
object AndroidCodes {
    val KEYCODES: Map<String, Int> = linkedMapOf(
        "BUTTON_A" to KeyEvent.KEYCODE_BUTTON_A,
        "BUTTON_B" to KeyEvent.KEYCODE_BUTTON_B,
        "BUTTON_C" to KeyEvent.KEYCODE_BUTTON_C,
        "BUTTON_X" to KeyEvent.KEYCODE_BUTTON_X,
        "BUTTON_Y" to KeyEvent.KEYCODE_BUTTON_Y,
        "BUTTON_Z" to KeyEvent.KEYCODE_BUTTON_Z,
        "BUTTON_L1" to KeyEvent.KEYCODE_BUTTON_L1,
        "BUTTON_R1" to KeyEvent.KEYCODE_BUTTON_R1,
        "BUTTON_L2" to KeyEvent.KEYCODE_BUTTON_L2,
        "BUTTON_R2" to KeyEvent.KEYCODE_BUTTON_R2,
        "BUTTON_SELECT" to KeyEvent.KEYCODE_BUTTON_SELECT,
        "BUTTON_START" to KeyEvent.KEYCODE_BUTTON_START,
        "BUTTON_MODE" to KeyEvent.KEYCODE_BUTTON_MODE,
        "BUTTON_THUMBL" to KeyEvent.KEYCODE_BUTTON_THUMBL,
        "BUTTON_THUMBR" to KeyEvent.KEYCODE_BUTTON_THUMBR,
        "DPAD_UP" to KeyEvent.KEYCODE_DPAD_UP,
        "DPAD_DOWN" to KeyEvent.KEYCODE_DPAD_DOWN,
        "DPAD_LEFT" to KeyEvent.KEYCODE_DPAD_LEFT,
        "DPAD_RIGHT" to KeyEvent.KEYCODE_DPAD_RIGHT
    ).apply { (1..16).forEach { put("BUTTON_$it", KeyEvent.KEYCODE_BUTTON_1 + it - 1) } }

    private val LABELS: Map<Int, String> = KEYCODES.entries.associate { it.value to it.key }

    val AXES: Map<String, Int> = linkedMapOf(
        "X" to MotionEvent.AXIS_X,
        "Y" to MotionEvent.AXIS_Y,
        "Z" to MotionEvent.AXIS_Z,
        "RZ" to MotionEvent.AXIS_RZ,
        "HAT_X" to MotionEvent.AXIS_HAT_X,
        "HAT_Y" to MotionEvent.AXIS_HAT_Y
    )

    fun keyCodeOf(label: String): Int? = KEYCODES[label]

    fun labelOf(keyCode: Int): String? = LABELS[keyCode]
}

/**
 * One analog trigger of a Pn. Android reports each Pn trigger under both [axes]: the trigger axis
 * and its compat twin.
 */
enum class TriggerSide(val keyCode: Int, val absCode: Int, val axes: List<Int>) {
    LEFT(KeyEvent.KEYCODE_BUTTON_L2, VirtualPadLayout.ABS_BRAKE, listOf(MotionEvent.AXIS_LTRIGGER, MotionEvent.AXIS_BRAKE)),
    RIGHT(KeyEvent.KEYCODE_BUTTON_R2, VirtualPadLayout.ABS_GAS, listOf(MotionEvent.AXIS_RTRIGGER, MotionEvent.AXIS_GAS));

    companion object {
        fun ofKey(keyCode: Int): TriggerSide? = entries.firstOrNull { it.keyCode == keyCode }

        fun ofAbs(absCode: Int): TriggerSide? = entries.firstOrNull { it.absCode == absCode }
    }
}

/**
 * The session mapping of one physical pad as the daemon applies it, keyed the way the app stores
 * it: [mapping] from [InputSource] to retro button, resolved for [platformSlug].
 */
data class PadRemap(val mapping: Map<InputSource, Int>, val platformSlug: String?) {
    private val analog = MappedKeys.analogBindings(mapping)

    fun keyOutput(keyCode: Int): Int = MappedKeys.resolve(mapping, keyCode, platformSlug)

    fun analogOutput(axis: Int, positive: Boolean): Int? =
        analog[InputSource.AnalogDirection(axis, positive)]?.let(MappedKeys::keyCodeOf)

    fun bindsAnyAxis(axes: Collection<Int>): Boolean = analog.keys.any { it.axis in axes }

    /**
     * Whether [side]'s analog value reaches the Pn unchanged: its button resolves to itself and no
     * analog direction of its axes is bound.
     */
    fun passesTrigger(side: TriggerSide): Boolean =
        keyOutput(side.keyCode) == side.keyCode && !bindsAnyAxis(side.axes)
}
