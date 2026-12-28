package com.nendo.argosy.libretro.linkplay

import org.apache.commons.compress.archivers.sevenz.SevenZOutputFile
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

    private fun rom(type: Int) = ByteArray(0x8000).also {
        byteArrayOf(0xCE.toByte(), 0xED.toByte(), 0x66, 0x66).copyInto(it, 0x104)
        it[0x147] = type.toByte()
    }

    private fun file(name: String, bytes: ByteArray) = File(temp.root, name).apply { writeBytes(bytes) }

    private fun zip(name: String, rom: ByteArray) = File(temp.root, name).also { file ->
        ZipOutputStream(file.outputStream()).use {
            it.putNextEntry(ZipEntry("game.gbc"))
            it.write(rom)
        }
    }

    private fun sevenZ(name: String, rom: ByteArray) = File(temp.root, name).also { file ->
        SevenZOutputFile(file).use {
            it.putArchiveEntry(it.createArchiveEntry(file("game.gbc", rom), "game.gbc"))
            it.write(rom)
            it.closeArchiveEntry()
        }
    }

    @Test
    fun `games on the chip that reads the device's clock can't be linked, however they are packed`() {
        for ((type, expected) in listOf(0x10 to true, 0x1B to true, 0xFF to true, 0xFE to false)) {
            val files = listOf(
                file("$type.gbc", rom(type)), zip("$type.zip", rom(type)), zip("$type-zipped.gbc", rom(type)),
                sevenZ("$type.7z", rom(type)), sevenZ("$type-packed.gbc", rom(type))
            )
            for (each in files) assertEquals(each.name, expected, LinkCartridge.canLink(each, LinkCore.GAMBATTE))
        }
    }

    @Test
    fun `a format nobody unpacks isn't taken for a game`() {
        val rar = "Rar!".toByteArray() + ByteArray(0x8000) { (it * 7).toByte() }
        assertEquals(false, LinkCartridge.canLink(file("game.rar", rar), LinkCore.GAMBATTE))
        assertEquals(false, LinkCartridge.canLink(file("game.gbc", rar), LinkCore.GAMBATTE))
    }

    @Test
    fun `the same byte means nothing in a Game Boy Advance game`() {
        assertEquals(true, LinkCartridge.canLink(file("game.gba", rom(0xFE)), LinkCore.GPSP))
    }

    @Test
    fun `a file that is missing or cut off isn't offered`() {
        assertEquals(false, LinkCartridge.canLink(File(temp.root, "none.gb"), LinkCore.GAMBATTE))
        assertEquals(false, LinkCartridge.canLink(file("short.gb", ByteArray(100)), LinkCore.GAMBATTE))
        assertEquals(false, LinkCartridge.canLink(file("broken.zip", zip("whole.zip", rom(0)).readBytes().copyOf(60)), LinkCore.GAMBATTE))
    }
}
