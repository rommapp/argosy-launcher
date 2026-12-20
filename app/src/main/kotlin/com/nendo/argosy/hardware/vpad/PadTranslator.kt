package com.nendo.argosy.hardware.vpad

import com.nendo.argosy.hardware.vpad.VirtualPadLayout.EV_ABS
import com.nendo.argosy.hardware.vpad.VirtualPadLayout.EV_KEY
import com.nendo.argosy.hardware.vpad.VirtualPadLayout.EV_SYN
import com.nendo.argosy.hardware.vpad.VirtualPadLayout.SYN_REPORT

/**
 * The range one source absolute axis reports, from `EVIOCGABS`.
 */
data class AbsRange(val min: Int, val max: Int)

/**
 * One evdev event bound for a Pn ([Target.PAD]) or for `Argosy Keys` ([Target.KEYS]).
 */
data class OutEvent(val target: Target, val type: Int, val code: Int, val value: Int) {
    enum class Target { PAD, KEYS }
}

/**
 * Turns one source node's evdev events, read through its own key layout, into Pn and
 * `Argosy Keys` events that Android reports as the same keycodes and axes. An up is emitted only
 * for a down this translator emitted.
 */
class PadTranslator(
    private val layout: KeyLayout,
    private val ranges: Map<Int, AbsRange>
) {
    private val padDown = mutableSetOf<Int>()
    private val keysDown = mutableSetOf<Int>()
    private val dpad = mutableSetOf<String>()
    private var hatAxisX = 0
    private var hatAxisY = 0
    private var lastHatX = 0
    private var lastHatY = 0
    private val pending = mutableListOf<OutEvent>()
    private val heldLabels = mutableSetOf<String>()
    private val rightStickFromRx = layout.mappedAxisLabels.none { it == "Z" || it == "RZ" }

    /**
     * Android keycode labels held right now, after the source key layout.
     */
    val held: Set<String> get() = heldLabels

    fun onEvent(type: Int, code: Int, value: Int): List<OutEvent> {
        when (type) {
            EV_KEY -> onKey(code, value)
            EV_ABS -> onAbs(code, value)
            EV_SYN -> if (code == SYN_REPORT) return flush()
        }
        return emptyList()
    }

    /**
     * Releases everything this source holds on the Pn and `Argosy Keys` and centres every axis.
     */
    fun neutral(): List<OutEvent> {
        pending.clear()
        padDown.forEach { pending += OutEvent(OutEvent.Target.PAD, EV_KEY, it, 0) }
        keysDown.forEach { pending += OutEvent(OutEvent.Target.KEYS, EV_KEY, it, 0) }
        padDown.clear()
        keysDown.clear()
        heldLabels.clear()
        dpad.clear()
        hatAxisX = 0
        hatAxisY = 0
        (VirtualPadLayout.STICK_AXES.values + VirtualPadLayout.ABS_GAS + VirtualPadLayout.ABS_BRAKE).forEach {
            pending += OutEvent(OutEvent.Target.PAD, EV_ABS, it, 0)
        }
        return flush(forceHat = true)
    }

    private fun onKey(code: Int, value: Int) {
        val label = layout.keyLabel(code) ?: return
        val down = value != 0
        if (value == 2) return
        if (down) heldLabels += label else heldLabels -= label
        when {
            label in VirtualPadLayout.DPAD_LABELS -> if (down) dpad += label else dpad -= label
            label in VirtualPadLayout.BUTTON_CODES -> key(OutEvent.Target.PAD, VirtualPadLayout.BUTTON_CODES.getValue(label), down, padDown)
            label in VirtualPadLayout.PASSTHROUGH_CODES -> key(OutEvent.Target.KEYS, VirtualPadLayout.PASSTHROUGH_CODES.getValue(label), down, keysDown)
        }
    }

    private fun key(target: OutEvent.Target, code: Int, down: Boolean, downSet: MutableSet<Int>) {
        if (down) {
            if (downSet.add(code)) pending += OutEvent(target, EV_KEY, code, 1)
        } else if (downSet.remove(code)) {
            pending += OutEvent(target, EV_KEY, code, 0)
        }
    }

    private fun onAbs(code: Int, value: Int) {
        val mapping = layout.axisMapping(code) ?: return
        val range = ranges[code] ?: return
        when (mapping.mode) {
            AxisMode.NORMAL -> axis(mapping.axis, value, range, invert = false)
            AxisMode.INVERT -> axis(mapping.axis, value, range, invert = true)
            AxisMode.SPLIT -> {
                val high = mapping.highAxis ?: return
                val lowSpan = AbsRange(range.min, mapping.splitValue)
                val highSpan = AbsRange(mapping.splitValue, range.max)
                if (value <= mapping.splitValue) {
                    axis(mapping.axis, mapping.splitValue - value + range.min, lowSpan, invert = false)
                    axis(high, highSpan.min, highSpan, invert = false)
                } else {
                    axis(mapping.axis, lowSpan.min, lowSpan, invert = false)
                    axis(high, value, highSpan, invert = false)
                }
            }
        }
    }

    private fun axis(label: String, value: Int, range: AbsRange, invert: Boolean) {
        val stickLabel = when (label) {
            "RX" -> "Z".takeIf { rightStickFromRx }
            "RY" -> "RZ".takeIf { rightStickFromRx }
            else -> label
        }
        VirtualPadLayout.STICK_AXES[stickLabel]?.let { out ->
            val scaled = AxisScale.centered(value, range, VirtualPadLayout.STICK_MAX)
            pending += OutEvent(OutEvent.Target.PAD, EV_ABS, out, if (invert) -scaled else scaled)
            return
        }
        VirtualPadLayout.TRIGGER_AXES[label]?.let { out ->
            val scaled = AxisScale.positive(value, range, VirtualPadLayout.TRIGGER_MAX)
            pending += OutEvent(OutEvent.Target.PAD, EV_ABS, out, if (invert) VirtualPadLayout.TRIGGER_MAX - scaled else scaled)
            return
        }
        when (label) {
            "HAT_X" -> hatAxisX = AxisScale.sign(value, range).let { if (invert) -it else it }
            "HAT_Y" -> hatAxisY = AxisScale.sign(value, range).let { if (invert) -it else it }
        }
    }

    private fun flush(forceHat: Boolean = false): List<OutEvent> {
        val hatX = if (hatAxisX != 0) hatAxisX else dpadValue("DPAD_LEFT", "DPAD_RIGHT")
        val hatY = if (hatAxisY != 0) hatAxisY else dpadValue("DPAD_UP", "DPAD_DOWN")
        if (forceHat || hatX != lastHatX) pending += OutEvent(OutEvent.Target.PAD, EV_ABS, VirtualPadLayout.ABS_HAT0X, hatX)
        if (forceHat || hatY != lastHatY) pending += OutEvent(OutEvent.Target.PAD, EV_ABS, VirtualPadLayout.ABS_HAT0Y, hatY)
        lastHatX = hatX
        lastHatY = hatY
        if (pending.isEmpty()) return emptyList()
        val out = pending.toList()
        pending.clear()
        return out
    }

    private fun dpadValue(negative: String, positive: String): Int =
        (if (positive in dpad) 1 else 0) - (if (negative in dpad) 1 else 0)
}

/**
 * Rescales a source axis value onto a Pn axis.
 */
object AxisScale {
    fun centered(value: Int, range: AbsRange, max: Int): Int {
        val span = range.max.toLong() - range.min
        if (span <= 0) return 0
        val clamped = value.coerceIn(range.min, range.max).toLong()
        return (((clamped - range.min) * 2 * max) / span - max).toInt()
    }

    fun positive(value: Int, range: AbsRange, max: Int): Int {
        val span = range.max.toLong() - range.min
        if (span <= 0) return 0
        val clamped = value.coerceIn(range.min, range.max).toLong()
        return (((clamped - range.min) * max) / span).toInt()
    }

    fun sign(value: Int, range: AbsRange): Int {
        val center = (range.min.toLong() + range.max) / 2.0
        return when {
            value > center -> 1
            value < center -> -1
            else -> 0
        }
    }
}
