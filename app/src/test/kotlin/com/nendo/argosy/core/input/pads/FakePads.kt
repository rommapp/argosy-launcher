package com.nendo.argosy.core.input.pads

import android.view.InputDevice
import android.view.KeyEvent
import android.view.MotionEvent
import com.nendo.argosy.core.input.ControllerDetector
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkObject
import io.mockk.mockkStatic
import io.mockk.unmockkObject
import io.mockk.unmockkStatic

/**
 * Input devices as Android lists them, and the Joy-Cons seated on them.
 */
class FakePads {
    private val range = mockk<InputDevice.MotionRange>()

    @Volatile
    private var connected: Map<Int, InputDevice> = emptyMap()

    fun install() {
        mockkStatic(InputDevice::class)
        mockkObject(ControllerDetector)
        every { ControllerDetector.isBuiltInPad(any()) } returns false
        every { InputDevice.getDeviceIds() } answers { connected.keys.toIntArray() }
        every { InputDevice.getDevice(any()) } answers { connected[firstArg<Int>()] }
        connect()
        resetJoyCons()
    }

    fun uninstall() {
        resetJoyCons()
        unmockkObject(ControllerDetector)
        unmockkStatic(InputDevice::class)
    }

    fun connect(vararg devices: InputDevice) {
        connected = devices.associateBy { it.id }
    }

    fun left(deviceId: Int, descriptor: String = "l$deviceId", axes: Set<Int> = LEFT_AXES) =
        pad(deviceId, JoyConIds.VENDOR_ID, JoyConSide.LEFT.productId, "Nintendo Switch Left Joy-Con", descriptor, axes)

    fun right(deviceId: Int, descriptor: String = "r$deviceId", axes: Set<Int> = RIGHT_AXES) =
        pad(deviceId, JoyConIds.VENDOR_ID, JoyConSide.RIGHT.productId, "Nintendo Switch Right Joy-Con", descriptor, axes)

    fun pad(
        deviceId: Int,
        vendorId: Int = 0x045e,
        productId: Int = 0x028e,
        name: String = "Gamepad",
        descriptor: String = "pad$deviceId",
        axes: Set<Int> = LEFT_AXES,
        sources: Int = InputDevice.SOURCE_GAMEPAD or InputDevice.SOURCE_JOYSTICK
    ): InputDevice = mockk {
        every { id } returns deviceId
        every { this@mockk.sources } returns sources
        every { isVirtual } returns false
        every { this@mockk.name } returns name
        every { this@mockk.vendorId } returns vendorId
        every { this@mockk.productId } returns productId
        every { this@mockk.descriptor } returns descriptor
        every { getMotionRange(any()) } answers { range.takeIf { firstArg<Int>() in axes } }
    }

    fun key(device: InputDevice?, scanCode: Int, keyCode: Int, action: Int = KeyEvent.ACTION_DOWN, deviceId: Int = device?.id ?: 0) =
        mockk<KeyEvent> {
            every { this@mockk.device } returns device
            every { this@mockk.deviceId } returns deviceId
            every { this@mockk.scanCode } returns scanCode
            every { this@mockk.keyCode } returns keyCode
            every { this@mockk.action } returns action
            every { repeatCount } returns 0
        }

    private fun resetJoyCons() {
        JoyCons.setInGame(false)
        JoyCons.onGameStarted()
        JoyCons.onSavedOrder(emptyList())
    }

    companion object {
        val LEFT_AXES = setOf(MotionEvent.AXIS_X, MotionEvent.AXIS_Y)
        val RIGHT_AXES = setOf(MotionEvent.AXIS_RX, MotionEvent.AXIS_RY)
        val GENERIC_HID_AXES = setOf(MotionEvent.AXIS_HAT_X, MotionEvent.AXIS_HAT_Y)
    }
}
