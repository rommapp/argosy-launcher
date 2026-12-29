package com.nendo.argosy.hardware.vpad

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NodeFilterTest {
    private val gamepadKeys = (0x130..0x13e).toSet()

    private fun node(
        name: String = "HORIPAD S",
        phys: String = "usb-xhci-1/input0",
        vendor: Int = 0x0f0d,
        product: Int = 0x00c1,
        keys: Set<Int> = gamepadKeys,
        hasAbs: Boolean = true,
        virtual: Boolean = false
    ) = NodeFacts("/dev/input/event12", name, phys, vendor, product, keys, hasAbs, virtual)

    private fun verdict(node: NodeFacts) = NodeFilter.verdict(node, "Odin3", "AYN")

    @Test
    fun `a usb pad with gamepad buttons and axes is a candidate`() {
        assertEquals(NodeVerdict.CANDIDATE, verdict(node()))
    }

    @Test
    fun `joystick buttons alone or no axes are not a gamepad`() {
        assertEquals(NodeVerdict.NOT_GAMEPAD, verdict(node(keys = setOf(0x120))))
        assertEquals(NodeVerdict.NOT_GAMEPAD, verdict(node(hasAbs = false)))
    }

    @Test
    fun `a pad whose only direction control is a d-pad of buttons is a candidate`() {
        assertEquals(NodeVerdict.CANDIDATE, verdict(node(keys = gamepadKeys + (0x220..0x223), hasAbs = false)))
    }

    @Test
    fun `a node with letter keys is never grabbed`() {
        assertEquals(NodeVerdict.HAS_LETTER_KEYS, verdict(node(keys = gamepadKeys + 30)))
    }

    @Test
    fun `our own pads are excluded by phys and by vendor`() {
        assertEquals(NodeVerdict.OURS, verdict(node(phys = "argosy-vpad-1")))
        assertEquals(NodeVerdict.OURS, verdict(node(vendor = VirtualPadLayout.VENDOR_ID, product = 1)))
        assertEquals(NodeVerdict.OURS, verdict(node(phys = "argosy-pad")))
    }

    @Test
    fun `other apps virtual pads and nso pads are left alone`() {
        assertEquals(NodeVerdict.OTHER_VIRTUAL, verdict(node(name = "uinput-goodix")))
        assertEquals(NodeVerdict.NSO_PAD, verdict(node(vendor = 0x057e, product = 0x2017)))
        assertEquals(NodeVerdict.NSO_PAD, verdict(node(vendor = 0x057e, product = 0x2019)))
    }

    @Test
    fun `a mapper clone is excluded but the built-in odin pad is a candidate`() {
        assertEquals(NodeVerdict.MAPPER_CLONE, verdict(node(vendor = 0x2020, product = 0x0111, virtual = true)))
        assertEquals(
            NodeVerdict.CANDIDATE,
            verdict(node(name = "Odin Controller", vendor = 0x2020, product = 0x0111, virtual = true))
        )
    }

    @Test
    fun `a retroid mapper clone is excluded but the built-in retroid pad is a candidate`() {
        val retroid = { node: NodeFacts -> NodeFilter.verdict(node, "Retroid Pocket 6", "Moorechip") }
        assertEquals(
            NodeVerdict.MAPPER_CLONE,
            retroid(node(name = "HORIPAD S", vendor = 0x2022, product = 0x3001, virtual = true))
        )
        assertEquals(
            NodeVerdict.CANDIDATE,
            retroid(node(name = "Retroid Pocket Controller", vendor = 0x2022, product = 0x3001, virtual = true))
        )
    }

    @Test
    fun `a mapper republishing one of our pads under its own id is a clone`() {
        assertEquals(
            NodeVerdict.MAPPER_CLONE,
            verdict(node(name = "Argosy P1", phys = "", vendor = 0x2022, product = 0x3001, virtual = true))
        )
        assertEquals(NodeVerdict.MAPPER_CLONE, verdict(node(name = "Argosy P3", phys = "", vendor = 0x1234, product = 1)))
    }

    @Test
    fun `built-in follows the handheld vendor and name rules`() {
        assertTrue(NodeFilter.isBuiltIn(node(name = "Odin Controller", vendor = 0x2020, product = 0x0111), "Odin3", "AYN"))
        assertFalse(NodeFilter.isBuiltIn(node(), "Odin3", "AYN"))
    }
}
