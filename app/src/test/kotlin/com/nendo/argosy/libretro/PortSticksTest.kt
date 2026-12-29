package com.nendo.argosy.libretro

import android.view.InputDevice
import android.view.MotionEvent
import com.swordfish.libretrodroid.GLRetroView
import io.mockk.every
import io.mockk.mockk
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PortSticksTest {

    private val left = mockk<InputDevice>()
    private val right = mockk<InputDevice>()
    private val other = mockk<InputDevice>()
    private val sent = mutableListOf<Pair<Int, Int>>()
    private val sticks = PortSticks({ if (it === other) 1 else 0 }) { source, x, y, port ->
        assertEquals(0f to 0f, x to y)
        sent += source to port
    }

    private fun move(id: Int, pad: InputDevice) = sticks.onMotion(
        mockk<MotionEvent> {
            every { deviceId } returns id
            every { device } returns pad
        }
    )

    @Test
    fun `either half of a pair leaving centres the pair's sticks and nobody else's`() {
        listOf(11, 12).forEach { gone ->
            sent.clear()
            move(11, left)
            move(12, right)
            move(20, other)

            sticks.onRemoved(gone)

            val sources = listOf(
                GLRetroView.MOTION_SOURCE_DPAD,
                GLRetroView.MOTION_SOURCE_ANALOG_LEFT,
                GLRetroView.MOTION_SOURCE_ANALOG_RIGHT
            )
            assertEquals(sources.map { it to 0 }, sent)
        }
    }

    @Test
    fun `a pad that moved nothing leaves the sticks alone`() {
        sticks.onRemoved(20)

        assertTrue(sent.isEmpty())
    }
}
