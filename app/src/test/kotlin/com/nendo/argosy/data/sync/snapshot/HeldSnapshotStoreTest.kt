package com.nendo.argosy.data.sync.snapshot

import android.content.Context
import com.nendo.argosy.data.sync.SaveBytes
import com.nendo.argosy.data.sync.SaveVersionKeys
import io.mockk.every
import io.mockk.mockk
import okio.Buffer
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.RandomAccessFile
import java.time.Duration
import java.time.Instant

class HeldSnapshotStoreTest {
    @get:Rule
    val temp = TemporaryFolder()

    private val context = mockk<Context>()
    private lateinit var store: HeldSnapshotStore
    private val keptAt = Instant.parse("2026-12-23T10:00:00Z")

    @Before
    fun setUp() {
        every { context.filesDir } returns temp.root
        store = HeldSnapshotStore(context)
    }

    @Test
    fun `everything kept comes back after the live files are gone`() {
        val state = temp.newFile("Game.state.auto").apply { writeBytes(byteArrayOf(4, 5)) }
        val shot = temp.newFile("Game.state.auto.png").apply { writeBytes(byteArrayOf(6)) }
        val held = held(states = listOf(StatePart("snes9x", "auto", state, "state-hash", shot, false)))

        assertTrue(store.keep(held, keptAt))
        state.delete()
        shot.delete()

        val read = kept(GAME)!!
        assertEquals("game.zip", read.romPath)
        assertEquals(41L, read.parentSnapshotId)
        assertNull(read.channelName)
        assertEquals("save-hash", read.save!!.contentHash)
        assertArrayEquals(byteArrayOf(1, 2, 3), bytesOf(read.save!!))
        val part = read.states.single()
        assertEquals(listOf("snes9x", "auto", "state-hash"), listOf(part.core, part.slot, part.hash))
        assertArrayEquals(byteArrayOf(4, 5), part.file.readBytes())
        assertArrayEquals(byteArrayOf(6), part.screenshot!!.readBytes())
        assertEquals(listOf(GAME), store.gamesOf(OWNER))
        assertTrue(store.gamesOf(OWNER + 1).isEmpty())
    }

    @Test
    fun `a snapshot that cannot be stored leaves the one before it`() {
        store.keep(held(), keptAt)
        val missing = StatePart("snes9x", "1", File(temp.root, "gone"), "x", null, false)

        assertFalse(store.keep(held(hash = "newer", states = listOf(missing)), keptAt))

        assertEquals("save-hash", kept(GAME)!!.save!!.contentHash)
        assertEquals(listOf(GAME), store.gamesOf(OWNER))
    }

    @Test
    fun `a snapshot that cannot be moved into place leaves the one before it`() {
        store.keep(held(), keptAt)
        val target = heldFolders().single()
        val staging = File(target.parentFile, "${target.name}.tmp").apply { mkdirs() }

        val moved = runCatching {
            HeldSnapshotStore.putInPlace(staging, target) { from, to -> from != staging && from.renameTo(to) }
        }

        assertTrue(moved.isFailure)
        assertEquals("save-hash", kept(GAME)!!.save!!.contentHash)
        assertArrayEquals(byteArrayOf(1, 2, 3), bytesOf(kept(GAME)!!.save!!))
    }

    @Test
    fun `a snapshot set aside when the app died is read again, and never over a newer one`() {
        store.keep(held(), keptAt)
        val target = heldFolders().single()
        val aside = File(target.parentFile, "${target.name}.replaced")
        assertTrue(target.renameTo(aside))

        assertEquals("save-hash", kept(GAME)!!.save!!.contentHash)

        target.copyRecursively(aside)
        store.keep(held(hash = "newer"), keptAt)
        assertEquals("newer", kept(GAME)!!.save!!.contentHash)
        assertFalse(aside.exists())
    }

    @Test
    fun `releasing a synced snapshot leaves a newer one alone`() {
        store.keep(held(), keptAt)
        val synced = kept(GAME)!!
        store.keep(held(hash = "newer"), keptAt)

        store.release(synced)
        assertEquals("newer", kept(GAME)!!.save!!.contentHash)

        store.release(kept(GAME)!!)
        assertNull(kept(GAME))
    }

    @Test
    fun `only a snapshot over the limit goes after 72 hours`() {
        store.keep(held(), keptAt)
        store.keep(held(game = 6L, states = listOf(largeState())), keptAt)

        store.removeExpired(keptAt + Duration.ofHours(71))
        assertNotNull(kept(6L))

        store.removeExpired(keptAt + Duration.ofHours(72))
        assertNull(kept(6L))

        store.removeExpired(keptAt + Duration.ofDays(365))
        assertNotNull(kept(GAME))
    }

    private fun largeState(): StatePart {
        val file = temp.newFile("large")
        RandomAccessFile(file, "rw").use { it.setLength(HeldSnapshotStore.LARGE_BYTES) }
        return StatePart("dolphin", "1", file, "large", null, false)
    }

    private fun bytesOf(unit: SnapshotUnit): ByteArray =
        Buffer().also { unit.bytes.requestBody(null).writeTo(it) }.readByteArray()

    @Test
    fun `two versions of a game are held side by side and released on their own`() {
        store.keep(held(hash = "us", file = 61L), keptAt)
        store.keep(held(hash = "french", file = 62L, romPath = "france.zip"), keptAt)
        store.keep(held(hash = "newer us", file = 61L), keptAt)

        assertEquals(listOf(GAME), store.gamesOf(OWNER))
        assertEquals(mapOf(61L to "newer us", 62L to "french"), hashesByFile())

        store.release(store.heldOf(OWNER, GAME).first { it.version.romFileId == 61L })
        assertEquals(mapOf(62L to "french"), hashesByFile())
    }

    @Test
    fun `a folder named by the game alone is the main file's, is replaced by that rom only and can be released`() {
        store.keep(held(hash = "old", file = 0L), keptAt)
        val folder = heldFolders().single()
        assertEquals("5", folder.name)
        val manifest = File(folder, "snapshot.json")
        manifest.writeText(org.json.JSONObject(manifest.readText()).apply { remove("rom_file") }.toString())
        assertEquals(SaveVersionKeys.mainOf(GAME), kept(GAME)!!.version)

        store.keep(held(hash = "french", file = 62L, romPath = "france.zip"), keptAt)
        assertEquals(mapOf(0L to "old", 62L to "french"), hashesByFile())

        store.keep(held(hash = "newer", file = 61L), keptAt)
        assertEquals(mapOf(61L to "newer", 62L to "french"), hashesByFile())

        store.heldOf(OWNER, GAME).forEach(store::release)
        assertTrue(store.gamesOf(OWNER).isEmpty())
    }

    @Test
    fun `a snapshot of a main file with no known ID stays when another file becomes the main one`() {
        store.keep(held(hash = "us", file = 0L, romPath = "usa.zip"), keptAt)
        store.keep(held(hash = "french", file = 0L, romPath = "france.zip"), keptAt)
        store.keep(held(hash = "newer french", file = 0L, romPath = "france.zip"), keptAt)

        assertEquals(
            mapOf("usa.zip" to "us", "france.zip" to "newer french"),
            store.heldOf(OWNER, GAME).associate { it.romPath to it.save!!.contentHash }
        )
        assertEquals(listOf(GAME), store.gamesOf(OWNER))

        store.release(store.heldOf(OWNER, GAME).first { it.romPath == "france.zip" })
        assertEquals("us", kept(GAME)!!.save!!.contentHash)
    }

    private fun hashesByFile() =
        store.heldOf(OWNER, GAME).associate { it.version.romFileId to it.save!!.contentHash }

    private fun heldFolders() = temp.root.walkTopDown().filter { File(it, "snapshot.json").isFile }.toList()

    private fun kept(game: Long) = store.heldOf(OWNER, game).singleOrNull()

    private fun held(
        game: Long = GAME,
        hash: String = "save-hash",
        states: List<StatePart> = emptyList(),
        file: Long = 0L,
        romPath: String = "game.zip"
    ) = HeldSnapshot(
        ownerUserId = OWNER,
        version = SaveVersionKeys.ofRecord(game, file),
        rommId = 70L,
        romPath = romPath,
        emulatorId = "argosy",
        channelName = null,
        parentSnapshotId = 41L,
        isParentByChoice = false,
        isHardcore = false,
        save = SnapshotUnit(SaveBytes.InMemory(byteArrayOf(1, 2, 3)), "game.srm", hash, "identity", "SINGLE", "native"),
        states = states
    )

    private companion object {
        const val OWNER = 3L
        const val GAME = 5L
    }
}
