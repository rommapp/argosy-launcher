package com.nendo.argosy.libretro

import android.view.InputDevice
import android.view.KeyEvent
import com.nendo.argosy.core.input.controllerIdOf
import com.nendo.argosy.core.input.hardwareIdOf
import com.nendo.argosy.core.input.pads.FakePads
import com.nendo.argosy.core.input.pads.JoyConIds
import com.nendo.argosy.core.input.pads.JoyCons
import com.nendo.argosy.data.local.entity.ControllerOrderEntity
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class JoyConPortsTest {

    private val pads = FakePads()
    private val left = pads.left(deviceId = 11)
    private val right = pads.right(deviceId = 12)
    private val other = pads.pad(deviceId = 20)
    private val pairId = JoyConIds.pairOf(hardwareIdOf(left), hardwareIdOf(right))
    private val resolver = ControllerPortResolver()

    @Before
    fun setUp() {
        pads.install()
        pads.connect(left, right, other)
        JoyCons.onSavedOrder(listOf(pairId, hardwareIdOf(other)))
        resolver.setControllerOrder(
            listOf(ControllerOrderEntity(0, pairId, "Pair"), ControllerOrderEntity(1, hardwareIdOf(other), "Pad"))
        )
        JoyCons.setInGame(true)
    }

    @After
    fun tearDown() = pads.uninstall()

    @Test
    fun `both halves of a pair play on one port`() {
        assertEquals(0, resolver.getPort(left))
        assertEquals(0, resolver.getPort(right))
        assertEquals(1, resolver.getPort(other))
        assertEquals(pairId, resolver.playerOneControllerId())
    }

    @Test
    fun `the half left behind claims no seat of its own`() {
        pads.connect(right, other)
        resolver.releaseDisconnected(setOf(hardwareIdOf(other)))

        assertEquals(0, resolver.getPort(right))
        assertEquals(null, resolver.seatOf(controllerIdOf(right)))
    }

    @Test
    fun `the half left behind stays out of the game and can open the menu`() {
        var menuOpen = false
        val gate = JoyConWaitGate(isMenuOpen = { menuOpen }, openMenu = { menuOpen = true })
        assertFalse(gate.holdsBack(press(right, KeyEvent.KEYCODE_BUTTON_A)))

        pads.connect(right, other)
        assertTrue(gate.holdsBack(press(right, KeyEvent.KEYCODE_BUTTON_A)))
        assertFalse(menuOpen)
        assertFalse(gate.holdsBack(press(other, KeyEvent.KEYCODE_BUTTON_A)))

        assertTrue(gate.holdsBack(press(right, KeyEvent.KEYCODE_BUTTON_START)))
        assertTrue(menuOpen)
        assertFalse(gate.holdsBack(press(right, KeyEvent.KEYCODE_BUTTON_A)))
    }

    private fun press(device: InputDevice, keyCode: Int) = pads.key(device, scanCode = 0, keyCode = keyCode)
}
