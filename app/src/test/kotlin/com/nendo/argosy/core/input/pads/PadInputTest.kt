package com.nendo.argosy.core.input.pads

import android.view.InputDevice
import android.view.KeyEvent
import com.nendo.argosy.core.input.controllerIdOf
import com.nendo.argosy.core.input.hardwareIdOf
import com.nendo.argosy.core.input.isPhysicalGamepad
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class PadInputTest {

    private val pads = FakePads()
    private val left = pads.left(deviceId = 11)
    private val right = pads.right(deviceId = 12)
    private val other = pads.pad(deviceId = 20)

    @Before
    fun setUp() = pads.install()

    @After
    fun tearDown() = pads.uninstall()

    private fun keyFor(device: InputDevice, scanCode: Int): PadKey? =
        PadInput.keyFor(pads.key(device, scanCode, GENERIC_KL_KEYCODES[scanCode] ?: KeyEvent.KEYCODE_UNKNOWN))

    private fun keyCodes(device: InputDevice, vararg scanCodes: Int): List<Int?> =
        scanCodes.map { keyFor(device, it)?.keyCode }

    private fun seatPair() = JoyCons.onSavedOrder(listOf(JoyConIds.pairOf(hardwareIdOf(left), hardwareIdOf(right))))

    @Test
    fun `the printed A and B of a right half arrive as A and B`() {
        pads.connect(right, other)

        assertEquals(
            listOf(
                KeyEvent.KEYCODE_BUTTON_A,
                KeyEvent.KEYCODE_BUTTON_B,
                KeyEvent.KEYCODE_BUTTON_X,
                KeyEvent.KEYCODE_BUTTON_Y
            ),
            keyCodes(right, PadScanCodes.EAST, PadScanCodes.SOUTH, PadScanCodes.NORTH, PadScanCodes.WEST)
        )
    }

    @Test
    fun `the arrows of a left half work though the system has no keycode for them`() {
        pads.connect(left, other)

        assertEquals(
            listOf(
                KeyEvent.KEYCODE_DPAD_UP,
                KeyEvent.KEYCODE_DPAD_DOWN,
                KeyEvent.KEYCODE_DPAD_LEFT,
                KeyEvent.KEYCODE_DPAD_RIGHT
            ),
            keyCodes(left, 544, 545, 546, 547)
        )
    }

    @Test
    fun `both halves of a seated pair read as the left one`() {
        pads.connect(left, right, other)
        seatPair()

        assertEquals(PadKey(11, KeyEvent.KEYCODE_BUTTON_L1), keyFor(left, PadScanCodes.TL))
        assertEquals(PadKey(11, KeyEvent.KEYCODE_BUTTON_R1), keyFor(right, PadScanCodes.TR))
        assertEquals(controllerIdOf(left), controllerIdOf(right))
        assertTrue(left.isPhysicalGamepad())
        assertFalse(right.isPhysicalGamepad())
    }

    @Test
    fun `rail buttons and Capture do nothing on a pair`() {
        pads.connect(left, right)
        seatPair()

        assertEquals(
            listOf(KeyEvent.KEYCODE_UNKNOWN, KeyEvent.KEYCODE_UNKNOWN, KeyEvent.KEYCODE_UNKNOWN),
            keyCodes(left, PadScanCodes.TR, PadScanCodes.TR2, PadScanCodes.Z)
        )
        assertEquals(
            listOf(KeyEvent.KEYCODE_UNKNOWN, KeyEvent.KEYCODE_UNKNOWN),
            keyCodes(right, PadScanCodes.TL, PadScanCodes.TL2)
        )
    }

    @Test
    fun `a sideways left half turns its arrows into face buttons and its rail into shoulders`() {
        pads.connect(left, other)
        JoyCons.onSavedOrder(listOf(hardwareIdOf(left)))

        assertEquals(
            listOf(
                KeyEvent.KEYCODE_BUTTON_X,
                KeyEvent.KEYCODE_BUTTON_A,
                KeyEvent.KEYCODE_BUTTON_B,
                KeyEvent.KEYCODE_BUTTON_Y
            ),
            keyCodes(left, PadScanCodes.DPAD_RIGHT, PadScanCodes.DPAD_DOWN, PadScanCodes.DPAD_LEFT, PadScanCodes.DPAD_UP)
        )
        assertEquals(
            listOf(KeyEvent.KEYCODE_BUTTON_L1, KeyEvent.KEYCODE_BUTTON_R1),
            keyCodes(left, PadScanCodes.TR, PadScanCodes.TR2)
        )
    }

    @Test
    fun `a sideways right half turns its face buttons by position`() {
        pads.connect(right, other)
        JoyCons.onSavedOrder(listOf(hardwareIdOf(right)))

        assertEquals(
            listOf(
                KeyEvent.KEYCODE_BUTTON_X,
                KeyEvent.KEYCODE_BUTTON_A,
                KeyEvent.KEYCODE_BUTTON_B,
                KeyEvent.KEYCODE_BUTTON_Y
            ),
            keyCodes(right, PadScanCodes.WEST, PadScanCodes.NORTH, PadScanCodes.EAST, PadScanCodes.SOUTH)
        )
        assertEquals(
            listOf(KeyEvent.KEYCODE_BUTTON_L1, KeyEvent.KEYCODE_BUTTON_R1),
            keyCodes(right, PadScanCodes.TL, PadScanCodes.TL2)
        )
    }

    @Test
    fun `a half that is the only controller reads sideways and stops once another connects`() {
        pads.connect(left)
        assertEquals(listOf<Int?>(KeyEvent.KEYCODE_BUTTON_A), keyCodes(left, PadScanCodes.DPAD_DOWN))

        pads.connect(left, other)
        assertEquals(listOf<Int?>(KeyEvent.KEYCODE_DPAD_DOWN), keyCodes(left, PadScanCodes.DPAD_DOWN))
    }

    @Test
    fun `a stray press in a game changes no seating`() {
        pads.connect(left, right, other)
        seatPair()
        JoyCons.setInGame(true)
        val before = JoyCons.seating.value

        keyCodes(left, PadScanCodes.TR, PadScanCodes.TR2, PadScanCodes.TL)
        keyCodes(right, PadScanCodes.TL, PadScanCodes.TL2, PadScanCodes.TR)

        assertEquals(before, JoyCons.seating.value)
    }

    @Test
    fun `a half waits in the game its pair played in, and is a pad again outside it`() {
        pads.connect(left, right)
        seatPair()
        JoyCons.setInGame(true)

        pads.connect(right, other)
        assertTrue(JoyCons.isWaiting(right))
        assertFalse(right.isPhysicalGamepad())

        JoyCons.setInGame(false)
        assertFalse(JoyCons.isWaiting(right))
        assertTrue(right.isPhysicalGamepad())
    }

    @Test
    fun `a half whose pair was not whole when the game started plays on its own`() {
        pads.connect(right, other)
        seatPair()
        JoyCons.onGameStarted()
        JoyCons.setInGame(true)

        assertFalse(JoyCons.isWaiting(right))
        assertTrue(right.isPhysicalGamepad())
    }

    @Test
    fun `a release goes out as its press did after the seating changed`() {
        pads.connect(right, other)
        JoyCons.onSavedOrder(listOf(hardwareIdOf(right)))
        val presses = PadPresses()
        val down = pads.key(right, PadScanCodes.EAST, KeyEvent.KEYCODE_BUTTON_B)
        val up = pads.key(right, PadScanCodes.EAST, KeyEvent.KEYCODE_BUTTON_B, action = KeyEvent.ACTION_UP)

        val pressed = presses.targetOf(down) { PadInput.keyFor(down) }
        JoyCons.onSavedOrder(emptyList())

        assertEquals(PadKey(12, KeyEvent.KEYCODE_BUTTON_B), pressed)
        assertEquals(pressed, presses.targetOf(up) { PadInput.keyFor(up) })
    }

    @Test
    fun `Joy-Cons behind a generic driver stay ordinary pads`() {
        val generic = pads.left(deviceId = 13, axes = FakePads.GENERIC_HID_AXES)
        pads.connect(generic)

        assertNull(JoyCons.halfOf(generic))
        assertNull(keyFor(generic, PadScanCodes.SOUTH))
        assertTrue(generic.isPhysicalGamepad())
    }

    @Test
    fun `a motion sensor is no controller`() {
        val sensor = pads.pad(
            deviceId = 14,
            vendorId = JoyConIds.VENDOR_ID,
            productId = JoyConSide.LEFT.productId,
            name = "Nintendo Switch Left Joy-Con IMU",
            sources = InputDevice.SOURCE_SENSOR
        )
        pads.connect(sensor)

        assertNull(JoyCons.halfOf(sensor))
        assertFalse(sensor.isPhysicalGamepad())
    }

    @Test
    fun `a half joined with its sensor under the sensor's name is still that half`() {
        val joined = pads.pad(
            deviceId = 14,
            vendorId = JoyConIds.VENDOR_ID,
            productId = JoyConSide.LEFT.productId,
            name = "Joy-Con (L) (IMU)",
            sources = InputDevice.SOURCE_GAMEPAD or InputDevice.SOURCE_JOYSTICK or InputDevice.SOURCE_SENSOR
        )
        pads.connect(joined)

        assertEquals(JoyConSide.LEFT, JoyCons.halfOf(joined)?.side)
        assertTrue(joined.isPhysicalGamepad())
        assertEquals("Joy-Con (L)", JoyCons.nameOf(joined))
    }

    @Test
    fun `other pads and the combined Joy-Con pad keep their keys`() {
        val combined = pads.pad(deviceId = 15, vendorId = JoyConIds.VENDOR_ID, productId = JoyConIds.PAIR_PRODUCT_ID)
        pads.connect(combined, other)

        GENERIC_KL_KEYCODES.keys.forEach { scanCode ->
            assertNull(keyFor(combined, scanCode))
            assertNull(keyFor(other, scanCode))
        }
    }

    @Test
    fun `an untouched event comes back as it is`() {
        pads.connect(other)
        val event = pads.key(other, PadScanCodes.SOUTH, KeyEvent.KEYCODE_BUTTON_A)

        assertTrue(PadInput.translate(event) === event)
    }
}
