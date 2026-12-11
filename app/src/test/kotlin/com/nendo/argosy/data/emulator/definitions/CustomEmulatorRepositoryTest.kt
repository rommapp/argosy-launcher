package com.nendo.argosy.data.emulator.definitions

import com.nendo.argosy.data.storage.FileAccessLayer
import com.nendo.argosy.data.sync.fixtures.realFsFal
import io.mockk.every
import io.mockk.mockk
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.File
import kotlin.io.path.createTempDirectory

class CustomEmulatorRepositoryTest {

    private lateinit var tempDir: File

    @Before
    fun setUp() {
        tempDir = createTempDirectory("custom_emulator_replace").toFile()
    }

    @After
    fun tearDown() {
        tempDir.deleteRecursively()
    }

    @Test
    fun `replace swaps the definition only after the temp file is complete`() {
        val path = File(tempDir, "profile.json")
        path.writeText("original")
        val updated = """{"id":"custom-gba"}""".toByteArray()

        assertTrue(replaceDefinitionFile(realFsFal(), path.absolutePath, updated))

        assertEquals(updated.toString(Charsets.UTF_8), path.readText())
        assertFalse(File("${path.absolutePath}.writing").exists())
    }

    @Test
    fun `replace keeps the original when the temp write fails`() {
        val path = File(tempDir, "profile.json")
        path.writeText("original")
        val fal = mockk<FileAccessLayer>(relaxed = true)
        every { fal.writeBytes(any(), any()) } answers {
            File(firstArg<String>()).writeBytes(byteArrayOf(1))
            false
        }
        every { fal.delete(any()) } answers { File(firstArg<String>()).delete() }

        assertFalse(replaceDefinitionFile(fal, path.absolutePath, "updated".toByteArray()))

        assertEquals("original", path.readText())
        assertFalse(File("${path.absolutePath}.writing").exists())
    }

    @Test
    fun `replace keeps the original when the temp file is shorter than the payload`() {
        val path = File(tempDir, "profile.json")
        path.writeText("original")
        val fal = mockk<FileAccessLayer>(relaxed = true)
        every { fal.writeBytes(any(), any()) } answers {
            File(firstArg<String>()).writeBytes(byteArrayOf(1))
            true
        }
        every { fal.length(any()) } answers { File(firstArg<String>()).length() }
        every { fal.delete(any()) } answers { File(firstArg<String>()).delete() }

        assertFalse(replaceDefinitionFile(fal, path.absolutePath, "updated profile".toByteArray()))

        assertEquals("original", path.readText())
        assertFalse(File("${path.absolutePath}.writing").exists())
    }
}
