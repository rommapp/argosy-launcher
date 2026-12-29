package com.nendo.argosy.core.input.pads

import android.view.InputDevice
import android.view.KeyEvent
import android.view.MotionEvent

/**
 * Corrects input from pads whose buttons arrive under the wrong codes, and joins or turns seated
 * Joy-Con halves. Every window that takes gamepad input passes its events through here first. An
 * event that needs nothing comes back as it is, and one already translated is left alone.
 */
object PadInput {
    private const val TRANSLATED_MOTION = 0x100

    private val presses = PadPresses()
    private val systemPresses = PadPresses()
    private val sticks = JoyConSticks()

    /**
     * [event] as the player means it, or null for a button without a job. A Joy-Con key stays
     * untouched while a seat screen is open, which reads the halves itself.
     */
    fun translate(event: KeyEvent): KeyEvent? {
        if (event.scanCode == 0) return event
        if (SeatScreens.open.value && event.device?.let(JoyCons::halfOf) != null) return event
        val target = presses.targetOf(event) { keyFor(event) } ?: return event
        if (target.keyCode == KeyEvent.KEYCODE_UNKNOWN) return null
        return KeyEvent(
            event.downTime, event.eventTime, event.action, target.keyCode,
            event.repeatCount, event.metaState, target.deviceId, 0, event.flags, event.source
        )
    }

    /**
     * Whether [event] is a Joy-Con's stick as [translate] returned it.
     */
    fun isTranslated(event: MotionEvent): Boolean = event.edgeFlags and TRANSLATED_MOTION != 0

    fun translate(event: MotionEvent): MotionEvent {
        if (!event.isFromSource(InputDevice.SOURCE_CLASS_JOYSTICK) || isTranslated(event)) return event
        val half = event.device?.let(JoyCons::halfOf) ?: return event
        val (x, y) = ownStick(half.side, event)
        val role = JoyCons.roleOf(half)
        return event.with(sticks.onStick(half, role, JoyCons.isTurned(half, role), x, y), half.side)
    }

    /**
     * The keycode [event] stands for once corrected, for the reader that sees every key before the
     * windows do and can't hand on a changed event.
     */
    fun systemKeyCodeOf(event: KeyEvent): Int {
        if (event.scanCode == 0) return event.keyCode
        return systemPresses.targetOf(event) { keyFor(event) }?.keyCode ?: event.keyCode
    }

    internal fun keyFor(event: KeyEvent): PadKey? {
        val device = event.device ?: return null
        val half = JoyCons.halfOf(device)
        if (half == null) {
            return HoriSwitchPads.keyCodeFor(device.vendorId, device.productId, device.name, event.scanCode, event.keyCode)
                ?.let { PadKey(event.deviceId, it) }
        }
        val role = JoyCons.roleOf(half)
        val deviceId = (role as? JoyConRole.Paired)?.leftDeviceId ?: half.deviceId
        return PadKey(deviceId, JoyConButtons.keyCodeFor(half.side, event.scanCode, JoyCons.isTurned(half, role)))
    }

    private fun ownStick(side: JoyConSide, event: MotionEvent): Pair<Float, Float> = when (side) {
        JoyConSide.LEFT -> event.getAxisValue(MotionEvent.AXIS_X) to event.getAxisValue(MotionEvent.AXIS_Y)
        JoyConSide.RIGHT ->
            event.either(MotionEvent.AXIS_RX, MotionEvent.AXIS_Z) to event.either(MotionEvent.AXIS_RY, MotionEvent.AXIS_RZ)
    }

    private fun MotionEvent.either(axis: Int, fallback: Int): Float =
        getAxisValue(axis).takeIf { it != 0f } ?: getAxisValue(fallback)

    private fun MotionEvent.with(sticks: PadSticks, side: JoyConSide): MotionEvent {
        val pointer = MotionEvent.PointerProperties().also { getPointerProperties(0, it) }
        val axes = MotionEvent.PointerCoords().apply {
            setAxisValue(MotionEvent.AXIS_X, sticks.leftX)
            setAxisValue(MotionEvent.AXIS_Y, sticks.leftY)
            setAxisValue(MotionEvent.AXIS_Z, sticks.rightX)
            setAxisValue(MotionEvent.AXIS_RZ, sticks.rightY)
        }
        return MotionEvent.obtain(
            downTime, eventTime, action, 1, arrayOf(pointer), arrayOf(axes), metaState, buttonState,
            xPrecision, yPrecision, sticks.deviceId, TRANSLATED_MOTION or side.ordinal, source, flags
        )
    }
}

/**
 * The key a press counts as: [keyCode] on the input device [deviceId].
 */
data class PadKey(val deviceId: Int, val keyCode: Int)

internal class PadPresses {
    private val held = mutableMapOf<Pair<Int, Int>, PadKey>()

    fun targetOf(event: KeyEvent, resolve: () -> PadKey?): PadKey? {
        val button = event.deviceId to event.scanCode
        return when {
            event.action == KeyEvent.ACTION_UP -> held.remove(button) ?: resolve()
            event.repeatCount > 0 -> held[button] ?: resolve()
            else -> resolve().also { target -> if (target == null) held.remove(button) else held[button] = target }
        }
    }
}
