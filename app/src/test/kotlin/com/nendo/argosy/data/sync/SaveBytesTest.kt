package com.nendo.argosy.data.sync

import okio.Buffer
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class SaveBytesTest {

    @get:Rule
    val dir = TemporaryFolder()

    private fun sent(bytes: SaveBytes): ByteArray = Buffer().also { bytes.requestBody(null).writeTo(it) }.readByteArray()

    @Test
    fun `a stored copy sends only the save, never the bytes after it`() {
        val cached = dir.newFile("Lunar.srm").apply { writeBytes(byteArrayOf(1, 2, 3, 9, 9)) }
        val save = SaveBytes.Stored(cached, length = 3)

        assertEquals(3L, save.requestBody(null).contentLength())
        assertArrayEquals(byteArrayOf(1, 2, 3), sent(save))
        assertArrayEquals(byteArrayOf(1, 2, 3), sent(save))
    }

    @Test
    fun `a stored copy moved into the cache stays where it was`() {
        val cached = dir.newFile("Lunar.srm").apply { writeBytes(byteArrayOf(1, 2, 3, 9)) }
        val target = dir.root.resolve("copy.srm")

        assertTrue(SaveBytes.Stored(cached, length = 3).moveTo(target))
        SaveBytes.Stored(cached).release()

        assertArrayEquals(byteArrayOf(1, 2, 3), target.readBytes())
        assertArrayEquals(byteArrayOf(1, 2, 3, 9), cached.readBytes())
    }

    @Test
    fun `a temporary unit is handed over by its move, and released when it is not`() {
        val moved = dir.newFile("unit_1").apply { writeBytes(byteArrayOf(5, 6)) }
        val target = dir.root.resolve("cached.zip")

        assertTrue(SaveBytes.Temporary(moved).moveTo(target))
        assertFalse(moved.exists())
        assertArrayEquals(byteArrayOf(5, 6), target.readBytes())

        val dropped = dir.newFile("unit_2").apply { writeBytes(byteArrayOf(7)) }
        SaveBytes.Temporary(dropped).release()
        assertFalse(dropped.exists())
    }

    @Test
    fun `a unit held in memory sends and writes its bytes`() {
        val save = SaveBytes.InMemory(byteArrayOf(4, 4))
        val target = dir.root.resolve("held.srm")

        assertArrayEquals(byteArrayOf(4, 4), sent(save))
        assertTrue(save.moveTo(target))
        assertArrayEquals(byteArrayOf(4, 4), target.readBytes())
    }
}
