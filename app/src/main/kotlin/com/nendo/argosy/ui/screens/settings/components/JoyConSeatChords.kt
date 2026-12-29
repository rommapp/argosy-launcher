package com.nendo.argosy.ui.screens.settings.components

import com.nendo.argosy.core.input.pads.JoyConButtons
import com.nendo.argosy.core.input.pads.JoyConHalf
import com.nendo.argosy.core.input.pads.JoyConIds
import com.nendo.argosy.core.input.pads.JoyConSide

/**
 * One key of a Joy-Con half as the seat screen reads it: the driver's [scanCode], and whether the
 * half is the [onlyPad] connected.
 */
data class JoyConKey(val half: JoyConHalf, val name: String?, val scanCode: Int, val onlyPad: Boolean = false) {
    val seats: Boolean
        get() = scanCode in JoyConButtons.railOf(half.side) || scanCode in JoyConButtons.shouldersOf(half.side)
}

/**
 * Reads how Joy-Cons ask for a seat: L or ZL on a left half held together with R or ZR on a right
 * one asks for both as a pair, and SL held together with SR asks for that half alone.
 */
class JoyConSeatChords {
    private class Held(val half: JoyConHalf) {
        val scanCodes = mutableSetOf<Int>()
        val holdsShoulder: Boolean get() = scanCodes.any { it in JoyConButtons.shouldersOf(half.side) }
        val holdsRail: Boolean get() = scanCodes.containsAll(JoyConButtons.railOf(half.side))
    }

    private val held = linkedMapOf<String, Held>()

    /**
     * The seat the halves ask for with this key, or null. [isFree] says whether a half has no seat.
     */
    fun onKey(key: JoyConKey, isDown: Boolean, isFree: (controllerId: String) -> Boolean): SeatHolder? {
        val id = key.half.controllerId
        val pressed = held.getOrPut(id) { Held(key.half) }
        if (!isDown) {
            pressed.scanCodes -= key.scanCode
            return null
        }
        pressed.scanCodes += key.scanCode
        if (!isFree(id)) return null
        if (key.scanCode in JoyConButtons.railOf(key.half.side)) {
            return if (pressed.holdsRail) SeatHolder(id, key.name, key.half.deviceId) else null
        }
        if (!pressed.holdsShoulder) return null
        val other = held.values.firstOrNull {
            it.half.side != key.half.side && it.holdsShoulder && isFree(it.half.controllerId)
        } ?: return null
        val (left, right) = listOf(key.half, other.half).sortedBy { it.side.ordinal }
        return SeatHolder(
            controllerId = JoyConIds.pairOf(left.controllerId, right.controllerId),
            name = JoyConIds.PAIR_NAME,
            deviceId = left.deviceId,
            otherHalfDeviceId = right.deviceId
        )
    }

    fun onLeft(connected: Set<String>) {
        held.keys.retainAll(connected)
    }

    fun clear() = held.clear()
}

/**
 * The Joy-Con halves that have no seat, and whether nothing but Joy-Cons is connected, for the
 * seat screen's prompt.
 */
data class LooseJoyCons(val sides: Set<JoyConSide> = emptySet(), val nothingElse: Boolean = false) {
    val canPair: Boolean get() = sides.size == JoyConSide.entries.size
}
