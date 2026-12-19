package com.nendo.argosy.data.sync

import android.content.Context
import com.nendo.argosy.data.storage.AndroidDataAccessor
import com.nendo.argosy.data.storage.FileAccessLayerImpl
import com.nendo.argosy.data.storage.ManagedStorageAccessor
import com.nendo.argosy.data.storage.RootFileAccessor
import com.nendo.sigil.SigilFileEntry
import com.nendo.sigil.SigilReadable
import io.mockk.every
import io.mockk.mockk
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.IOException

class FalSigilFileAccessTest {

    private val androidData = mockk<AndroidDataAccessor>(relaxed = true)
    private val managed = mockk<ManagedStorageAccessor>(relaxed = true)
    private val root = mockk<RootFileAccessor>(relaxed = true)
    private val fal = FileAccessLayerImpl(mockk<Context>(relaxed = true), androidData, managed, root)
    private val access = FalSigilFileAccess(fal)

    private val saveRoot = "/storage/emulated/0/Android/data/xyz.aethersx2.android/files"
    private val relativeCards = "Android/data/xyz.aethersx2.android/files/memcards"

    @Before
    fun setUp() {
        every { androidData.isRestrictedAndroidPath(any()) } answers { firstArg<String>().contains("/Android/data/") }
        every { androidData.reaches(any()) } answers {
            androidData.isRestrictedAndroidPath(firstArg()) && androidData.isAltAccessSupported()
        }
        every { androidData.normalizePathForDisplay(any()) } answers { firstArg() }
        every { androidData.isAltAccessSupported() } returns false
        every { root.isAvailable } returns false
    }

    private fun managedFolder(entries: List<ManagedStorageAccessor.DocumentFile>?, listable: Boolean) {
        every { managed.isDirectoryAtPath("primary", relativeCards) } returns true
        every { managed.listFiles("primary", relativeCards) } returns entries
        every { managed.isListableDirectory("primary", relativeCards) } returns listable
    }

    @Test
    fun `a folder that is not there lists as null`() {
        every { managed.isDirectoryAtPath(any(), any()) } returns false

        assertNull(access.list(saveRoot, "memcards"))
    }

    @Test(expected = IOException::class)
    fun `a folder the device refuses to list throws`() {
        managedFolder(entries = null, listable = false)

        access.list(saveRoot, "memcards")
    }

    @Test
    fun `an empty android data folder lists as empty`() {
        managedFolder(entries = null, listable = true)

        assertEquals(emptyList<SigilFileEntry>(), access.list(saveRoot, "memcards"))
    }

    @Test
    fun `an empty folder the alt tier reaches lists as empty`() {
        every { androidData.isAltAccessSupported() } returns true
        every { androidData.isDirectory("$saveRoot/memcards") } returns true
        every { androidData.listFiles("$saveRoot/memcards") } returns emptyArray()
        managedFolder(entries = null, listable = false)

        assertEquals(emptyList<SigilFileEntry>(), access.list(saveRoot, "memcards"))
    }

    @Test
    fun `a folder with entries lists them`() {
        val card = ManagedStorageAccessor.DocumentFile(
            documentId = "primary:$relativeCards/Mcd001.ps2",
            displayName = "Mcd001.ps2",
            mimeType = "application/octet-stream",
            lastModified = 0L,
            size = 8L,
            flags = 0,
            isDirectory = false
        )
        managedFolder(entries = listOf(card), listable = true)

        assertEquals(listOf(SigilFileEntry("Mcd001.ps2", false)), access.list(saveRoot, "memcards"))
    }

    @get:Rule
    val dir = TemporaryFolder()

    private class Source(private val bytes: ByteArray, private val endsAt: Int = bytes.size) : SigilReadable {
        override val size: Long get() = bytes.size.toLong()
        override fun read(position: Long, buffer: ByteArray, offset: Int, length: Int): Int {
            if (position >= endsAt) return -1
            val count = minOf(length, endsAt - position.toInt())
            bytes.copyInto(buffer, offset, position.toInt(), position.toInt() + count)
            return count
        }
        override fun close() = Unit
    }

    @Test
    fun `a save written in pieces lands whole, in folders made for it`() {
        val data = ByteArray(3 * 1024 * 1024) { (it % 251).toByte() }

        assertTrue(access.writeFrom(dir.root.path, "nand/user/save/0001/File1.bin", Source(data)))

        assertArrayEquals(data, dir.root.resolve("nand/user/save/0001/File1.bin").readBytes())
    }

    @Test
    fun `a source that ends early leaves the save as it was`() {
        val save = dir.newFile("File1.bin").apply { writeBytes(byteArrayOf(1, 2, 3)) }

        assertFalse(access.writeFrom(dir.root.path, "File1.bin", Source(ByteArray(64) { 9 }, endsAt = 10)))

        assertArrayEquals(byteArrayOf(1, 2, 3), save.readBytes())
        assertEquals(listOf("File1.bin"), dir.root.list()!!.toList())
    }

    @Test
    fun `an empty folder a restore carries is made, and one already there counts as made`() {
        val kart = "sdmc/Nintendo 3DS/title/00040000/00030800/data/00000001/replay"

        assertTrue(access.makeFolder(dir.root.path, kart))
        assertTrue(access.whole.makeFolder(dir.root.path, kart))

        assertTrue(dir.root.resolve(kart).isDirectory)
    }

    @Test
    fun `a file opened for pieces reports its size and reads at any position`() {
        dir.newFile("File1.bin").writeBytes(byteArrayOf(0, 1, 2, 3, 4, 5))
        val buffer = ByteArray(2)

        access.open(dir.root.path, "File1.bin")!!.use { file ->
            assertEquals(6L, file.size)
            assertEquals(2, file.read(3, buffer, 0, 2))
        }

        assertArrayEquals(byteArrayOf(3, 4), buffer)
        assertNull(access.open(dir.root.path, "missing.bin"))
    }
}
