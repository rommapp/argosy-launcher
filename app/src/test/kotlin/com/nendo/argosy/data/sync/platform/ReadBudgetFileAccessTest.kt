package com.nendo.argosy.data.sync.platform

import com.nendo.sigil.PosixFileAccess
import com.nendo.sigil.SigilFileAccess
import com.nendo.sigil.SigilFileEntry
import com.nendo.sigil.SigilStreamFileAccess
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.io.path.createTempDirectory

class ReadBudgetFileAccessTest {

    private class Files(private val sizes: Map<String, Int>) : SigilFileAccess {
        val reads = mutableListOf<String>()
        override fun list(root: String, path: String): List<SigilFileEntry>? = null
        override fun read(root: String, path: String): ByteArray? {
            reads += path
            return sizes[path]?.let { ByteArray(it) { 7 } }
        }
        override fun write(root: String, path: String, data: ByteArray): Boolean = true
        override fun remove(root: String, path: String): Boolean = true
    }

    @Test
    fun `reads within the budget pass through untouched`() {
        val access = ReadBudgetFileAccess(Files(mapOf("a" to 40, "b" to 60)), budgetBytes = 100)

        assertArrayEquals(ByteArray(40) { 7 }, access.read("r", "a"))
        assertArrayEquals(ByteArray(60) { 7 }, access.read("r", "b"))
        assertFalse(access.exceeded)
    }

    @Test
    fun `the read that crosses the budget is refused and marks the save too large`() {
        val access = ReadBudgetFileAccess(Files(mapOf("a" to 60, "b" to 41)), budgetBytes = 100)

        access.read("r", "a")
        assertNull(access.read("r", "b"))
        assertTrue(access.exceeded)
    }

    @Test
    fun `once over budget no further file is read`() {
        val files = Files(mapOf("a" to 101, "b" to 1))
        val access = ReadBudgetFileAccess(files, budgetBytes = 100)

        access.read("r", "a")
        assertNull(access.read("r", "b"))
        assertTrue(files.reads == listOf("a"))
    }

    @Test
    fun `a file larger than what is left is refused before any of it is read`() {
        val dir = createTempDirectory("budget").toFile()
        try {
            File(dir, "small.bin").writeBytes(ByteArray(40))
            File(dir, "large.bin").writeBytes(ByteArray(61))
            var wholeReads = 0
            val counting = object : SigilStreamFileAccess by PosixFileAccess {
                override fun read(root: String, path: String): ByteArray? {
                    wholeReads++
                    return PosixFileAccess.read(root, path)
                }
            }
            val access = ReadBudgetFileAccess(counting, budgetBytes = 100)

            assertArrayEquals(ByteArray(40), access.read(dir.path, "small.bin"))
            assertNull(access.read(dir.path, "large.bin"))
            assertTrue(access.exceeded)
            assertEquals(1, wholeReads)
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun `a missing file costs nothing`() {
        val access = ReadBudgetFileAccess(Files(emptyMap()), budgetBytes = 0)

        assertNull(access.read("r", "absent"))
        assertFalse(access.exceeded)
    }
}
