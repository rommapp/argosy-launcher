package com.nendo.argosy.hardware.vpad

import com.nendo.argosy.core.input.pads.JoyConIds
import com.nendo.argosy.hardware.vpad.VirtualPadLayout.EV_ABS
import com.nendo.argosy.hardware.vpad.VirtualPadLayout.EV_KEY
import com.nendo.argosy.hardware.vpad.VirtualPadLayout.EV_SYN
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class JoyConPadsTest {

    private val leftId = "1406:8198:l"
    private val rightId = "1406:8199:r"
    private val pairId = JoyConIds.pairOf(leftId, rightId)
    private val pads = mutableListOf<SourcePad>()
    private val pn = mutableMapOf<Int, MutableMap<Pair<Int, Int>, Int>>()
    private val grabbed = mutableSetOf<Int>()
    private val closed = mutableListOf<Int>()
    private val heldKeys = mutableMapOf<Int, Set<Int>>()
    private val axisValues = mutableMapOf<Pair<Int, Int>, Int>()
    private var refusedGrab = -1
    private var configured = mutableListOf<String>()

    private val access = object : JoyConNodeAccess {
        override fun grab(fd: Int, on: Boolean): Boolean {
            if (on && fd == refusedGrab) return false
            if (on) grabbed += fd else grabbed -= fd
            return true
        }

        override fun heldKeys(fd: Int): Set<Int> = heldKeys[fd].orEmpty()
        override fun axisValue(fd: Int, code: Int): Int = axisValues[fd to code] ?: 0
        override fun close(fd: Int) {
            closed += fd
        }
    }

    private val host = object : JoyConHost {
        override fun unseat(pad: SourcePad) {
            release(pad)
            pad.player = 0
        }

        override fun release(pad: SourcePad) = emit(pad.player, pad.neutral())
        override fun configure(pad: SourcePad) {
            configured += pad.controllerId
        }

        override fun log(message: String) = Unit
    }

    private val joyCons = JoyConPads(pads, host, access)

    private fun emit(player: Int, events: List<OutEvent>) {
        if (player == 0) return
        val state = pn.getOrPut(player) { mutableMapOf() }
        events.filter { it.target == OutEvent.Target.PAD }.forEach { state[it.type to it.code] = it.value }
    }

    private fun held(player: Int) = pn[player].orEmpty().filterValues { it != 0 }

    private fun facts(path: String, product: Int, name: String) = NodeFacts(
        path = path,
        name = name,
        phys = "",
        vendor = JoyConIds.VENDOR_ID,
        product = product,
        keys = (310..313).toSet(),
        hasAbs = true,
        underVirtualSysfs = false
    )

    private fun stick(vararg codes: Int) = codes.associateWith { AbsRange(-32767, 32767) }

    private fun left(path: String = LEFT, fd: Int = LEFT_FD) =
        JoyConNode.of(facts(path, 0x2006, "Left"), fd, "l", stick(0, 1), hasRumble = true)!!

    private fun right(path: String = RIGHT, fd: Int = RIGHT_FD) =
        JoyConNode.of(facts(path, 0x2007, "Right"), fd, "r", stick(3, 4), hasRumble = true)!!

    private fun save(vararg ids: String) {
        joyCons.onSavedOrder(ids.toList())
        seat(*ids)
    }

    private fun seat(vararg ids: String) = pads.forEach { it.player = ids.indexOf(it.controllerId) + 1 }

    private fun send(path: String, vararg events: Triple<Int, Int, Int>) {
        val pad = pads.first { pad -> pad.nodes.any { it.path == path } }
        val node = pad.nodes.first { it.path == path }
        (events.toList() + Triple(EV_SYN, 0, 0)).forEach { (type, code, value) ->
            emit(pad.player, node.onEvent(type, code, value))
        }
    }

    private fun key(code: Int, value: Int) = Triple(EV_KEY, code, value)
    private fun abs(code: Int, value: Int) = Triple(EV_ABS, code, value)

    private fun seatedPair() {
        joyCons.adopt(left())
        joyCons.adopt(right())
        save(pairId)
        joyCons.update(0)
    }

    @Test
    fun `a saved pair is one pad on one player`() {
        seatedPair()

        assertEquals(listOf(pairId), pads.map { it.controllerId })
        assertEquals(JoyConIds.PAIR_NAME, pads.single().name)
        assertEquals("l+r", pads.single().descriptor)
        assertEquals(setOf(LEFT_FD, RIGHT_FD), grabbed)

        send(LEFT, key(544, 1), abs(0, 32767))
        send(RIGHT, key(305, 1), key(313, 1), abs(4, -32767))

        assertEquals(
            mapOf(
                (EV_ABS to VirtualPadLayout.ABS_HAT0Y) to -1,
                (EV_ABS to VirtualPadLayout.ABS_X) to 32767,
                (EV_KEY to 304) to 1,
                (EV_KEY to 313) to 1,
                (EV_ABS to VirtualPadLayout.ABS_RZ) to -32767
            ),
            held(1)
        )
    }

    @Test
    fun `what one half holds survives anything the other sends`() {
        seatedPair()
        send(LEFT, key(547, 1), key(310, 1), abs(0, 32767))
        val before = held(1)

        send(RIGHT, key(304, 1), abs(3, 9000), key(311, 1))
        send(RIGHT, key(304, 0), abs(3, 0), key(311, 0))

        assertEquals(before, held(1))
    }

    @Test
    fun `the same code on both halves is two buttons`() {
        seatedPair()

        send(LEFT, key(310, 1))
        send(RIGHT, key(311, 1))
        assertEquals(setOf(EV_KEY to 310, EV_KEY to 311), held(1).keys)

        send(LEFT, key(311, 1), key(313, 1))
        send(RIGHT, key(310, 1), key(312, 1))
        assertEquals(setOf(EV_KEY to 310, EV_KEY to 311), held(1).keys)
    }

    @Test
    fun `losing a half releases both and leaves the other one loose`() {
        seatedPair()
        send(LEFT, abs(0, 32767), key(544, 1))
        send(RIGHT, key(305, 1))

        joyCons.drop(LEFT)

        assertTrue(held(1).isEmpty())
        assertEquals(listOf(LEFT_FD), closed)
        assertEquals(listOf(rightId), pads.map { it.controllerId })
        assertEquals(0, pads.single().player)

        joyCons.update(0)
        assertFalse(RIGHT_FD in grabbed)
    }

    @Test
    fun `a returning half makes the pair whole again`() {
        seatedPair()
        joyCons.drop(LEFT)

        joyCons.adopt(left("/dev/input/event30", 30))

        assertEquals(listOf(pairId), pads.map { it.controllerId })
        assertEquals(listOf("/dev/input/event30", RIGHT), pads.single().nodes.map { it.path })
        assertEquals(pairId, configured.last())
    }

    @Test
    fun `a half saved alone is one pad held sideways`() {
        joyCons.adopt(right())
        save(rightId)
        joyCons.update(0)

        send(RIGHT, key(307, 1), key(310, 1), key(312, 1), key(311, 1), abs(3, 32767))

        assertEquals(
            mapOf(
                (EV_KEY to 304) to 1,
                (EV_KEY to 310) to 1,
                (EV_KEY to 311) to 1,
                (EV_KEY to 314) to 1,
                (EV_ABS to VirtualPadLayout.ABS_Y) to 32767
            ),
            held(1)
        )
    }

    @Test
    fun `a left half's stick turns the way the app turns it`() {
        joyCons.adopt(left())
        save(leftId)
        joyCons.update(0)

        send(LEFT, abs(0, 32767))
        assertEquals(mapOf((EV_ABS to VirtualPadLayout.ABS_Y) to -32767), held(1))

        send(LEFT, abs(0, 0), abs(1, 32767))
        assertEquals(mapOf((EV_ABS to VirtualPadLayout.ABS_X) to 32767), held(1))
    }

    @Test
    fun `both halves saved alone are two players`() {
        joyCons.adopt(left())
        joyCons.adopt(right())
        save(leftId, rightId)
        joyCons.update(0)

        send(LEFT, key(545, 1))

        assertEquals(mapOf((EV_KEY to 304) to 1), held(1))
        assertTrue(held(2).isEmpty())
    }

    @Test
    fun `a loose half stays with the app and sends nothing`() {
        joyCons.adopt(left())
        joyCons.update(0)

        assertTrue(grabbed.isEmpty())
        val node = pads.single().nodes.single()
        assertTrue(node.onEvent(EV_KEY, 310, 1).isEmpty())
        assertTrue(node.onEvent(EV_SYN, 0, 0).isEmpty())
        assertTrue(pads.single().isJoyCon)
    }

    @Test
    fun `an open seat screen gets the halves and closing it takes them back`() {
        seatedPair()
        send(LEFT, key(310, 1))

        joyCons.seatScreenOpen = true
        joyCons.update(0)
        assertTrue(grabbed.isEmpty())
        assertTrue(held(1).isEmpty())
        assertEquals(1, pads.single().player)
        send(LEFT, key(310, 0), key(544, 1), abs(0, 32767))
        assertTrue(held(1).isEmpty())

        joyCons.seatScreenOpen = false
        joyCons.update(0)
        assertEquals(setOf(LEFT_FD, RIGHT_FD), grabbed)
    }

    @Test
    fun `splitting a pair releases it and seats each half on its own`() {
        seatedPair()
        send(LEFT, key(310, 1))

        save(rightId, leftId)

        assertTrue(held(1).isEmpty())
        assertEquals(setOf(leftId, rightId), pads.map { it.controllerId }.toSet())
        send(LEFT, key(310, 0), key(545, 1))
        assertEquals(mapOf((EV_KEY to 304) to 1), held(2))
        assertTrue(held(1).isEmpty())
    }

    @Test
    fun `a held button or stick puts off the grab until it is stale`() {
        joyCons.adopt(left())
        joyCons.adopt(right())
        save(pairId)
        heldKeys[RIGHT_FD] = setOf(305)
        joyCons.update(0)
        assertTrue(grabbed.isEmpty())

        heldKeys.clear()
        axisValues[LEFT_FD to 0] = 30000
        joyCons.update(1_000_000_000)
        assertTrue(grabbed.isEmpty())

        axisValues[LEFT_FD to 0] = 2000
        joyCons.update(1_100_000_000)
        assertEquals(setOf(LEFT_FD, RIGHT_FD), grabbed)
    }

    @Test
    fun `a button that never lets go doesn't keep the player out`() {
        joyCons.adopt(left())
        save(leftId)
        heldKeys[LEFT_FD] = setOf(317)
        joyCons.update(0)
        joyCons.update(1_900_000_000)
        assertTrue(grabbed.isEmpty())

        joyCons.update(2_000_000_000)
        assertEquals(setOf(LEFT_FD), grabbed)
    }

    @Test
    fun `a button held before a seat screen opened starts over after it`() {
        joyCons.adopt(left())
        save(leftId)
        heldKeys[LEFT_FD] = setOf(317)
        joyCons.update(0)
        joyCons.seatScreenOpen = true
        joyCons.update(1_000_000_000)
        joyCons.seatScreenOpen = false

        joyCons.update(5_000_000_000)
        assertTrue(grabbed.isEmpty())
        joyCons.update(7_000_000_000)
        assertEquals(setOf(LEFT_FD), grabbed)
    }

    @Test
    fun `a refused grab leaves neither half grabbed`() {
        refusedGrab = RIGHT_FD
        seatedPair()

        assertTrue(grabbed.isEmpty())
    }

    @Test
    fun `the release chord reads across both halves`() {
        seatedPair()
        send(LEFT, key(310, 1), key(314, 1))
        send(RIGHT, key(311, 1), key(315, 1))
        val pad = pads.single()

        assertFalse(pad.chord.update(pad.held, 0))
        assertTrue(pad.chord.update(pad.held, PanicChord.HOLD_NANOS))
    }

    @Test
    fun `the release chord works on a half held sideways`() {
        joyCons.adopt(left())
        save(leftId)
        joyCons.update(0)
        send(LEFT, key(311, 1), key(313, 1), key(314, 1), key(310, 1))
        val pad = pads.single()

        assertTrue(pad.held.containsAll(PanicChord.WITH_SELECT))
    }

    @Test
    fun `only hid-nintendo halves count`() {
        assertNotNull(JoyConNode.of(facts(LEFT, 0x2006, "Left"), 1, "l", stick(0, 1), hasRumble = false))
        assertNull(JoyConNode.of(facts(LEFT, 0x2006, "Left"), 1, "l", stick(0, 1, 0x10, 0x11), hasRumble = false))
        assertNull(JoyConNode.of(facts(LEFT, 0x2006, "Left"), 1, "l", stick(0, 1, 2, 3, 4, 5), hasRumble = false))
        assertNull(JoyConNode.of(facts(LEFT, 0x2009, "Pro"), 1, "l", stick(0, 1), hasRumble = false))
        assertNull(JoyConNode.of(facts(LEFT, 0x200e, "Combined"), 1, "l", stick(0, 1), hasRumble = false))
    }

    private companion object {
        const val LEFT = "/dev/input/event11"
        const val RIGHT = "/dev/input/event13"
        const val LEFT_FD = 11
        const val RIGHT_FD = 13
    }
}
