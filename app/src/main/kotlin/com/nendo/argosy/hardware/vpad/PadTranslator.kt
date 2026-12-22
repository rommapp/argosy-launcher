package com.nendo.argosy.hardware.vpad

import android.view.KeyEvent
import com.nendo.argosy.data.repository.InputSource
import com.nendo.argosy.hardware.vpad.VirtualPadLayout.EV_ABS
import com.nendo.argosy.hardware.vpad.VirtualPadLayout.EV_KEY
import com.nendo.argosy.hardware.vpad.VirtualPadLayout.EV_SYN
import com.nendo.argosy.hardware.vpad.VirtualPadLayout.SYN_REPORT
import com.nendo.argosy.ui.input.TriggerAxisKeyEmitter

/**
 * The range one source absolute axis reports, from `EVIOCGABS`.
 */
data class AbsRange(val min: Int, val max: Int)

/**
 * One evdev event for a Pn, for `Argosy Keys`, or for its raw hotkey channel, where [code] is an
 * Android keycode encoded with the seat through [ActionCodes].
 */
data class OutEvent(val target: Target, val type: Int, val code: Int, val value: Int) {
    enum class Target { PAD, KEYS, ACTION }
}

/**
 * Turns one source node's evdev events into Pn and `Argosy Keys` events, through the source key
 * layout and the [PadRemap] last applied. A press keeps its output until released.
 */
class PadTranslator(
    private val layout: KeyLayout,
    private val ranges: Map<Int, AbsRange>
) {
    private class Press(val output: Int, val forcesTrigger: Boolean)

    private val buttonHolds = mutableMapOf<Int, Int>()
    private val keysDown = mutableSetOf<Int>()
    private val actionHolds = mutableMapOf<Int, Int>()
    private val actionSources = mutableMapOf<String, Int>()
    private val dpadHolds = mutableMapOf<String, Int>()
    private val forcedTriggers = mutableMapOf<TriggerSide, Int>()
    private val pressedAs = mutableMapOf<String, Press>()
    private val analogValues = mutableMapOf<Int, Float>()
    private val triggerValues = mutableMapOf<TriggerSide, Int>()
    private val triggerOut = mutableMapOf<TriggerSide, Int>()
    private val triggerPressed = mutableSetOf<TriggerSide>()
    private val rawHolds = mutableMapOf<String, Int>()
    private val eatenSources = mutableSetOf<String>()
    private var hatAxisX = 0
    private var hatAxisY = 0
    private var lastHatX = 0
    private var lastHatY = 0
    private val pending = mutableListOf<OutEvent>()
    private val heldLabels = mutableSetOf<String>()
    private val rightStickFromRx = layout.mappedAxisLabels.none { it == "Z" || it == "RZ" }
    private var remap: PadRemap? = null

    /**
     * Android keycodes forwarded raw as [OutEvent.Target.ACTION] events.
     */
    var actionKeys: Set<Int> = emptySet()

    /**
     * The live combos read for each new press. A press that completes one, or whose keycode an
     * eaten press already holds, never reaches the Pn, and its release emits nothing there. A
     * change keeps every press already decided as it was.
     */
    var liveCombos: List<EatenCombo> = emptyList()

    /**
     * Android keycode labels held right now, after the source key layout and before any remap.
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
     * Switches the session mapping, null for identity, and returns what changes on the Pn now:
     * analog bindings and trigger pass-through re-evaluated against the latest source values.
     */
    fun applyRemap(next: PadRemap?): List<OutEvent> {
        if (next == remap) return emptyList()
        remap = next
        analogValues.keys.toList().forEach(::evaluateAnalog)
        TriggerSide.entries.forEach(::evaluateTriggerKey)
        return flush()
    }

    /**
     * Releases everything this source holds on the Pn and `Argosy Keys` and centres every axis.
     */
    fun neutral(): List<OutEvent> {
        pending.clear()
        buttonHolds.keys.forEach { pending += OutEvent(OutEvent.Target.PAD, EV_KEY, it, 0) }
        keysDown.forEach { pending += OutEvent(OutEvent.Target.KEYS, EV_KEY, it, 0) }
        actionHolds.keys.forEach { pending += OutEvent(OutEvent.Target.ACTION, EV_KEY, it, 0) }
        buttonHolds.clear()
        keysDown.clear()
        actionHolds.clear()
        actionSources.clear()
        heldLabels.clear()
        dpadHolds.clear()
        forcedTriggers.clear()
        pressedAs.clear()
        analogValues.clear()
        triggerValues.clear()
        triggerOut.clear()
        triggerPressed.clear()
        rawHolds.clear()
        eatenSources.clear()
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
        val keyCode = AndroidCodes.keyCodeOf(label)
        when {
            keyCode != null -> padKey(label, keyCode, down)
            label in VirtualPadLayout.PASSTHROUGH_CODES -> passthrough(VirtualPadLayout.PASSTHROUGH_CODES.getValue(label), down)
        }
    }

    private fun padKey(label: String, keyCode: Int, down: Boolean) {
        val source = "key:$label"
        forwardAction(source, keyCode, down)
        if (down) {
            if (!rawDown(source, keyCode)) press(source, remap?.keyOutput(keyCode) ?: keyCode, keyCode)
        } else {
            rawUp(source)
            release(source)
        }
    }

    private fun rawDown(source: String, keyCode: Int): Boolean {
        if (source in rawHolds) return source in eatenSources
        val heldBefore = rawHolds.values.toSet()
        val eatenKeys = eatenSources.mapNotNullTo(mutableSetOf()) { rawHolds[it] }
        rawHolds[source] = keyCode
        val eaten = keyCode in eatenKeys || liveCombos.any { it.completedBy(keyCode, heldBefore) }
        if (eaten) eatenSources += source
        return eaten
    }

    private fun rawUp(source: String) {
        rawHolds.remove(source)
        eatenSources.remove(source)
    }

    private fun triggerSource(side: TriggerSide) = "trigger:${side.name}"

    private fun triggerEaten(side: TriggerSide): Boolean = eatenSources.any { rawHolds[it] == side.keyCode }

    private fun axisEaten(axis: Int): Boolean = TriggerSide.entries.any { axis in it.axes && triggerEaten(it) }

    private fun passthrough(code: Int, down: Boolean) {
        if (down) {
            if (keysDown.add(code)) pending += OutEvent(OutEvent.Target.KEYS, EV_KEY, code, 1)
        } else if (keysDown.remove(code)) {
            pending += OutEvent(OutEvent.Target.KEYS, EV_KEY, code, 0)
        }
    }

    private fun forwardAction(source: String, keyCode: Int, down: Boolean) {
        if (down) {
            if (keyCode !in actionKeys || source in actionSources) return
            actionSources[source] = keyCode
            if (actionHolds.adjust(keyCode, 1) == 1) pending += OutEvent(OutEvent.Target.ACTION, EV_KEY, keyCode, 1)
        } else {
            val held = actionSources.remove(source) ?: return
            if (actionHolds.adjust(held, -1) == 0) pending += OutEvent(OutEvent.Target.ACTION, EV_KEY, held, 0)
        }
    }

    private fun press(source: String, output: Int, sourceKeyCode: Int) {
        if (source in pressedAs) return
        val forces = output != sourceKeyCode && TriggerSide.ofKey(output) != null
        pressedAs[source] = Press(output, forces)
        hold(output, forces, 1)
    }

    private fun release(source: String) {
        val press = pressedAs.remove(source) ?: return
        hold(press.output, press.forcesTrigger, -1)
    }

    private fun hold(output: Int, forcesTrigger: Boolean, delta: Int) {
        if (forcesTrigger) TriggerSide.ofKey(output)?.let { forcedTriggers.adjust(it, delta) }
        val label = AndroidCodes.labelOf(output) ?: return
        if (label in VirtualPadLayout.DPAD_LABELS) {
            dpadHolds.adjust(label, delta)
            return
        }
        val code = VirtualPadLayout.BUTTON_CODES[label] ?: return
        val count = buttonHolds.adjust(code, delta)
        if (delta > 0 && count == 1) pending += OutEvent(OutEvent.Target.PAD, EV_KEY, code, 1)
        if (delta < 0 && count == 0) pending += OutEvent(OutEvent.Target.PAD, EV_KEY, code, 0)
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
            val emitted = if (invert) -scaled else scaled
            pending += OutEvent(OutEvent.Target.PAD, EV_ABS, out, emitted)
            AndroidCodes.AXES[stickLabel]?.let { onAnalog(it, emitted / VirtualPadLayout.STICK_MAX.toFloat()) }
            return
        }
        VirtualPadLayout.TRIGGER_AXES[label]?.let { out ->
            val scaled = AxisScale.positive(value, range, VirtualPadLayout.TRIGGER_MAX)
            val emitted = if (invert) VirtualPadLayout.TRIGGER_MAX - scaled else scaled
            val side = TriggerSide.ofAbs(out) ?: return
            triggerValues[side] = emitted
            val edge = triggerEdge(side, emitted)
            if (remap == null && side !in forcedTriggers && !triggerEaten(side)) {
                pending += OutEvent(OutEvent.Target.PAD, EV_ABS, out, emitted)
                triggerOut[side] = emitted
            }
            onTrigger(side, emitted, edge)
            return
        }
        when (label) {
            "HAT_X" -> {
                hatAxisX = AxisScale.sign(value, range).let { if (invert) -it else it }
                onAnalog(AndroidCodes.AXES.getValue("HAT_X"), hatAxisX.toFloat())
            }
            "HAT_Y" -> {
                hatAxisY = AxisScale.sign(value, range).let { if (invert) -it else it }
                onAnalog(AndroidCodes.AXES.getValue("HAT_Y"), hatAxisY.toFloat())
            }
        }
    }

    private fun onAnalog(axis: Int, normalized: Float) {
        analogValues[axis] = normalized
        evaluateAnalog(axis)
    }

    private fun evaluateAnalog(axis: Int) {
        val value = analogValues[axis] ?: 0f
        listOf(true, false).forEach { positive ->
            val source = "axis:$axis:$positive"
            val beyond = if (positive) value > InputSource.ANALOG_THRESHOLD else value < -InputSource.ANALOG_THRESHOLD
            val output = remap?.analogOutput(axis, positive)?.takeIf { beyond && !axisEaten(axis) }
            val current = pressedAs[source]
            if (current != null && current.output != output) release(source)
            if (output != null) press(source, output, KeyEvent.KEYCODE_UNKNOWN)
        }
    }

    private fun triggerEdge(side: TriggerSide, value: Int): Boolean? {
        val normalized = value / VirtualPadLayout.TRIGGER_MAX.toFloat()
        val was = side in triggerPressed
        val now = if (was) {
            normalized > TriggerAxisKeyEmitter.RELEASE_THRESHOLD
        } else {
            normalized > TriggerAxisKeyEmitter.PRESS_THRESHOLD
        }
        if (now == was) return null
        if (now) {
            triggerPressed += side
            rawDown(triggerSource(side), side.keyCode)
        } else {
            triggerPressed -= side
            rawUp(triggerSource(side))
        }
        return now
    }

    private fun onTrigger(side: TriggerSide, value: Int, edge: Boolean?) {
        val normalized = value / VirtualPadLayout.TRIGGER_MAX.toFloat()
        side.axes.forEach { onAnalog(it, normalized) }
        edge?.let { forwardAction(triggerSource(side), side.keyCode, it) }
        evaluateTriggerKey(side)
    }

    private fun evaluateTriggerKey(side: TriggerSide) {
        val source = triggerSource(side)
        val active = remap?.takeIf { !it.passesTrigger(side) && !it.bindsAnyAxis(side.axes) }
        val output = active?.keyOutput(side.keyCode)?.takeIf { side in triggerPressed && !triggerEaten(side) }
        val current = pressedAs[source]
        if (current != null && current.output != output) release(source)
        if (output != null) press(source, output, side.keyCode)
    }

    private fun flush(forceHat: Boolean = false): List<OutEvent> {
        flushTriggers()
        val hatX: Int
        val hatY: Int
        if (remap == null) {
            hatX = if (hatAxisX != 0) hatAxisX else dpadValue("DPAD_LEFT", "DPAD_RIGHT")
            hatY = if (hatAxisY != 0) hatAxisY else dpadValue("DPAD_UP", "DPAD_DOWN")
        } else {
            hatX = mergedHat(hatAxisX, "DPAD_LEFT", "DPAD_RIGHT")
            hatY = mergedHat(hatAxisY, "DPAD_UP", "DPAD_DOWN")
        }
        if (forceHat || hatX != lastHatX) pending += OutEvent(OutEvent.Target.PAD, EV_ABS, VirtualPadLayout.ABS_HAT0X, hatX)
        if (forceHat || hatY != lastHatY) pending += OutEvent(OutEvent.Target.PAD, EV_ABS, VirtualPadLayout.ABS_HAT0Y, hatY)
        lastHatX = hatX
        lastHatY = hatY
        if (pending.isEmpty()) return emptyList()
        val out = pending.toList()
        pending.clear()
        return out
    }

    private fun flushTriggers() {
        TriggerSide.entries.forEach { side ->
            val passes = remap?.passesTrigger(side) ?: true
            val analog = if (passes && !triggerEaten(side)) triggerValues[side] ?: 0 else 0
            val wanted = if (side in forcedTriggers) VirtualPadLayout.TRIGGER_MAX else analog
            if (wanted == (triggerOut[side] ?: 0)) return@forEach
            triggerOut[side] = wanted
            pending += OutEvent(OutEvent.Target.PAD, EV_ABS, side.absCode, wanted)
        }
    }

    private fun dpadValue(negative: String, positive: String): Int =
        (if (positive in dpadHolds) 1 else 0) - (if (negative in dpadHolds) 1 else 0)

    private fun mergedHat(axis: Int, negative: String, positive: String): Int {
        val high = axis > 0 || positive in dpadHolds
        val low = axis < 0 || negative in dpadHolds
        return (if (high) 1 else 0) - (if (low) 1 else 0)
    }

    private fun <K> MutableMap<K, Int>.adjust(key: K, delta: Int): Int {
        val count = (this[key] ?: 0) + delta
        if (count > 0) this[key] = count else remove(key)
        return count.coerceAtLeast(0)
    }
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
