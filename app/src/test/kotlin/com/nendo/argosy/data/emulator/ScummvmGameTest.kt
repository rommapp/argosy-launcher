package com.nendo.argosy.data.emulator

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class ScummvmGameTest {

    @get:Rule
    val temp = TemporaryFolder()

    @Test
    fun `the ID file names the engine and the target`() {
        assertEquals(ScummvmGame("scumm", "tentacle"), ScummvmGame.parse("scumm:tentacle\n"))
        assertEquals(ScummvmGame(null, "monkey-cd-dos"), ScummvmGame.parse("monkey-cd-dos\r\nignored"))
        assertNull(ScummvmGame.parse("  \n"))
    }

    @Test
    fun `a game folder and any file in it read the folder's ID file`() {
        val dir = temp.newFolder("Day Of The Tentacle (CD DOS)")
        File(dir, "Day Of The Tentacle (CD DOS).scummvm").writeText("scumm:tentacle")
        val data = File(dir, "TENTACLE.000").apply { writeText("data") }

        assertEquals("tentacle", ScummvmGame.of(dir)?.target)
        assertEquals("tentacle", ScummvmGame.of(data)?.target)
    }

    @Test
    fun `a zipped game does not take the ID of another game beside it`() {
        val dir = temp.newFolder("scummvm")
        File(dir, "Other Game.scummvm").writeText("scumm:monkey")
        val zip = File(dir, "Tentacle.zip")
        ZipOutputStream(zip.outputStream()).use { out ->
            out.putNextEntry(ZipEntry("game/tentacle.scummvm"))
            out.write("scumm:tentacle".toByteArray())
            out.closeEntry()
        }
        val bare = File(dir, "Loom.zip")
        ZipOutputStream(bare.outputStream()).use { out ->
            out.putNextEntry(ZipEntry("000.LFL"))
            out.closeEntry()
        }

        assertEquals("tentacle", ScummvmGame.of(zip)?.target)
        assertEquals("loom", ScummvmGame.of(bare)?.target)
    }
}
