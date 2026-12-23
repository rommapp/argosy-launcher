package com.nendo.argosy.data.sync.platform

import com.nendo.argosy.data.emulator.definitions.BundledDefinitionsRule
import com.nendo.sigil.SigilFileAccess
import com.nendo.sigil.SigilFileEntry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.io.File

class RenamedAnchorFolderTest {

    @get:Rule
    val definitions = BundledDefinitionsRule()

    private val cemuDefault = listOf("/storage/emulated/0/Android/data/info.cemu.cemu/files/mlc01/usr/save/00050000")

    @Test
    fun `a cemu mlc folder under another name stands for mlc01`() {
        assertEquals(
            EmulatorSaveRoot("/storage/emulated/0/CemuMlc", renamedAnchor = "mlc01"),
            SigilSaveHandler.renamedAnchorRoot("/storage/emulated/0/CemuMlc/usr/save/00050000", "cemu", cemuDefault)
        )
    }

    @Test
    fun `a folder that ends differently below the anchor is no root`() {
        assertNull(SigilSaveHandler.renamedAnchorRoot("/storage/emulated/0/CemuMlc/usr/save", "cemu", cemuDefault))
    }

    @Test
    fun `dolphin's nand root stands for Wii, the anchor its wii path runs through`() {
        val wiiDefault = listOf("/storage/emulated/0/Android/data/org.dolphinemu.dolphinemu/files/Wii/title/00010000")

        assertEquals(
            EmulatorSaveRoot("/storage/emulated/0/WiiNand", renamedAnchor = "Wii"),
            SigilSaveHandler.renamedAnchorRoot("/storage/emulated/0/WiiNand/title/00010000", "dolphin_standalone", wiiDefault)
        )
    }

    @Test
    fun `a card folder is the anchor itself when nothing sits below it`() {
        val cardsDefault = listOf("/storage/emulated/0/Android/data/com.github.stenzek.duckstation/files/memcards")

        assertEquals(
            EmulatorSaveRoot("/storage/emulated/0/PSX/cards", renamedAnchor = "memcards"),
            SigilSaveHandler.renamedAnchorRoot("/storage/emulated/0/PSX/cards/", "duckstation", cardsDefault)
        )
    }

    @Test
    fun `a layout whose anchor spans folders has no renamed root`() {
        assertNull(SigilSaveHandler.renamedAnchorRoot("/x/cards", "armsx1", listOf("/y/files/psxlab/cards")))
    }

    @Test
    fun `the route maps sigil's anchor paths onto the folder`() {
        val route = SigilRoute("cemu", "/storage/emulated/0/CemuMlc", "info.cemu.cemu", null, renamedAnchor = "mlc01")

        assertEquals(RenamedAnchorFolder.SIGIL_ROOT, route.sigilRoot)
        assertEquals(File("/storage/emulated/0/CemuMlc/usr/save/00050000"), route.fileFor("mlc01/usr/save/00050000"))
    }

    @Test
    fun `the access lists only the anchor at the top and keeps everything inside the folder`() {
        val calls = mutableListOf<String>()
        val delegate = object : SigilFileAccess {
            override fun list(root: String, path: String): List<SigilFileEntry> {
                calls += "list $root|$path"
                return listOf(SigilFileEntry("usr", true))
            }
            override fun read(root: String, path: String): ByteArray {
                calls += "read $root|$path"
                return byteArrayOf(1)
            }
            override fun write(root: String, path: String, data: ByteArray): Boolean {
                calls += "write $root|$path"
                return true
            }
            override fun remove(root: String, path: String): Boolean {
                calls += "remove $root|$path"
                return true
            }
        }
        val access = RenamedAnchorAccess(delegate, "/real", "mlc01")
        val root = RenamedAnchorFolder.SIGIL_ROOT

        assertEquals(listOf(SigilFileEntry("mlc01", true)), access.list(root, ""))
        assertEquals(listOf(SigilFileEntry("usr", true)), access.list(root, "mlc01"))
        assertTrue(access.write(root, "mlc01/usr/save/a.bin", byteArrayOf(2)))
        assertFalse(access.write(root, "other/a.bin", byteArrayOf(2)))
        assertNull(access.read(root, "mlc01x/a.bin"))
        assertFalse(access.remove(root, "mlc01/"))
        assertEquals(listOf("list /real|", "write /real|usr/save/a.bin"), calls)
    }
}
