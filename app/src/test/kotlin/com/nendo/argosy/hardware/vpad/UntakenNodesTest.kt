package com.nendo.argosy.hardware.vpad

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UntakenNodesTest {

    private val untaken = UntakenNodes()

    private fun node(keys: Set<Int>) =
        NodeFacts("/dev/input/event9", "USB Gamepad", "", 0x0079, 0x0006, keys, hasAbs = true, underVirtualSysfs = false)

    private fun listed(path: String, descriptor: String) = EventHubDevice("USB Gamepad", path, descriptor, 2, "")

    @Test
    fun `a pad that numbers its buttons is left to the app, a keyboard or a pad on a Pn isn't`() {
        val numbered = node((0x120..0x12b).toSet())
        assertTrue(untaken.covers(numbered, NodeFilter.verdict(numbered, "Odin3", "AYN")))

        val keyboardPad = node((0x130..0x13e).toSet() + 30)
        assertTrue(untaken.covers(keyboardPad, NodeFilter.verdict(keyboardPad, "Odin3", "AYN")))

        assertFalse(untaken.covers(node((16..50).toSet()), NodeVerdict.NOT_GAMEPAD))
        val ordinary = node((0x130..0x13e).toSet())
        assertFalse(untaken.covers(ordinary, NodeFilter.verdict(ordinary, "Odin3", "AYN")))
        listOf(NodeVerdict.MAPPER_CLONE, NodeVerdict.OTHER_VIRTUAL, NodeVerdict.NSO_PAD, NodeVerdict.OURS).forEach {
            assertFalse(untaken.covers(ordinary, it))
        }
    }

    @Test
    fun `a node Android joins with one the daemon takes or hasn't looked at yet is left out`() {
        untaken.add("/dev/input/event9", "pad")
        val skipped = mapOf("/dev/input/event9" to NodeVerdict.NOT_GAMEPAD, "/dev/input/event10" to NodeVerdict.NOT_GAMEPAD)
        val alone = listOf(listed("/dev/input/event9", "pad"), listed("/dev/input/event10", "pad"))

        assertEquals(listOf("pad"), untaken.descriptors(alone, skipped))
        assertEquals(emptyList<String>(), untaken.descriptors(alone + listed("/dev/input/event11", "pad"), skipped))
    }

    @Test
    fun `an unplugged pad is forgotten`() {
        untaken.add("/dev/input/event9", "pad")
        untaken.retain(setOf("/dev/input/event1"))

        assertEquals(emptyList<String>(), untaken.descriptors(emptyList(), emptyMap()))
    }
}
