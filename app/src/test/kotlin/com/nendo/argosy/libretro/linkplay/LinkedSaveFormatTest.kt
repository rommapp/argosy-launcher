package com.nendo.argosy.libretro.linkplay

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LinkedSaveFormatTest {

    private fun coreSave(used: Int, total: Int) = ByteArray(total) { if (it < used) (it * 7).toByte() else -1 }

    private fun hex(text: String) = text.chunked(2).map { it.toInt(16).toByte() }.toByteArray()

    @Test
    fun `a save goes back to its own size when the rest is empty`() {
        val back = LinkedSaveFormat.toOwnSize(coreSave(used = 65_536, total = 131_072), ownSize = 65_536)
        assertArrayEquals(coreSave(used = 65_536, total = 65_536), back)
    }

    @Test
    fun `a save with anything past its own size is kept whole`() {
        val save = coreSave(used = 65_536, total = 131_072).also { it[131_071] = 0 }
        assertArrayEquals(save, LinkedSaveFormat.toOwnSize(save, ownSize = 65_536))
    }

    @Test
    fun `a first save keeps the core's size`() {
        val save = coreSave(used = 100, total = 131_072)
        assertArrayEquals(save, LinkedSaveFormat.toOwnSize(save, ownSize = 0))
    }

    @Test
    fun `the clock file mGBA wrote for Crystal gives Gambatte's start`() {
        val mgba = hex("3200000008000000000000000000000000000000" + "3200000008000000000000000000000000000000" + "e602326b00000000")
        assertEquals(0x6B3200D4L, LinkedSaveFormat.clockStart(mgba))
        assertEquals(0x6B3200D4L, LinkedSaveFormat.clockStart(hex("d400326b00000000")))
    }

    @Test
    fun `a clock survives going to the match and back in either kind of file`() {
        val now = 1_800_000_000L
        for (elapsed in listOf(0L, 59L, 86_399L, 86_400L * 255 + 5, 86_400L * 256, 86_400L * 511 + 86_399)) {
            for (size in listOf(8, 48)) {
                val file = LinkedSaveFormat.clockFile(now - elapsed, ByteArray(size), now)!!
                assertEquals(size, file.size)
                assertEquals("$elapsed in $size bytes", now - elapsed, LinkedSaveFormat.clockStart(file))
            }
        }
    }

    @Test
    fun `a stopped or unknown clock is left alone`() {
        val stopped = ByteArray(48).also { it[16] = 0x40 }
        assertNull(LinkedSaveFormat.clockStart(stopped))
        assertNull(LinkedSaveFormat.clockStart(ByteArray(13)))
        assertNull(LinkedSaveFormat.clockFile(0, ByteArray(13), 1))
    }
}
