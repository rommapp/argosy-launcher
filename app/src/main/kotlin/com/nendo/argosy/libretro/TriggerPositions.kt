package com.nendo.argosy.libretro

import android.view.InputDevice
import android.view.KeyEvent
import android.view.MotionEvent
import com.nendo.argosy.ui.input.TriggerAxisKeyEmitter

class TriggerPositions(
    private val inputMapper: ControllerInputMapper,
    private val portOf: (InputDevice) -> Int,
    private val holdOn: (device: InputDevice, triggerKeyCode: Int) -> Hold,
    private val send: (keyCode: Int, position: Float, port: Int) -> Unit
) {
    enum class Hold { NONE, WHILE_WAITING, UNTIL_RELEASED }

    private data class Target(val deviceId: Int, val port: Int, val keyCode: Int)
    private class Reading(val device: InputDevice, val port: Int, val depths: Map<Int, Float>)

    private val readings = mutableMapOf<Int, Reading>()
    private val sent = mutableMapOf<Target, Float>()
    private val mutedAxes = mutableSetOf<Pair<Int, Int>>()

    fun onMotion(event: MotionEvent) {
        if (event.source and InputDevice.SOURCE_JOYSTICK != InputDevice.SOURCE_JOYSTICK) return
        val device = event.device ?: return
        val port = portOf(device)
        if (port < 0) return
        val depths = TriggerAxisKeyEmitter.TRIGGER_AXES.associate { (axis, _) -> axis to pressDepth(event.getAxisValue(axis)) }
        val reading = Reading(device, port, depths)
        readings[device.id] = reading
        apply(reading)
    }

    fun refresh() = readings.values.forEach(::apply)

    fun releaseAll() {
        readings.clear()
        sent.keys.toList().forEach(::release)
    }

    private fun apply(reading: Reading) {
        val device = reading.device
        val positions = mutableMapOf<Target, Float>()
        for ((axis, triggerKeyCode) in TriggerAxisKeyEmitter.TRIGGER_AXES) {
            val depth = reading.depths.getValue(axis)
            if (!reachesCore(device, axis, triggerKeyCode, depth)) continue
            val keyCode = inputMapper.keyForTriggerAxis(device, axis, triggerKeyCode)
            if (keyCode == KeyEvent.KEYCODE_UNKNOWN) continue
            val target = Target(device.id, reading.port, keyCode)
            positions[target] = maxOf(depth, positions[target] ?: 0f)
        }

        sent.keys.filter { it.deviceId == device.id && it !in positions }.forEach(::release)
        for ((target, position) in positions) {
            if (sent.put(target, position) != position) send(target.keyCode, position, target.port)
        }
    }

    private fun release(target: Target) {
        sent.remove(target)
        send(target.keyCode, 0f, target.port)
    }

    private fun reachesCore(device: InputDevice, axis: Int, triggerKeyCode: Int, depth: Float): Boolean {
        val id = device.id to axis
        if (depth == 0f) {
            mutedAxes.remove(id)
            return false
        }
        val hold = holdOn(device, triggerKeyCode)
        if (hold == Hold.UNTIL_RELEASED) mutedAxes.add(id)
        return hold == Hold.NONE && id !in mutedAxes
    }

    companion object {
        private const val AT_REST = 0.05f
        private const val FULLY_PRESSED = 0.95f

        internal fun pressDepth(axisValue: Float): Float =
            ((axisValue - AT_REST) / (FULLY_PRESSED - AT_REST)).coerceIn(0f, 1f)
    }
}
