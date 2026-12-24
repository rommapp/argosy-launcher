package com.nendo.argosy.data.sync.snapshot

import android.content.Context
import com.nendo.argosy.data.remote.romm.RomMChannel
import com.nendo.argosy.data.sync.SaveVersionKeys
import com.squareup.moshi.Moshi
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class SnapshotLibraryCacheTest {

    @get:Rule
    val tempDir = TemporaryFolder()

    private val moshi = Moshi.Builder().build()

    private fun cache(): SnapshotLibraryCache {
        val context = mockk<Context>()
        every { context.filesDir } returns tempDir.root
        return SnapshotLibraryCache(context, moshi)
    }

    private val library = SnapshotLibrary(
        romFileId = 99,
        mine = listOf(SnapshotChannelEntry(RomMChannel(id = "c-main", label = "Main Game", currentSnapshotId = 50, romFileId = 99), emptyList())),
        community = emptyList(),
        backups = emptyList(),
        deviceChannelId = "c-main"
    )

    @Test
    fun `a stored library comes back after a restart`() = runBlocking {
        cache().put(3L, US, library)

        assertEquals(library, cache().get(3L, US))
    }

    @Test
    fun `another account never reads it`() = runBlocking {
        cache().put(3L, US, library)

        assertNull(cache().get(4L, US))
    }

    @Test
    fun `each version has its own library`() = runBlocking {
        val french = library.copy(romFileId = 98, mine = emptyList())
        cache().put(3L, US, library)
        cache().put(3L, FRENCH, french)

        assertEquals(library, cache().get(3L, US))
        assertEquals(french, cache().get(3L, FRENCH))
    }

    @Test
    fun `a library stored for the game alone answers for the file it names and no other`() = runBlocking {
        cache().put(3L, SaveVersionKeys.mainOf(7L), library)

        assertEquals(library, cache().get(3L, SaveVersionKeys.mainOf(7L)))
        assertEquals(library, cache().get(3L, US))
        assertNull(cache().get(3L, FRENCH))
    }

    private companion object {
        val US = SaveVersionKeys.ofRecord(7L, 99L)
        val FRENCH = SaveVersionKeys.ofRecord(7L, 98L)
    }
}
