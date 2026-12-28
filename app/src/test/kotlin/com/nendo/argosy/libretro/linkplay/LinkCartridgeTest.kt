package com.nendo.argosy.libretro.linkplay

import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class LinkCartridgeTest {

    @get:Rule
    val temp = TemporaryFolder()

    private fun rom(type: Int, size: Int = 0x8000) = ByteArray(size).also { if (size > 0x147) it[0x147] = type.toByte() }

    private fun file(name: String, bytes: ByteArray) = File(temp.root, name).apply { writeBytes(bytes) }

    @Test
    fun `games on the chip that reads the device's clock can't be linked, packed or not`() {
        for ((type, expected) in listOf(0x10 to true, 0x1B to true, 0xFF to true, 0xFE to false)) {
            assertEquals("type $type", expected, LinkCartridge.canLink(file("$type.gbc", rom(type)), LinkCore.GAMBATTE))
            val zip = File(temp.root, "$type.zip")
            ZipOutputStream(zip.outputStream()).use {
                it.putNextEntry(ZipEntry("game.gbc"))
                it.write(rom(type))
            }
            assertEquals("packed type $type", expected, LinkCartridge.canLink(zip, LinkCore.GAMBATTE))
        }
    }

    @Test
    fun `the same byte means nothing in a Game Boy Advance game`() {
        assertEquals(true, LinkCartridge.canLink(file("game.gba", rom(0xFE)), LinkCore.GPSP))
    }

    @Test
    fun `a file that is missing or cut off isn't offered`() {
        assertEquals(false, LinkCartridge.canLink(File(temp.root, "none.gb"), LinkCore.GAMBATTE))
        assertEquals(false, LinkCartridge.canLink(file("short.gb", rom(0, size = 100)), LinkCore.GAMBATTE))
        assertEquals(false, LinkCartridge.canLink(file("broken.zip", ByteArray(50)), LinkCore.GAMBATTE))
    }
}
