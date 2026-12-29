package com.nendo.argosy.core.input.pads

import android.view.InputDevice
import android.view.KeyEvent
import com.nendo.argosy.core.input.ControllerDetector
import com.nendo.argosy.core.input.DetectedLayout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test

class HoriSwitchPadsTest {

    private val pads = FakePads()
    private val drum = pads.pad(1, vendorId = 0x0f0d, productId = 0x00f0, name = DRUM_NAME)
    private val retroidCopy = pads.pad(2, vendorId = 0x2022, productId = 0x3001, name = DRUM_NAME)

    @Before
    fun setUp() = pads.install()

    @After
    fun tearDown() = pads.uninstall()

    private val printed = mapOf(
        306 to KeyEvent.KEYCODE_BUTTON_A,
        305 to KeyEvent.KEYCODE_BUTTON_B,
        307 to KeyEvent.KEYCODE_BUTTON_X,
        304 to KeyEvent.KEYCODE_BUTTON_Y,
        308 to KeyEvent.KEYCODE_BUTTON_L1,
        309 to KeyEvent.KEYCODE_BUTTON_R1,
        310 to KeyEvent.KEYCODE_BUTTON_L2,
        311 to KeyEvent.KEYCODE_BUTTON_R2,
        312 to KeyEvent.KEYCODE_BUTTON_SELECT,
        313 to KeyEvent.KEYCODE_BUTTON_START,
        314 to KeyEvent.KEYCODE_BUTTON_THUMBL,
        315 to KeyEvent.KEYCODE_BUTTON_THUMBR,
        316 to KeyEvent.KEYCODE_BUTTON_MODE,
        317 to KeyEvent.KEYCODE_UNKNOWN
    )

    private fun keyCode(device: InputDevice, scanCode: Int, arrived: Int? = GENERIC_KL_KEYCODES[scanCode]): Int? =
        PadInput.keyFor(pads.key(device, scanCode, arrived ?: KeyEvent.KEYCODE_UNKNOWN))?.keyCode

    @Test
    fun `the drum's buttons arrive as printed`() {
        assertEquals(printed, printed.mapValues { (scanCode, _) -> keyCode(drum, scanCode) })
    }

    @Test
    fun `the Retroid's copy of the drum is corrected the same way`() {
        assertEquals(printed, printed.mapValues { (scanCode, _) -> keyCode(retroidCopy, scanCode) })
    }

    @Test
    fun `the Retroid's own pad is never corrected`() {
        val ownPad = pads.pad(3, vendorId = 0x2022, productId = 0x3001, name = "Retroid Pocket Controller")

        printed.keys.forEach { assertNull(keyCode(ownPad, it)) }
    }

    @Test
    fun `a HORI pad the system has a layout for is left alone`() {
        val horipad = pads.pad(4, vendorId = 0x0f0d, productId = 0x00c1, name = "HORIPAD S")
        val horipadLayout = mapOf(
            304 to KeyEvent.KEYCODE_BUTTON_X,
            305 to KeyEvent.KEYCODE_BUTTON_A,
            306 to KeyEvent.KEYCODE_BUTTON_B,
            307 to KeyEvent.KEYCODE_BUTTON_Y,
            308 to KeyEvent.KEYCODE_BUTTON_L1,
            309 to KeyEvent.KEYCODE_BUTTON_R1,
            310 to KeyEvent.KEYCODE_BUTTON_L2,
            311 to KeyEvent.KEYCODE_BUTTON_R2,
            312 to KeyEvent.KEYCODE_BUTTON_SELECT,
            313 to KeyEvent.KEYCODE_BUTTON_START,
            314 to KeyEvent.KEYCODE_BUTTON_THUMBL,
            315 to KeyEvent.KEYCODE_BUTTON_THUMBR,
            316 to KeyEvent.KEYCODE_HOME,
            317 to KeyEvent.KEYCODE_BUTTON_MODE
        )

        horipadLayout.forEach { (scanCode, arrived) -> assertNull(keyCode(horipad, scanCode, arrived)) }
    }

    @Test
    fun `a HORI pad with another button order is left alone`() {
        val wireless = pads.pad(5, vendorId = 0x0f0d, productId = 0x00f6, name = "HORI Wireless Switch Pad")

        printed.keys.forEach { assertNull(keyCode(wireless, it)) }
    }

    @Test
    fun `the drum and its copy show Nintendo lettering`() {
        assertEquals(DetectedLayout.NINTENDO, ControllerDetector.detectFromDevice(drum).layout)
        assertEquals(DetectedLayout.NINTENDO, ControllerDetector.detectFromDevice(retroidCopy).layout)
    }

    private companion object {
        const val DRUM_NAME = "HORI CO.,LTD. Taiko Controller"
    }
}
