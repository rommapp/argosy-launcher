package com.nendo.argosy.hardware.vpad

import android.view.KeyEvent
import com.nendo.argosy.core.input.pads.GENERIC_KL_KEYCODES
import com.nendo.argosy.data.repository.InputSource
import com.nendo.argosy.data.repository.RetroButton
import com.nendo.argosy.hardware.pad.Hat
import com.nendo.argosy.hardware.pad.VirtualButton
import com.nendo.argosy.hardware.pad.VirtualPadState
import com.nendo.argosy.hardware.vpad.VirtualPadLayout.EV_ABS
import com.nendo.argosy.hardware.vpad.VirtualPadLayout.EV_KEY
import com.nendo.argosy.hardware.vpad.VirtualPadLayout.EV_SYN
import io.mockk.mockk
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

/**
 * Plays event sequences through a pad's nodes and through bare translators, which is how the daemon
 * read every pad before Joy-Cons, and expects the same output event for event.
 */
class SourcePadReplayTest {

    private class Recording(val ranges: Map<Int, AbsRange>, val events: List<Triple<Int, Int, Int>>)

    private val generic = KeyLayout(
        GENERIC_KL_KEYCODES.mapValues { (_, keyCode) -> AndroidCodes.labelOf(keyCode)!! },
        mapOf(
            0x00 to AxisMapping("X"), 0x01 to AxisMapping("Y"), 0x02 to AxisMapping("Z"),
            0x03 to AxisMapping("RX"), 0x04 to AxisMapping("RY"), 0x05 to AxisMapping("RZ"),
            0x09 to AxisMapping("GAS"), 0x0a to AxisMapping("BRAKE"),
            0x10 to AxisMapping("HAT_X"), 0x11 to AxisMapping("HAT_Y")
        )
    )

    private val remap = PadRemap(
        mapOf(
            InputSource.Button(KeyEvent.KEYCODE_BUTTON_A) to RetroButton.B,
            InputSource.Button(KeyEvent.KEYCODE_BUTTON_B) to RetroButton.A
        ),
        "snes"
    )
    private val combos = listOf(
        EatenCombo(ComboKind.ANY_ORDER, listOf(KeyEvent.KEYCODE_BUTTON_SELECT, KeyEvent.KEYCODE_BUTTON_START))
    )

    private fun press(code: Int) = listOf(
        Triple(EV_MSC, MSC_SCAN, code), Triple(EV_KEY, code, 1), SYN,
        Triple(EV_MSC, MSC_SCAN, code), Triple(EV_KEY, code, 0), SYN
    )

    private fun move(code: Int, vararg values: Int) = values.flatMap { listOf(Triple(EV_ABS, code, it), SYN) }

    private val holdSelectStart = listOf(
        Triple(EV_KEY, 314, 1), SYN, Triple(EV_KEY, 315, 1), SYN, Triple(EV_KEY, 315, 0), Triple(EV_KEY, 314, 0), SYN
    )

    private val ordinary = Recording(
        ranges = listOf(0, 1, 2, 5).associateWith { AbsRange(-32768, 32767) } +
            listOf(9, 10).associateWith { AbsRange(0, 1023) } + listOf(16, 17).associateWith { AbsRange(-1, 1) },
        events = (304..318).flatMap(::press) + (544..547).flatMap(::press) + move(0, 1200, 20000, 32767, -32768, 128) +
            move(5, -9000, 0) + move(9, 200, 800, 1023, 100, 0) + move(16, 1, 0, -1, 0) + move(17, -1, 0) + holdSelectStart
    )

    private val kernelRightStick = Recording(
        ranges = listOf(0, 1, 3, 4).associateWith { AbsRange(-32767, 32767) } + listOf(16, 17).associateWith { AbsRange(-1, 1) },
        events = (304..318).flatMap(::press) + move(3, 32767, -5000, 0) + move(4, -32767, 0) + move(17, 1, 0) + holdSelectStart
    )

    private val drum = Recording(
        ranges = listOf(0, 1, 2, 5).associateWith { AbsRange(0, 255) } + listOf(16, 17).associateWith { AbsRange(-1, 1) },
        events = (304..317).flatMap(::press) + move(16, -1, 0, 1, 0) + move(17, -1, 0, 1, 0) + move(0, 128) + holdSelectStart
    )

    private fun drumLayout(): KeyLayout = generic.correctedFor(
        NodeFacts("/dev/input/event10", "HORI Taiko Controller", "", 0x0f0d, 0x00f0, (304..317).toSet(), true, false)
    )

    private fun pad(nodes: List<SourceNode>, hid: HidSource? = null) =
        SourcePad("d", "1:2:d", "pad", false, nodes.toMutableList(), hasSelect = true, hid = hid)

    private fun assertReplays(layout: KeyLayout, recordings: List<Recording>) {
        val before = recordings.map { PadTranslator(layout, it.ranges) }
        val pad = pad(recordings.mapIndexed { i, it -> SourceNode("/dev/input/event$i", i, PadTranslator(layout, it.ranges), false) })
        val expected = mutableListOf<OutEvent>()
        val actual = mutableListOf<OutEvent>()

        fun play() = recordings.forEachIndexed { i, recording ->
            recording.events.forEach { (type, code, value) ->
                expected += before[i].onEvent(type, code, value)
                actual += pad.nodes[i].onEvent(type, code, value)
                assertEquals(before.flatMapTo(mutableSetOf()) { it.held }, pad.held)
            }
        }

        fun configure(next: PadRemap?, live: List<EatenCombo>) {
            before.forEach {
                it.actionKeys = ACTION_KEYS
                it.liveCombos = live
                expected += it.applyRemap(next)
            }
            actual += pad.configure(next, ACTION_KEYS, live)
        }

        play()
        configure(remap, combos)
        play()
        configure(null, emptyList())
        before.first().onEvent(EV_KEY, 304, 1)
        pad.nodes.first().onEvent(EV_KEY, 304, 1)
        before.forEach { expected += it.neutral() }
        actual += pad.neutral()

        assertEquals(expected, actual)
        assertNotEquals(emptyList<OutEvent>(), actual)
    }

    @Test
    fun `an ordinary pad comes out as before`() = assertReplays(generic, listOf(ordinary))

    @Test
    fun `a pad with its right stick on RX and RY comes out as before`() = assertReplays(generic, listOf(kernelRightStick))

    @Test
    fun `a pad of two nodes comes out as before`() = assertReplays(generic, listOf(ordinary, kernelRightStick))

    @Test
    fun `the drum comes out as before`() = assertReplays(drumLayout(), listOf(drum))

    @Test
    fun `an NSO pad comes out as before`() {
        val before = PadTranslator(generic, NsoEvdev.RANGES)
        val hid = HidSource(mockk(), PadTranslator(generic, NsoEvdev.RANGES))
        val pad = pad(emptyList(), hid)
        val states = VirtualButton.entries.map { VirtualPadState(it.bit, Hat.UP) } +
            VirtualPadState(0, Hat.CENTER, leftX = 255, rightY = 0) + VirtualPadState(VirtualButton.A.bit, Hat.CENTER)
        val expected = mutableListOf<OutEvent>()
        val actual = mutableListOf<OutEvent>()
        var last: VirtualPadState? = null

        states.forEach { state ->
            NsoEvdev.encode(last, state).toList().chunked(3).forEach { (type, code, value) ->
                expected += before.onEvent(type, code, value)
            }
            last = state
            actual += hid.onState(state)
            assertEquals(before.held, pad.held)
        }
        before.actionKeys = ACTION_KEYS
        before.liveCombos = combos
        expected += before.applyRemap(remap)
        actual += pad.configure(remap, ACTION_KEYS, combos)
        expected += before.neutral()
        actual += pad.neutral()

        assertEquals(expected, actual)
    }

    private companion object {
        const val EV_MSC = 0x04
        const val MSC_SCAN = 0x04
        val SYN = Triple(EV_SYN, 0, 0)
        val ACTION_KEYS = setOf(KeyEvent.KEYCODE_BUTTON_MODE, KeyEvent.KEYCODE_BUTTON_START)
    }
}
