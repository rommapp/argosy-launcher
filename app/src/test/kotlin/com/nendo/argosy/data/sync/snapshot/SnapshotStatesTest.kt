package com.nendo.argosy.data.sync.snapshot

import com.nendo.argosy.data.emulator.EmulatorRegistry
import com.nendo.argosy.data.local.dao.GameDao
import com.nendo.argosy.data.local.entity.GameEntity
import com.nendo.argosy.data.local.entity.RomPathOwnerRow
import com.nendo.argosy.data.local.entity.StateCacheEntity
import com.nendo.argosy.data.local.entity.StateOwnershipEntity
import com.nendo.argosy.data.model.GameSource
import com.nendo.argosy.data.remote.romm.RomMApi
import com.nendo.argosy.data.remote.romm.RomMSnapshot
import com.nendo.argosy.data.remote.romm.RomMSnapshotState
import com.nendo.argosy.data.repository.StateCacheManager
import com.nendo.argosy.data.sync.LiveStateOwners
import com.nendo.argosy.data.sync.SaveVersionKeys
import com.nendo.argosy.data.sync.StateOwnershipTracker
import com.nendo.argosy.data.sync.VersionFile
import com.nendo.argosy.data.sync.fixtures.hasOtherCores
import com.nendo.argosy.data.sync.fixtures.live
import com.nendo.argosy.data.sync.fixtures.swapToRunningCore
import com.nendo.argosy.libretro.LibretroStateSlots
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import retrofit2.Response
import java.io.File
import java.io.IOException
import java.time.Instant

/**
 * Zelda was played on snes9x and is about to run on bsnes.
 */
class SnapshotStatesTest {

    @get:Rule
    val temp = TemporaryFolder()

    private val api = mockk<RomMApi>()
    private val gameDao = mockk<GameDao>()
    private val tracker = mockk<StateOwnershipTracker>(relaxed = true)
    private val stateCache = mockk<StateCacheManager>(relaxed = true)
    private val aside = mutableMapOf<String, String>()
    private var runningCore = "bsnes"
    private lateinit var dir: File
    private lateinit var states: SnapshotStates

    private val game = GameEntity(
        id = GAME, title = "Zelda", sortTitle = "zelda", platformId = 1L, platformSlug = "snes", rommId = 1L, igdbId = null,
        localPath = "/roms/snes/Zelda.sfc", source = GameSource.ROMM_SYNCED
    )

    @Before
    fun setUp() {
        dir = temp.newFolder("snes")
        coEvery { gameDao.getAllRomPathOwners() } returns emptyList()
        coEvery { tracker.recordOf(any(), any()) } returns null
        coEvery { stateCache.getStatesForCore(any(), any(), any(), any()) } returns emptyList()
        every { stateCache.copyLiveStateAside(any(), any()) } answers {
            aside[firstArg<File>().name] = firstArg<File>().readText()
            true
        }
        coEvery { api.downloadRaw(any()) } answers { Response.success("bsnes ${firstArg<String>()}".toResponseBody()) }
        states = SnapshotStates(
            coreResolver = mockk { coEvery { resolveCoreId(GAME, 1L, "snes") } answers { runningCore } },
            statePaths = mockk {
                coEvery { liveStateBaseDir(GAME) } returns dir
                every { liveStateFile(any(), any(), any()) } answers { File(dir, LibretroStateSlots.fileName(secondArg(), thirdArg())) }
            },
            archiver = mockk { every { calculateContentHash(any()) } answers { firstArg<File>().readText() } },
            tracker = tracker,
            owners = LiveStateOwners(gameDao, tracker) { stateCache },
            stateCache = { stateCache }
        )
    }

    @Test
    fun `a core change replaces the old core's states with the snapshot's for the new one`() = runTest {
        madeBy("snes9x", live("Zelda.state.auto", "old auto"), live("Zelda.state1", "old one"))
        live("Zelda II.state1", "sequel")
        assertTrue(states.hasOtherCores(game, BUILTIN))

        states.swapToRunningCore(game, BUILTIN, null, held(snapshot("bsnes" to "1", "snes9x" to "auto")))

        assertEquals(mapOf("Zelda.state1" to "bsnes states/1", "Zelda II.state1" to "sequel"), contents())
        assertEquals(mapOf("Zelda.state.auto" to "old auto", "Zelda.state1" to "old one"), aside)
    }

    @Test
    fun `states this device made for the new core since the snapshot win over it`() = runTest {
        madeBy("snes9x", live("Zelda.state1", "old one"))
        cached(id = 5, slot = -1, cachedAt = AFTER)
        cached(id = 6, slot = 1, cachedAt = BEFORE)

        states.swapToRunningCore(game, BUILTIN, null, held(snapshot("bsnes" to "1")))

        assertEquals(mapOf("Zelda.state1" to "bsnes states/1", "Zelda.state.auto" to "cached 5"), contents())
    }

    @Test
    fun `a snapshot the player chose is not topped up with newer states`() = runTest {
        madeBy("snes9x", live("Zelda.state1", "old one"))
        cached(id = 5, slot = -1, cachedAt = AFTER)

        states.swapToRunningCore(game, BUILTIN, null, held(snapshot("bsnes" to "1"), chose = true))

        assertEquals(mapOf("Zelda.state1" to "bsnes states/1"), contents())
    }

    @Test
    fun `without the server the device's own states for the new core are used`() = runTest {
        madeBy("snes9x", live("Zelda.state1", "old one"))
        cached(id = 6, slot = 1, cachedAt = BEFORE)

        states.swapToRunningCore(game, BUILTIN, null, null)
        assertEquals(mapOf("Zelda.state1" to "cached 6"), contents())

        coEvery { api.downloadRaw(any()) } throws IOException("reset")
        states.swapToRunningCore(game, BUILTIN, null, held(snapshot("bsnes" to "1")))
        assertEquals(mapOf("Zelda.state1" to "cached 6"), contents())
    }

    @Test
    fun `the old core's states are never sent as the new core's`() = runTest {
        madeBy("snes9x", live("Zelda.state.auto", "old auto"))
        live("Zelda.state2", "unknown core")

        assertEquals(mapOf("2" to "unknown core"), states.live(game, BUILTIN)!!.slots)
    }

    @Test
    fun `another game's state is not sent, replaced or removed`() = runTest {
        coEvery { gameDao.getAllRomPathOwners() } returns listOf(RomPathOwnerRow(2L, "/roms/snes/hacks/Zelda.sfc"))
        coEvery { gameDao.getById(2L) } returns game.copy(id = 2L)
        val theirs = live("Zelda.state1", "theirs")
        coEvery { tracker.recordOf(theirs.absolutePath, BUILTIN) } returns record("snes9x", gameId = 2L)
        madeBy("snes9x", live("Zelda.state2", "old two"))

        states.swapToRunningCore(game, BUILTIN, null, held(snapshot("bsnes" to "1", "bsnes" to "3")))

        assertEquals(mapOf("Zelda.state1" to "theirs", "Zelda.state3" to "bsnes states/3"), contents())
        assertFalse("1" in states.live(game, BUILTIN)!!.slots)
    }

    @Test
    fun `the same core has nothing to swap`() = runTest {
        madeBy("bsnes", live("Zelda.state1", "mine"))
        live("Zelda.state2", "before cores were recorded")

        assertFalse(states.hasOtherCores(game, BUILTIN))
    }

    @Test
    fun `undoing placed states brings back every one they replaced`() = runTest {
        live("Zelda.state1", "old one")
        live("Zelda.state2", "old two")
        val before = contents()
        val staged = states.stage(api, VersionFile.ofMain(game), snapshot("bsnes" to "1"), BUILTIN) as SnapshotStates.Stage.Ready

        assertTrue(states.commit(staged))
        assertEquals(mapOf("Zelda.state1" to "bsnes states/1"), contents())

        assertTrue(states.undo(staged))
        assertEquals(before, contents())
    }

    @Test
    fun `an N64 snapshot brings the web player's states and the ones under Argosy's own core id`() = runTest {
        runningCore = "mupen64plus_next_gles3"
        live("Zelda.state1", "old one")
        live("Zelda.state2", "hash 2")
        live("Zelda.state3", "not in the snapshot")

        val staged = states.stage(
            api, VersionFile.ofMain(game), snapshot("mupen64plus_next" to "1", "mupen64plus_next_gles3" to "2"), BUILTIN
        ) as SnapshotStates.Stage.Ready
        assertTrue(states.commit(staged))
        states.discard(staged)

        assertEquals(mapOf("Zelda.state1" to "bsnes states/1", "Zelda.state2" to "hash 2"), contents())
    }

    private fun live(name: String, content: String): File = File(dir, name).apply { writeText(content) }

    private fun madeBy(core: String, vararg files: File) = files.forEach { file ->
        coEvery { tracker.recordOf(file.absolutePath, BUILTIN) } returns record(core, GAME)
    }

    private fun record(core: String, gameId: Long) = StateOwnershipEntity(
        statePath = "", emulatorId = BUILTIN, ownerUserId = 1L, contentHash = null, updatedAt = Instant.EPOCH, gameId = gameId, coreId = core
    )

    private val cachedStates = mutableListOf<StateCacheEntity>()

    private fun cached(id: Long, slot: Int, cachedAt: Instant) {
        cachedStates += StateCacheEntity(
            id = id, gameId = GAME, platformSlug = "snes", emulatorId = BUILTIN, slotNumber = slot, cachedAt = cachedAt,
            stateSize = 1, cachePath = "cached", coreId = "bsnes"
        )
        coEvery { stateCache.getStatesForCore(SaveVersionKeys.mainOf(GAME), BUILTIN, null, "bsnes") } returns cachedStates.toList()
        coEvery { stateCache.restoreState(id, any()) } answers {
            File(secondArg<String>()).writeText("cached $id")
            true
        }
    }

    private fun held(snapshot: RomMSnapshot, chose: Boolean = false) = SnapshotStates.Held(api, snapshot, chose)

    private fun snapshot(vararg slots: Pair<String, String>) = RomMSnapshot(
        id = 42L,
        digest = "d",
        createdAt = "2026-12-20T00:00:00Z",
        states = slots.groupBy({ it.first }, { it.second }).mapValues { (_, keys) ->
            keys.associateWith { RomMSnapshotState(id = 1L, contentHash = "hash $it", downloadPath = "/states/$it") }
        }
    )

    private fun contents(): Map<String, String> = dir.listFiles().orEmpty().filter { it.isFile }.associate { it.name to it.readText() }

    private companion object {
        const val GAME = 1L
        const val BUILTIN = EmulatorRegistry.BUILTIN_ID
        val BEFORE: Instant = Instant.parse("2026-12-19T00:00:00Z")
        val AFTER: Instant = Instant.parse("2026-12-21T00:00:00Z")
    }
}
