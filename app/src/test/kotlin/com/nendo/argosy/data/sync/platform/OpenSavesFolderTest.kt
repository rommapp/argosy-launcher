package com.nendo.argosy.data.sync.platform

import com.nendo.sigil.PosixFileAccess
import com.nendo.sigil.SigilFileEntry
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.File
import kotlin.io.path.createTempDirectory

class OpenSavesFolderTest {

    private lateinit var folder: File
    private lateinit var access: OpenSavesFolderAccess

    private val titleId = "0100A3501946E000"

    @Before
    fun setUp() {
        folder = createTempDirectory("open_saves").toFile()
        access = OpenSavesFolderAccess(PosixFileAccess, folder.absolutePath)
    }

    @After
    fun tearDown() {
        folder.deleteRecursively()
    }

    private fun save(path: String, text: String = "x") =
        File(folder, path).apply { parentFile?.mkdirs() }.writeText(text)

    private fun rootOf(path: String, vararg directories: String) =
        OpenSavesFolder.rootOf(path) { it in directories }

    @Test
    fun `a folder with no saves folder inside is the root itself`() {
        assertEquals(EmulatorSaveRoot(PICKED, open = true), rootOf("$PICKED/"))
    }

    @Test
    fun `a folder under one named saves is still the root itself`() {
        assertEquals(EmulatorSaveRoot("/storage/emulated/0/saves/Peanuts", open = true), rootOf("/storage/emulated/0/saves/Peanuts"))
    }

    @Test
    fun `one game's folder gives the folder that holds it`() {
        assertEquals(EmulatorSaveRoot(PICKED, open = true), rootOf("$PICKED/$titleId"))
        assertEquals(EmulatorSaveRoot(PICKED, open = true), rootOf("$PICKED/${titleId}_device"))
        assertEquals(EmulatorSaveRoot(FILES), rootOf("$FILES/saves/$titleId"))
    }

    @Test
    fun `a folder named saves and one that holds saves give the folder above the games`() {
        assertEquals(EmulatorSaveRoot("/storage/emulated/0"), rootOf("/storage/emulated/0/saves"))
        assertEquals(EmulatorSaveRoot(PICKED), rootOf(PICKED, "$PICKED/saves"))
    }

    @Test
    fun `the package data folder is never an open folder, even before its first save`() {
        assertEquals(EmulatorSaveRoot(FILES), rootOf(FILES))
        assertEquals(EmulatorSaveRoot(FILES), rootOf(FILES.removeSuffix("/files")))
        assertEquals(EmulatorSaveRoot(FILES), rootOf("$FILES/saves"))
    }

    @Test
    fun `Sigil sees the folder as saves holding only the games`() {
        save("$titleId/save.bin")
        save("${titleId}_device/shared.bin")
        save("$titleId.work/save.bin")
        save("Photos/holiday.jpg")
        save("notes.txt")

        assertEquals(listOf(SigilFileEntry("saves", true)), access.list("ignored", ""))
        assertEquals(
            setOf(titleId, "${titleId}_device"),
            access.list("ignored", "saves")?.map { it.name }?.toSet()
        )
        assertEquals(listOf(SigilFileEntry("save.bin", false)), access.list("ignored", "saves/$titleId"))
    }

    @Test
    fun `a missing folder lists as absent`() {
        assertNull(OpenSavesFolderAccess(PosixFileAccess, "${folder.path}/gone").list("ignored", "saves"))
    }

    @Test
    fun `reads and writes land in the game's folder`() {
        assertTrue(access.write("ignored", "saves/$titleId/save.bin", "new".toByteArray()))

        assertEquals("new", File(folder, "$titleId/save.bin").readText())
        assertArrayEquals("new".toByteArray(), access.read("ignored", "saves/$titleId/save.bin"))
    }

    @Test
    fun `nothing outside a game's folder is written or removed`() {
        save("$titleId/save.bin")
        save("Photos/holiday.jpg")

        assertFalse(access.write("ignored", "notes.txt", ByteArray(1)))
        assertFalse(access.write("ignored", "saves/notes.txt", ByteArray(1)))
        assertFalse(access.remove("ignored", "saves/"))
        assertFalse(access.remove("ignored", ""))
        assertFalse(access.remove("ignored", "saves/Photos/holiday.jpg"))

        assertTrue(File(folder, "Photos/holiday.jpg").exists())
        assertTrue(File(folder, "$titleId/save.bin").exists())
        assertTrue(access.remove("ignored", "saves/$titleId/save.bin"))
        assertFalse(File(folder, "$titleId/save.bin").exists())
    }

    @Test
    fun `an empty folder lands in the game's folder and nowhere else`() {
        assertTrue(access.makeFolder("ignored", "saves/$titleId/replay"))
        assertTrue(access.makeFolder("ignored", "saves/$titleId/replay"))

        assertTrue(File(folder, "$titleId/replay").isDirectory)
        assertFalse(access.makeFolder("ignored", "saves/Photos"))
        assertFalse(access.makeFolder("ignored", "notes"))
        assertFalse(File(folder, "Photos").exists())
    }

    @Test
    fun `an open route names files without the saves folder`() {
        val open = SigilRoute("peanuts", PICKED, null, null, openFolder = true)
        val packaged = SigilRoute("peanuts", FILES, null, null)

        assertEquals("$PICKED/$titleId/save.bin", open.fileFor("saves/$titleId/save.bin").path)
        assertEquals(PICKED, open.fileFor("saves").path)
        assertEquals("$FILES/saves/$titleId/save.bin", packaged.fileFor("saves/$titleId/save.bin").path)
        assertEquals(FILES, packaged.sigilRoot)
    }

    private companion object {
        const val PICKED = "/storage/emulated/0/Switch saves"
        const val FILES = "/storage/emulated/0/Android/data/dev.nxnative.android.peanuts/files"
    }
}
