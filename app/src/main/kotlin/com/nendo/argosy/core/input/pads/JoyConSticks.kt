package com.nendo.argosy.core.input.pads

/**
 * Both sticks of the controller [deviceId] reads as.
 */
data class PadSticks(
    val deviceId: Int,
    val leftX: Float = 0f,
    val leftY: Float = 0f,
    val rightX: Float = 0f,
    val rightY: Float = 0f
)

/**
 * Turns one half's stick reading into the sticks of the controller it is part of. Each half
 * reports only its own stick, so a pair keeps what the other half last reported.
 */
class JoyConSticks {
    private val lastByDevice = mutableMapOf<Int, Pair<Float, Float>>()

    fun onStick(half: JoyConHalf, role: JoyConRole, turned: Boolean, x: Float, y: Float): PadSticks {
        lastByDevice[half.deviceId] = x to y
        if (role is JoyConRole.Paired) {
            val (leftX, leftY) = lastByDevice[role.leftDeviceId] ?: CENTRED
            val (rightX, rightY) = lastByDevice[role.rightDeviceId] ?: CENTRED
            return PadSticks(role.leftDeviceId, leftX, leftY, rightX, rightY)
        }
        if (turned) {
            val (turnedX, turnedY) = JoyConButtons.turnedStick(half.side, x, y)
            return PadSticks(half.deviceId, leftX = turnedX, leftY = turnedY)
        }
        return when (half.side) {
            JoyConSide.LEFT -> PadSticks(half.deviceId, leftX = x, leftY = y)
            JoyConSide.RIGHT -> PadSticks(half.deviceId, rightX = x, rightY = y)
        }
    }

    private companion object {
        val CENTRED = 0f to 0f
    }
}
