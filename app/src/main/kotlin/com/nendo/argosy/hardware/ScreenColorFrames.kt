package com.nendo.argosy.hardware

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import java.nio.ByteBuffer

/**
 * The LED colors of one screen picture, as the root screen reader sends them to Argosy.
 */
object ScreenColorFrames {
    const val FRAMES_PER_SECOND = 12
    const val PICTURE_SIZE = 64
    const val BYTES = 6 * Int.SIZE_BYTES

    fun encode(left: SideColors, right: SideColors): ByteArray {
        val buffer = ByteBuffer.allocate(BYTES)
        listOf(left.low, left.mid, left.high, right.low, right.mid, right.high).forEach { buffer.putInt(it.toArgb()) }
        return buffer.array()
    }

    /**
     * The newest whole frame in the first [length] bytes of [bytes], or null when there is none.
     */
    fun newest(bytes: ByteArray, length: Int): Pair<SideColors, SideColors>? {
        val frames = length / BYTES
        if (frames == 0) return null
        val buffer = ByteBuffer.wrap(bytes, (frames - 1) * BYTES, BYTES)
        fun side() = SideColors(low = Color(buffer.getInt()), mid = Color(buffer.getInt()), high = Color(buffer.getInt()))
        return Pair(side(), side())
    }
}
