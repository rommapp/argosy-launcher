package com.nendo.argosy.core.input

import android.view.InputDevice
import io.mockk.every
import io.mockk.mockk
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class VirtualPadsCopyTest {

    private fun status(player: Int, clones: String = "", mode: String = "gatekeeper") = VirtualPads.parse(
        """{"schema":1,"state":"running","mode":"$mode","pads":[{"controllerId":"3853:240:real","descriptor":"copy",""" +
            """"name":"Taiko Controller","builtIn":false,"player":$player,"nodes":[]}],"mapperClones":[$clones]}""",
        "running"
    )

    private fun device(vendor: Int, product: Int, label: String, id: String): InputDevice = mockk {
        every { sources } returns InputDevice.SOURCE_GAMEPAD
        every { isVirtual } returns false
        every { name } returns label
        every { vendorId } returns vendor
        every { productId } returns product
        every { descriptor } returns id
    }

    private val copy = device(0x2022, 0x3001, "Taiko Controller", "copy")
    private val ownPad = device(0x2022, 0x3001, "Retroid Pocket Controller", "own")

    @Test
    fun `a copy the daemon reads carries the ids of the pad behind it`() {
        val pad = status(player = 1).padOf(1)!!

        assertEquals("3853:240:real", pad.controllerId)
        assertEquals(0x0f0d to 0x00f0, pad.vendorId to pad.productId)
        assertEquals("3853:240:real", status(player = 1).originalIdOf("copy"))
        assertNull(status(player = 1).originalIdOf("own"))
        assertNull(status(player = 1, mode = "nso_only").originalIdOf("copy"))
    }

    @Test
    fun `a seated copy counts once, as its Pn`() {
        assertFalse(copy.isPhysicalGamepadUnder(status(player = 1), emptySet()))
        assertTrue(copy.isPhysicalGamepadUnder(status(player = 0), emptySet()))
        assertTrue(ownPad.isPhysicalGamepadUnder(status(player = 1), emptySet()))
    }

    @Test
    fun `a copy of a pad the daemon reads directly is no controller of its own`() {
        val silent = device(0x2022, 0x3001, "Xbox pad", "other")

        assertFalse(silent.isPhysicalGamepadUnder(status(player = 1, clones = "\"Xbox pad\""), emptySet()))
        assertTrue(silent.isPhysicalGamepadUnder(status(player = 1), emptySet()))
    }
}
