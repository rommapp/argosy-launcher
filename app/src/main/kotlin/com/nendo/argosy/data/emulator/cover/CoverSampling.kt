package com.nendo.argosy.data.emulator.cover

import java.io.File
import java.io.RandomAccessFile

data class SamplePoint(val x: Int, val y: Int)

/**
 * The points a cover leaves open to see the screen beneath it: a grid every [spacingPx] pixels,
 * centred so the margins on opposite edges match.
 */
fun coverSampleGrid(widthPx: Int, heightPx: Int, spacingPx: Int): List<SamplePoint> {
    if (widthPx <= 0 || heightPx <= 0 || spacingPx <= 0) return emptyList()
    val columns = widthPx / spacingPx
    val rows = heightPx / spacingPx
    if (columns == 0 || rows == 0) return emptyList()
    val left = (widthPx - (columns - 1) * spacingPx) / 2
    val top = (heightPx - (rows - 1) * spacingPx) / 2
    return buildList {
        for (row in 0 until rows) {
            for (column in 0 until columns) add(SamplePoint(left + column * spacingPx, top + row * spacingPx))
        }
    }
}

/**
 * Reads a raw `screencap` file: a header of width, height and pixel format as little-endian
 * 32-bit words (a fourth word, the colour space, follows on newer Android), then RGBA_8888 rows.
 */
class RawScreenCapture private constructor(
    private val file: RandomAccessFile,
    val width: Int,
    val height: Int,
    private val headerBytes: Long
) : AutoCloseable {

    /**
     * How many of [points] show a channel brighter than [threshold], points outside the capture
     * left uncounted.
     */
    fun countLit(points: List<SamplePoint>, threshold: Int): Int {
        val pixel = ByteArray(BYTES_PER_PIXEL)
        return points.count { point ->
            if (point.x !in 0 until width || point.y !in 0 until height) return@count false
            file.seek(headerBytes + (point.y.toLong() * width + point.x) * BYTES_PER_PIXEL)
            file.readFully(pixel)
            maxOf(pixel[0].toInt() and 0xFF, pixel[1].toInt() and 0xFF, pixel[2].toInt() and 0xFF) > threshold
        }
    }

    override fun close() = file.close()

    companion object {
        private const val BYTES_PER_PIXEL = 4
        private const val RGBA_8888 = 1

        /**
         * Null when the file is missing, not RGBA_8888, or shorter than its header promises.
         */
        fun open(source: File): RawScreenCapture? {
            if (!source.isFile) return null
            val file = runCatching { RandomAccessFile(source, "r") }.getOrNull() ?: return null
            val header = ByteArray(12)
            val read = runCatching { file.readFully(header) }.isSuccess
            val width = littleEndianInt(header, 0)
            val height = littleEndianInt(header, 4)
            val format = littleEndianInt(header, 8)
            val pixelBytes = width.toLong() * height * BYTES_PER_PIXEL
            val headerBytes = file.length() - pixelBytes
            if (!read || format != RGBA_8888 || width <= 0 || height <= 0 || headerBytes !in 12L..16L) {
                file.close()
                return null
            }
            return RawScreenCapture(file, width, height, headerBytes)
        }

        private fun littleEndianInt(bytes: ByteArray, offset: Int): Int =
            (bytes[offset].toInt() and 0xFF) or
                ((bytes[offset + 1].toInt() and 0xFF) shl 8) or
                ((bytes[offset + 2].toInt() and 0xFF) shl 16) or
                ((bytes[offset + 3].toInt() and 0xFF) shl 24)
    }
}
