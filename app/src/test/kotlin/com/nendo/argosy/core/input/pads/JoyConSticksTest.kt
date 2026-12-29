package com.nendo.argosy.core.input.pads

import org.junit.Assert.assertEquals
import org.junit.Test

class JoyConSticksTest {

    private val left = JoyConHalf(JoyConSide.LEFT, "l", deviceId = 1)
    private val right = JoyConHalf(JoyConSide.RIGHT, "r", deviceId = 2)
    private val secondLeft = JoyConHalf(JoyConSide.LEFT, "l2", deviceId = 3)
    private val secondRight = JoyConHalf(JoyConSide.RIGHT, "r2", deviceId = 4)
    private val pair = JoyConRole.Paired("p1", leftDeviceId = 1, rightDeviceId = 2)
    private val secondPair = JoyConRole.Paired("p2", leftDeviceId = 3, rightDeviceId = 4)

    private val sticks = JoyConSticks()

    @Test
    fun `each half of a pair keeps the other half's stick where it is`() {
        sticks.onStick(right, pair, turned = false, x = 0.4f, y = -0.6f)

        assertEquals(
            PadSticks(1, leftX = 1f, leftY = 0f, rightX = 0.4f, rightY = -0.6f),
            sticks.onStick(left, pair, turned = false, x = 1f, y = 0f)
        )
        assertEquals(
            PadSticks(1, leftX = 1f, leftY = 0f, rightX = 0f, rightY = 0f),
            sticks.onStick(right, pair, turned = false, x = 0f, y = 0f)
        )
    }

    @Test
    fun `two pairs don't move each other's sticks`() {
        sticks.onStick(left, pair, turned = false, x = 1f, y = 0f)
        sticks.onStick(secondLeft, secondPair, turned = false, x = -1f, y = 0f)

        assertEquals(1f, sticks.onStick(right, pair, turned = false, x = 0f, y = 0f).leftX)
        assertEquals(-1f, sticks.onStick(secondRight, secondPair, turned = false, x = 0f, y = 0f).leftX)
    }

    @Test
    fun `a new device after a reconnect starts centred`() {
        sticks.onStick(left, pair, turned = false, x = 1f, y = 1f)
        val returned = JoyConRole.Paired("p1", leftDeviceId = 9, rightDeviceId = 2)

        assertEquals(PadSticks(9, rightX = 0.5f), sticks.onStick(right, returned, turned = false, x = 0.5f, y = 0f))
    }

    @Test
    fun `up is up on a left half held rail up`() {
        assertEquals(PadSticks(1, leftX = 0f, leftY = -1f), turned(left, x = 1f, y = 0f))
        assertEquals(PadSticks(1, leftX = 1f, leftY = 0f), turned(left, x = 0f, y = 1f))
    }

    @Test
    fun `up is up on a right half held rail up`() {
        assertEquals(PadSticks(2, leftX = 0f, leftY = -1f), turned(right, x = -1f, y = 0f))
        assertEquals(PadSticks(2, leftX = 1f, leftY = 0f), turned(right, x = 0f, y = -1f))
    }

    @Test
    fun `a loose right half moves the right stick`() {
        assertEquals(
            PadSticks(2, rightX = 0.3f, rightY = 0.7f),
            sticks.onStick(right, JoyConRole.Loose, turned = false, x = 0.3f, y = 0.7f)
        )
    }

    private fun turned(half: JoyConHalf, x: Float, y: Float): PadSticks =
        sticks.onStick(half, JoyConRole.Sideways, turned = true, x = x, y = y)
            .let { it.copy(leftX = it.leftX + 0f, leftY = it.leftY + 0f) }
}
