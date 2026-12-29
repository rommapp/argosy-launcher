package com.nendo.argosy.ui.input

import android.os.SystemClock
import android.view.InputDevice
import android.view.KeyEvent
import android.view.MotionEvent
import com.nendo.argosy.core.input.pads.PadInput
import com.nendo.argosy.core.input.pads.PadKey
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * D-pad keys from a Joy-Con's stick, for a window that leaves menu movement to Android. Android
 * makes those keys from the untranslated stick, which a right half lacks and a sideways one has
 * turned.
 */
class JoyConStickKeys internal constructor(
    private val scope: CoroutineScope,
    private val isConnected: (deviceId: Int) -> Boolean = { InputDevice.getDevice(it) != null },
    private val send: (key: PadKey, action: Int, repeatCount: Int) -> Unit
) {
    constructor(scope: CoroutineScope, dispatch: (KeyEvent) -> Boolean) : this(
        scope,
        send = { key, action, repeatCount ->
            val now = SystemClock.uptimeMillis()
            val source = InputDevice.SOURCE_JOYSTICK
            dispatch(KeyEvent(now, now, action, key.keyCode, repeatCount, 0, key.deviceId, 0, 0, source))
        }
    )

    private val sticks = mutableMapOf<Int, AxisDirectionTracker>()
    private val repeats = mutableMapOf<Int, Job>()

    /**
     * Takes [event] when it comes from a Joy-Con, after [PadInput.translate].
     */
    fun onMotion(event: MotionEvent): Boolean {
        if (!PadInput.isTranslated(event)) return false
        onStick(event.deviceId, event.getAxisValue(MotionEvent.AXIS_X), event.getAxisValue(MotionEvent.AXIS_Y))
        return true
    }

    internal fun onStick(deviceId: Int, x: Float, y: Float) {
        val stick = sticks.getOrPut(deviceId) { AxisDirectionTracker() }
        val before = stick.direction
        stick.update(x, y)
        val now = stick.direction
        if (now == before) return
        repeats.remove(deviceId)?.cancel()
        before?.let(::gamepadEventToKeyCode)?.let { send(PadKey(deviceId, it), KeyEvent.ACTION_UP, 0) }
        val key = now?.let(::gamepadEventToKeyCode)?.let { PadKey(deviceId, it) } ?: return
        send(key, KeyEvent.ACTION_DOWN, 0)
        repeats[deviceId] = scope.launch {
            delay(REPEAT_DELAY_MS)
            var count = 1
            while (isActive && isConnected(deviceId)) {
                send(key, KeyEvent.ACTION_DOWN, count++)
                delay(REPEAT_INTERVAL_MS)
            }
            if (!isActive) return@launch
            sticks.remove(deviceId)
            send(key, KeyEvent.ACTION_UP, 0)
        }
    }

    /**
     * Stops and forgets held directions, once the window loses focus or closes, or its menus stop
     * taking the stick.
     */
    fun clear() {
        repeats.values.forEach { it.cancel() }
        repeats.clear()
        sticks.clear()
    }

    companion object {
        const val REPEAT_DELAY_MS = 400L
        const val REPEAT_INTERVAL_MS = 150L
    }
}
