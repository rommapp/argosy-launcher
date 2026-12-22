package com.nendo.argosy.ui.input

import android.view.InputDevice
import android.view.KeyEvent
import android.view.MotionEvent
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class TriggerAxisKeyEmitter @Inject constructor() {

    private val pressedAxes = mutableMapOf<Pair<Int, Int>, Boolean>()

    internal data class AxisEdge(val deviceId: Int, val axis: Int, val keyCode: Int, val pressed: Boolean)

    fun emitByAxis(event: MotionEvent): List<Pair<Int, KeyEvent>> =
        axisEdges(event).map { edge -> edge.axis to buildKeyEvent(event, edge) }

    internal fun axisEdges(event: MotionEvent): List<AxisEdge> {
        val deviceId = event.device?.id ?: return emptyList()
        return TRIGGER_AXES.mapNotNull { (axis, keyCode) ->
            val key = deviceId to axis
            val wasPressed = pressedAxes[key] ?: false
            val value = event.getAxisValue(axis)
            val isPressed = if (wasPressed) value > RELEASE_THRESHOLD else value > PRESS_THRESHOLD
            if (isPressed == wasPressed) return@mapNotNull null
            pressedAxes[key] = isPressed
            AxisEdge(deviceId, axis, keyCode, isPressed)
        }
    }

    private fun buildKeyEvent(source: MotionEvent, edge: AxisEdge): KeyEvent {
        return KeyEvent(
            source.downTime,
            source.eventTime,
            if (edge.pressed) KeyEvent.ACTION_DOWN else KeyEvent.ACTION_UP,
            edge.keyCode,
            0,
            0,
            edge.deviceId,
            0,
            KeyEvent.FLAG_FROM_SYSTEM,
            InputDevice.SOURCE_GAMEPAD
        )
    }

    companion object {
        internal const val PRESS_THRESHOLD = 0.6f
        internal const val RELEASE_THRESHOLD = 0.3f
        internal val TRIGGER_AXES = listOf(
            MotionEvent.AXIS_LTRIGGER to KeyEvent.KEYCODE_BUTTON_L2,
            MotionEvent.AXIS_BRAKE to KeyEvent.KEYCODE_BUTTON_L2,
            MotionEvent.AXIS_RTRIGGER to KeyEvent.KEYCODE_BUTTON_R2,
            MotionEvent.AXIS_GAS to KeyEvent.KEYCODE_BUTTON_R2
        )

        fun keyCodeForAxis(axis: Int): Int? = TRIGGER_AXES.firstOrNull { it.first == axis }?.second
    }
}
