package com.nendo.argosy.ui.input

import android.view.InputDevice
import android.view.KeyEvent
import android.view.MotionEvent
import java.util.Collections
import java.util.IdentityHashMap
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class TriggerAxisKeyEmitter @Inject constructor() {
    private sealed interface Holder {
        data class Axis(val deviceId: Int, val axis: Int) : Holder
        data class Key(val deviceId: Int) : Holder
    }

    private val pressedAxes = mutableMapOf<Pair<Int, Int>, Boolean>()
    private val holders = mutableMapOf<Int, MutableSet<Holder>>()
    private val synthesized: MutableSet<KeyEvent> =
        Collections.newSetFromMap(IdentityHashMap<KeyEvent, Boolean>())

    internal data class AxisEdge(val deviceId: Int, val axis: Int, val keyCode: Int, val pressed: Boolean)

    fun emit(event: MotionEvent): List<KeyEvent> =
        axisEdges(event).filter(::admitAxisEdge).map { edge ->
            buildKeyEvent(event, edge).also(synthesized::add)
        }

    internal fun admitAxisEdge(edge: AxisEdge): Boolean =
        changesPress(edge.keyCode, Holder.Axis(edge.deviceId, edge.axis), edge.pressed)

    /**
     * False for an L2/R2 key event that duplicates a trigger press another axis or device already
     * holds. Every key event an activity using [emit] dispatches must pass through here first.
     */
    fun admitKey(event: KeyEvent): Boolean {
        if (synthesized.remove(event)) return true
        if (event.keyCode !in TRIGGER_KEYS) return true
        val holder = Holder.Key(event.deviceId)
        return when (event.action) {
            KeyEvent.ACTION_DOWN ->
                if (event.repeatCount > 0) {
                    holders[event.keyCode]?.contains(holder) == true
                } else {
                    changesPress(event.keyCode, holder, pressed = true)
                }
            KeyEvent.ACTION_UP -> changesPress(event.keyCode, holder, pressed = false)
            else -> true
        }
    }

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

    fun forget(deviceId: Int) {
        pressedAxes.keys.removeAll { it.first == deviceId }
        holders.values.forEach { set ->
            set.removeAll {
                when (it) {
                    is Holder.Axis -> it.deviceId == deviceId
                    is Holder.Key -> it.deviceId == deviceId
                }
            }
        }
    }

    private fun changesPress(keyCode: Int, holder: Holder, pressed: Boolean): Boolean {
        val set = holders.getOrPut(keyCode) { mutableSetOf() }
        return if (pressed) {
            val wasIdle = set.isEmpty()
            if (set.add(holder)) {
                wasIdle
            } else {
                set.retainAll { it == holder }
                true
            }
        } else {
            set.remove(holder) && set.isEmpty()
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
        private const val PRESS_THRESHOLD = 0.6f
        private const val RELEASE_THRESHOLD = 0.3f
        private val TRIGGER_AXES = listOf(
            MotionEvent.AXIS_LTRIGGER to KeyEvent.KEYCODE_BUTTON_L2,
            MotionEvent.AXIS_BRAKE to KeyEvent.KEYCODE_BUTTON_L2,
            MotionEvent.AXIS_RTRIGGER to KeyEvent.KEYCODE_BUTTON_R2,
            MotionEvent.AXIS_GAS to KeyEvent.KEYCODE_BUTTON_R2
        )
        private val TRIGGER_KEYS = setOf(KeyEvent.KEYCODE_BUTTON_L2, KeyEvent.KEYCODE_BUTTON_R2)

        fun keyCodeForAxis(axis: Int): Int? = TRIGGER_AXES.firstOrNull { it.first == axis }?.second
    }
}
