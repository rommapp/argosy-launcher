package com.nendo.argosy.data.repository

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class FirmwarePlacementTest {

    @get:Rule
    val temp = TemporaryFolder()

    private fun source(bytes: ByteArray = byteArrayOf(1, 2, 3, 4)): File =
        temp.newFile("neogeo.zip").apply {
            writeBytes(bytes)
            setLastModified(1_700_000_000_000L)
        }

    private fun target(): File = File(temp.newFolder("system"), "neogeo.zip")

    @Test
    fun `a missing target is written with the source's modified time`() {
        val source = source()
        val target = target()

        assertTrue(placeFirmwareCopy(source, target))
        assertArrayEquals(source.readBytes(), target.readBytes())
        assertEquals(source.lastModified(), target.lastModified())
    }

    @Test
    fun `a target placed earlier is left alone`() {
        val source = source()
        val target = target()
        placeFirmwareCopy(source, target)

        assertFalse(placeFirmwareCopy(source, target))
    }

    @Test
    fun `a target of a different size is rewritten`() {
        val source = source()
        val target = target().apply {
            writeBytes(byteArrayOf(9))
            setLastModified(source.lastModified())
        }

        assertTrue(placeFirmwareCopy(source, target))
        assertArrayEquals(source.readBytes(), target.readBytes())
    }

    @Test
    fun `a target of the same size from another time is rewritten`() {
        val source = source()
        val target = target().apply {
            writeBytes(byteArrayOf(9, 9, 9, 9))
            setLastModified(1_600_000_000_000L)
        }

        assertTrue(placeFirmwareCopy(source, target))
        assertArrayEquals(source.readBytes(), target.readBytes())
    }

    @Test
    fun `a replaced source is copied again`() {
        val source = source()
        val target = target()
        placeFirmwareCopy(source, target)
        source.writeBytes(byteArrayOf(5, 6, 7, 8))
        source.setLastModified(1_800_000_000_000L)

        assertTrue(placeFirmwareCopy(source, target))
        assertArrayEquals(byteArrayOf(5, 6, 7, 8), target.readBytes())
    }
}
