package com.nendo.argosy.libretro

import android.view.InputDevice
import android.view.MotionEvent
import com.swordfish.libretrodroid.GLRetroView

/**
 * Which port each pad last moved a stick or D-pad on, so the core lets go of them when the pad
 * leaves. Both halves of a Joy-Con pair count for the pair's port.
 */
class PortSticks(
    private val portOf: (InputDevice) -> Int?,
    private val send: (source: Int, x: Float, y: Float, port: Int) -> Unit
) {
    private val portByDevice = mutableMapOf<Int, Int>()

    /**
     * Notes [event] as the system delivered it.
     */
    fun onMotion(event: MotionEvent) {
        portByDevice[event.deviceId] = event.device?.let(portOf) ?: return
    }

    fun onRemoved(deviceId: Int) {
        val port = portByDevice.remove(deviceId)?.takeIf { it >= 0 } ?: return
        SOURCES.forEach { send(it, 0f, 0f, port) }
    }

    private companion object {
        val SOURCES = listOf(
            GLRetroView.MOTION_SOURCE_DPAD,
            GLRetroView.MOTION_SOURCE_ANALOG_LEFT,
            GLRetroView.MOTION_SOURCE_ANALOG_RIGHT
        )
    }
}
