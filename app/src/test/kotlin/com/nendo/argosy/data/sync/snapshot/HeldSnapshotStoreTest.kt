package com.nendo.argosy.data.sync.snapshot

import android.content.Context
import com.nendo.argosy.data.sync.SaveBytes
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

        val read = store.get(OWNER, GAME)!!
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

        assertEquals("save-hash", store.get(OWNER, GAME)!!.save!!.contentHash)
        assertEquals(listOf(GAME), store.gamesOf(OWNER))
    }

    @Test
    fun `releasing a synced snapshot leaves a newer one alone`() {
        store.keep(held(), keptAt)
        val synced = store.get(OWNER, GAME)!!
        store.keep(held(hash = "newer"), keptAt)

        store.release(synced)
        assertEquals("newer", store.get(OWNER, GAME)!!.save!!.contentHash)

        store.release(store.get(OWNER, GAME)!!)
        assertNull(store.get(OWNER, GAME))
    }

    @Test
    fun `only a snapshot over the limit goes after 72 hours`() {
        store.keep(held(), keptAt)
        store.keep(held(game = 6L, states = listOf(largeState())), keptAt)

        store.removeExpired(keptAt + Duration.ofHours(71))
        assertNotNull(store.get(OWNER, 6L))

        store.removeExpired(keptAt + Duration.ofHours(72))
        assertNull(store.get(OWNER, 6L))

        store.removeExpired(keptAt + Duration.ofDays(365))
        assertNotNull(store.get(OWNER, GAME))
    }

    private fun largeState(): StatePart {
        val file = temp.newFile("large")
        RandomAccessFile(file, "rw").use { it.setLength(HeldSnapshotStore.LARGE_BYTES) }
        return StatePart("dolphin", "1", file, "large", null, false)
    }

    private fun bytesOf(unit: SnapshotUnit): ByteArray =
        Buffer().also { unit.bytes.requestBody(null).writeTo(it) }.readByteArray()

    private fun held(game: Long = GAME, hash: String = "save-hash", states: List<StatePart> = emptyList()) = HeldSnapshot(
        ownerUserId = OWNER,
        gameId = game,
        rommId = 70L,
        romPath = "game.zip",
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
