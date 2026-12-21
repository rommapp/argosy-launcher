package com.nendo.argosy.ui.input

import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.InputDevice
import android.view.KeyEvent
import android.view.MotionEvent
import java.util.Collections
import java.util.IdentityHashMap
import javax.inject.Inject
import javax.inject.Singleton

/**
 * L2 and R2 for launcher windows, read from the trigger axes through [TriggerPull]. A window
 * passes its joystick motion to [onMotion] and every key event through [admitKey]; a digital
 * trigger key from a pad that also reports the trigger axis is dropped, so the axis alone decides.
 */
@Singleton
class LauncherTriggers @Inject constructor() {

    private data class PullKey(val deviceId: Int, val keyCode: Int)

    private class Hold(val dispatch: (KeyEvent) -> Unit, var nextAt: Long, var repeatCount: Int = 0)

    private val pulls = mutableMapOf<PullKey, TriggerPull>()
    private val holds = mutableMapOf<PullKey, Hold>()
    private val handler = Handler(Looper.getMainLooper())
    private val synthesized: MutableSet<KeyEvent> =
        Collections.newSetFromMap(IdentityHashMap<KeyEvent, Boolean>())

    fun onMotion(event: MotionEvent, dispatch: (KeyEvent) -> Unit) {
        val device = event.device ?: return
        TRIGGER_KEYS.forEach { keyCode ->
            val axes = TriggerAxisKeyEmitter.TRIGGER_AXES.filter { it.second == keyCode }.map { it.first }
            if (axes.none { device.getMotionRange(it) != null }) return@forEach
            val depth = axes.maxOf { event.getAxisValue(it) }
            val key = PullKey(device.id, keyCode)
            val signals = pulls.getOrPut(key) { TriggerPull() }.update(depth)
            signals.forEach { apply(key, it, dispatch) }
        }
    }

    fun admitKey(event: KeyEvent): Boolean {
        if (event.keyCode !in TRIGGER_KEYS) return true
        if (synthesized.remove(event)) return true
        if (reportsTriggerAxis(event.device, event.keyCode)) return false
        return pulls.none { (key, pull) -> key.keyCode == event.keyCode && !pull.isIdle }
    }

    private fun apply(key: PullKey, signal: TriggerPull.Signal, dispatch: (KeyEvent) -> Unit) {
        when (signal) {
            TriggerPull.Signal.DOWN -> dispatch(keyEvent(key, KeyEvent.ACTION_DOWN, 0))
            TriggerPull.Signal.UP -> dispatch(keyEvent(key, KeyEvent.ACTION_UP, 0))
            TriggerPull.Signal.HOLD_START -> {
                holds[key] = Hold(dispatch, nextAt = SystemClock.uptimeMillis() + REPEAT_DELAY_MS)
                scheduleRepeat(key)
            }
            TriggerPull.Signal.HOLD_END -> {
                holds.remove(key)
                handler.removeCallbacksAndMessages(key)
            }
        }
    }

    private fun scheduleRepeat(key: PullKey) {
        val at = holds[key]?.nextAt ?: return
        handler.postAtTime({
            val hold = holds[key] ?: return@postAtTime
            if (InputDevice.getDevice(key.deviceId) == null) {
                holds.remove(key)
                pulls.remove(key)
                return@postAtTime
            }
            hold.repeatCount += 1
            hold.dispatch(keyEvent(key, KeyEvent.ACTION_DOWN, hold.repeatCount))
            hold.nextAt = maxOf(hold.nextAt + REPEAT_INTERVAL_MS, SystemClock.uptimeMillis())
            scheduleRepeat(key)
        }, key, at)
    }

    private fun reportsTriggerAxis(device: InputDevice?, keyCode: Int): Boolean {
        device ?: return false
        return TriggerAxisKeyEmitter.TRIGGER_AXES
            .any { (axis, code) -> code == keyCode && device.getMotionRange(axis) != null }
    }

    private fun keyEvent(key: PullKey, action: Int, repeatCount: Int): KeyEvent {
        val now = SystemClock.uptimeMillis()
        val event = KeyEvent(
            now,
            now,
            action,
            key.keyCode,
            repeatCount,
            0,
            key.deviceId,
            0,
            KeyEvent.FLAG_FROM_SYSTEM,
            InputDevice.SOURCE_GAMEPAD
        )
        synthesized.add(event)
        return event
    }

    companion object {
        const val REPEAT_DELAY_MS = 400L
        const val REPEAT_INTERVAL_MS = 200L
        private val TRIGGER_KEYS = listOf(KeyEvent.KEYCODE_BUTTON_L2, KeyEvent.KEYCODE_BUTTON_R2)
    }
}
