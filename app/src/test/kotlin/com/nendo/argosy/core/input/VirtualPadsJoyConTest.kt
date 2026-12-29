package com.nendo.argosy.core.input

import android.view.InputDevice
import android.view.KeyEvent
import com.nendo.argosy.core.input.pads.FakePads
import com.nendo.argosy.core.input.pads.JoyConIds
import com.nendo.argosy.core.input.pads.JoyCons
import com.nendo.argosy.core.input.pads.PadInput
import com.nendo.argosy.core.input.pads.PadKey
import com.nendo.argosy.core.input.pads.PadScanCodes
import com.nendo.argosy.hardware.vpad.VirtualPadLayout
import com.nendo.argosy.hardware.vpad.VpadMode
import com.nendo.argosy.hardware.vpad.VpadState
import io.mockk.every
import io.mockk.mockkObject
import io.mockk.unmockkObject
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class VirtualPadsJoyConTest {

    private val pads = FakePads()
    private val left = pads.left(deviceId = 11, descriptor = "l")
    private val right = pads.right(deviceId = 12, descriptor = "r")
    private val otherLeft = pads.left(deviceId = 13, descriptor = "l2")
    private val playerOne = pads.pad(deviceId = 30, vendorId = VirtualPadLayout.VENDOR_ID, productId = 1, name = "Argosy P1")
    private val leftId = hardwareIdOf(left)
    private val pairId = JoyConIds.pairOf(leftId, hardwareIdOf(right))

    @Before
    fun setUp() {
        pads.install()
        mockkObject(VirtualPads)
    }

    @After
    fun tearDown() {
        unmockkObject(VirtualPads)
        pads.uninstall()
    }

    private fun gatekeeper(vararg grabbed: GrabbedPad) {
        val status = VirtualPadStatus(VpadState.RUNNING, VpadMode.GATEKEEPER, grabbed.toList())
        every { VirtualPads.status } returns MutableStateFlow(status)
        every { VirtualPads.running } returns true
        every { VirtualPads.physicalBehind(any()) } answers {
            firstArg<InputDevice>().takeIf { it.isArgosyVirtual() }?.let { status.padOf(it.productId) }
        }
    }

    private fun seatedPair() = GrabbedPad(1, 0x057e, 0x200e, "l+r", JoyConIds.PAIR_NAME, isBuiltIn = false)

    @Test
    fun `a pair on P1 is one connected controller with its own name and both halves behind it`() {
        pads.connect(left, right, playerOne)
        JoyCons.onSavedOrder(listOf(pairId))
        gatekeeper(seatedPair())

        assertEquals(listOf(true, false, false), listOf(playerOne, left, right).map { it.isPhysicalGamepad() })
        assertEquals(pairId, seatedControllerIdOf(playerOne))
        assertEquals(pairId, controllerIdOf(heldDeviceOf(playerOne)))
        assertEquals(JoyConIds.PAIR_NAME, JoyCons.nameOf(heldDeviceOf(playerOne)))
        assertEquals(listOf(left, right), JoyCons.devicesOf(heldDeviceOf(playerOne)))
    }

    @Test
    fun `a half on P1 reads as held sideways`() {
        pads.connect(left, playerOne)
        JoyCons.onSavedOrder(listOf(leftId))
        gatekeeper(GrabbedPad(1, 0x057e, 0x2006, "l", "Left", isBuiltIn = false))

        assertTrue(JoyCons.isTurned(JoyCons.halfOf(heldDeviceOf(playerOne))!!))
    }

    @Test
    fun `a loose half beside a seated one of the same kind still counts`() {
        pads.connect(left, otherLeft, playerOne)
        JoyCons.onSavedOrder(listOf(leftId))
        gatekeeper(
            GrabbedPad(1, 0x057e, 0x2006, "l", "Left", isBuiltIn = false),
            GrabbedPad(0, 0x057e, 0x2006, "l2", "Left", isBuiltIn = false)
        )

        assertFalse(left.isPhysicalGamepad())
        assertTrue(otherLeft.isPhysicalGamepad())
    }

    @Test
    fun `a loose half as the only controller moves through menus held sideways`() {
        pads.connect(left, playerOne)
        gatekeeper(GrabbedPad(0, 0x057e, 0x2006, "l", "Left", isBuiltIn = false))

        assertEquals(
            PadKey(11, KeyEvent.KEYCODE_BUTTON_A),
            PadInput.keyFor(pads.key(left, PadScanCodes.DPAD_DOWN, KeyEvent.KEYCODE_UNKNOWN))
        )
        assertTrue(JoyCons.isOnlyPad(JoyCons.halfOf(left)!!))
    }

    @Test
    fun `a half giving up P1 on the seat screen is still the only controller`() {
        pads.connect(left, playerOne)
        gatekeeper(GrabbedPad(1, 0x057e, 0x2006, "l", "Left", isBuiltIn = false))

        assertTrue(JoyCons.isOnlyPad(JoyCons.halfOf(left)!!))
    }
}
