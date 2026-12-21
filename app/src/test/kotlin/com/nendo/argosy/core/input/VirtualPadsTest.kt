package com.nendo.argosy.core.input

import android.view.InputDevice
import com.nendo.argosy.hardware.pad.PadDeviceIdentity
import com.nendo.argosy.hardware.vpad.VirtualPadLayout
import com.nendo.argosy.hardware.vpad.VpadMode
import com.nendo.argosy.hardware.vpad.VpadState
import io.mockk.every
import io.mockk.mockk
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class VirtualPadsTest {

    private fun status(state: String, mode: String, pads: String) =
        """{"schema":1,"state":"$state","mode":"$mode","pid":1,"lastError":"","pads":[$pads],"unseated":[],"mapperClones":[]}"""

    private val horipad =
        """{"controllerId":"3853:220:fc00ea1f","descriptor":"fc00ea1f","name":"HORIPAD FPS for Nintendo Switch","builtIn":false,"player":1,"nodes":[]}"""
    private val odin =
        """{"controllerId":"8224:273:8e1073ea","descriptor":"8e1073ea","name":"Odin Controller","builtIn":true,"player":0,"nodes":[]}"""

    private val running = VirtualPads.parse(status("running", "gatekeeper", "$horipad,$odin"), "running")

    @Test
    fun `a running gatekeeper lists every grabbed pad with its player`() {
        assertTrue(running.running)
        assertEquals(
            GrabbedPad(1, 3853, 220, "fc00ea1f", "HORIPAD FPS for Nintendo Switch", isBuiltIn = false),
            running.padOf(1)
        )
        assertEquals(listOf(1, 0), running.pads.map { it.player })
        assertNull(running.padOf(2))
    }

    @Test
    fun `only seated pads count as stood in for`() {
        assertEquals(
            setOf(PadDeviceIdentity(3853, 220, "HORIPAD FPS for Nintendo Switch")),
            running.seatedIdentities
        )
    }

    @Test
    fun `a running daemon in nso_only mode is not the gatekeeper`() {
        val nso = VirtualPads.parse(status("running", "nso_only", ""), "running")
        assertEquals(VpadState.RUNNING, nso.state)
        assertEquals(VpadMode.NSO_ONLY, nso.mode)
        assertFalse(nso.running)
    }

    @Test
    fun `a stopped loop outranks a daemon status left saying running`() {
        val stopped = VirtualPads.parse(status("running", "gatekeeper", horipad), "stopped")
        assertEquals(VpadState.STOPPED, stopped.state)
        assertFalse(stopped.running)
        assertTrue(stopped.pads.isEmpty())
    }

    @Test
    fun `another build owning the device is named by its package`() {
        val owned = VirtualPads.parse(null, "owned_by_other_build com.nendo.argosy\n")
        assertEquals(VpadState.OWNED_BY_OTHER_BUILD, owned.state)
        assertEquals("com.nendo.argosy", owned.otherPackage)
    }

    @Test
    fun `a daemon that is not running names no pads`() {
        assertTrue(VirtualPads.parse(status("starting", "gatekeeper", horipad), "running").pads.isEmpty())
        assertEquals(VpadState.STOPPED, VirtualPads.parse("not json", null).state)
        assertEquals(VpadState.STOPPED, VirtualPads.parse(null, null).state)
    }

    @Test
    fun `while the gatekeeper runs a seated pad counts once, as its Pn`() {
        val grabbedSeated = device(3853, 220, "HORIPAD FPS for Nintendo Switch")
        val seatedPn = device(VirtualPadLayout.VENDOR_ID, 1, "Argosy P1")

        assertFalse(grabbedSeated.isPhysicalGamepadUnder(running, emptySet()))
        assertTrue(seatedPn.isPhysicalGamepadUnder(running, emptySet()))
    }

    @Test
    fun `a Pn with no pad behind it is not a connected pad`() {
        assertFalse(device(VirtualPadLayout.VENDOR_ID, 2, "Argosy P2").isPhysicalGamepadUnder(running, emptySet()))
    }

    @Test
    fun `a grabbed pad that has not pressed yet still counts as itself`() {
        assertTrue(device(8224, 273, "Odin Controller").isPhysicalGamepadUnder(running, emptySet()))
    }

    @Test
    fun `a pad the daemon left alone stays a pad`() {
        assertTrue(device(1118, 2835, "Xbox Wireless Controller").isPhysicalGamepadUnder(running, emptySet()))
    }

    @Test
    fun `without the gatekeeper a pad behind a stale status stays a pad`() {
        val stopped = VirtualPads.parse(status("running", "gatekeeper", horipad), "stopped")
        assertTrue(device(3853, 220, "HORIPAD FPS for Nintendo Switch").isPhysicalGamepadUnder(stopped, emptySet()))
    }

    @Test
    fun `Argosy Pn are virtual pads and Argosy Keys is not`() {
        assertTrue(isArgosyVirtual(VirtualPadLayout.VENDOR_ID, 1))
        assertTrue(isArgosyVirtual(VirtualPadLayout.VENDOR_ID, VirtualPadLayout.PAD_COUNT))
        assertFalse(isArgosyVirtual(VirtualPadLayout.VENDOR_ID, VirtualPadLayout.KEYS_PRODUCT_ID))
        assertFalse(isArgosyVirtual(VirtualPadLayout.VENDOR_ID, 0))
        assertFalse(isArgosyVirtual(0x057E, 1))
    }

    private fun device(vendor: Int, product: Int, label: String): InputDevice = mockk {
        every { sources } returns InputDevice.SOURCE_GAMEPAD
        every { isVirtual } returns false
        every { name } returns label
        every { vendorId } returns vendor
        every { productId } returns product
    }
}
