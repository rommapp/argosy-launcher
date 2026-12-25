package com.nendo.argosy.domain.usecase.state

import com.nendo.argosy.data.emulator.EmulatorRegistry
import com.nendo.argosy.data.emulator.LiveStateFolders
import com.nendo.argosy.data.emulator.RetroArchPathResolver
import com.nendo.argosy.data.emulator.definitions.BundledDefinitionsRule
import com.nendo.argosy.data.local.dao.GameDao
import com.nendo.argosy.data.local.entity.GameEntity
import com.nendo.argosy.data.local.entity.RomPathOwnerRow
import com.nendo.argosy.data.local.entity.StateCacheEntity
import com.nendo.argosy.data.local.entity.StateOwnershipEntity
import com.nendo.argosy.data.model.GameSource
import com.nendo.argosy.data.repository.StateCacheManager
import com.nendo.argosy.data.sync.LiveStateOwners
import com.nendo.argosy.data.sync.SaveVersionKeys
import com.nendo.argosy.data.sync.StateClaim
import com.nendo.argosy.data.sync.StateOwnershipTracker
import com.nendo.argosy.data.sync.fixtures.mainVersionFiles
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.time.Instant

/**
 * RetroArch keeps every game's states in one folder here. Making room for one game's states never
 * touches a file that may be another's.
 */
class RestoreCachedStatesClearTest {

    @get:Rule
    val temp = TemporaryFolder()

    @get:Rule
    val definitions = BundledDefinitionsRule()

    private val gameDao = mockk<GameDao>()
    private val manager = mockk<StateCacheManager>(relaxed = true)
    private val tracker = mockk<StateOwnershipTracker>(relaxed = true)
    private val paths = mockk<RetroArchPathResolver>()
    private val cached = mutableListOf<StateCacheEntity>()
    private lateinit var live: File
    private lateinit var cache: File
    private lateinit var aside: File
    private lateinit var useCase: RestoreCachedStatesUseCase

    private val game = GameEntity(
        id = GAME,
        platformId = 6L,
        platformSlug = "gb",
        title = "Tetris",
        sortTitle = "tetris",
        localPath = "/roms/gb/Tetris.gb",
        rommId = 1L,
        igdbId = null,
        source = GameSource.ROMM_SYNCED
    )

    @Before
    fun setUp() {
        live = temp.newFolder("live")
        cache = temp.newFolder("cache")
        aside = temp.newFolder("aside")
        coEvery { gameDao.getById(GAME) } returns game
        library()
        coEvery { paths.resolveStateDirectories(any()) } returns listOf(live.absolutePath)
        coEvery { tracker.claim(any(), any()) } returns StateClaim.Mine
        coEvery { tracker.recordOf(any(), any()) } returns null
        coEvery { manager.getStatesForCore(SaveVersionKeys.mainOf(GAME), RETROARCH, null, CORE) } answers { cached.toList() }
        every { manager.getCacheFile(any()) } answers { File(cache, firstArg<StateCacheEntity>().cachePath) }
        coEvery { manager.runningCore(GAME, RETROARCH) } returns CORE
        coEvery { manager.calculateLiveStateHash(any()) } answers { File(firstArg<String>()).takeIf { it.isFile }?.readText() }
        coEvery { manager.hasSameContent(any(), any()) } answers {
            File(cache, firstArg<StateCacheEntity>().cachePath).readText() == secondArg<File>().readText()
        }
        every { manager.displaceLiveState(any(), RETROARCH) } answers {
            val file = firstArg<File>()
            file.copyTo(File(aside, file.name))
            file.delete()
        }
        useCase = RestoreCachedStatesUseCase(
            stateCacheManager = manager,
            versionFiles = mainVersionFiles(gameDao),
            emulatorDetector = mockk { every { getByPackage(PACKAGE) } returns EmulatorRegistry.getById(RETROARCH) },
            coreVersionExtractor = mockk(),
            liveStateFolders = LiveStateFolders(mockk { coEvery { getByEmulator(any()) } returns null }, paths, mockk()),
            stateOwnershipTracker = tracker,
            liveStateOwners = LiveStateOwners(gameDao, tracker) { manager },
            stateSerialResolver = mockk { coEvery { serialsFor(any(), any()) } returns emptySet() },
            fileAccessLayer = mockk(relaxed = true)
        )
    }

    @Test
    fun `the folder ends up with exactly the channel's states, under the names the emulator reads`() = runTest {
        live("Tetris.state", "old zero")
        live("Tetris.state5", "gone from the channel")
        cached(slot = 0, "Tetris [2026-12-18_03-38-32].autosave.state0", "new zero")
        cached(slot = -1, "Tetris [2026-12-18_03-38-32].autosave.state.auto", "auto")

        restore()

        assertEquals(mapOf("Tetris.state" to "new zero", "Tetris.state.auto" to "auto"), contents(live))
        assertEquals(mapOf("Tetris.state" to "old zero", "Tetris.state5" to "gone from the channel"), contents(aside))
    }

    @Test
    fun `a core with nothing in the channel starts with no states`() = runTest {
        live("Tetris.state1", "other core")

        restore()

        assertEquals(emptyMap<String, String>(), contents(live))
        assertEquals(mapOf("Tetris.state1" to "other core"), contents(aside))
    }

    @Test
    fun `games with a longer or shorter name keep their states`() = runTest {
        live("Tetris 2.state1", "sequel")
        live("Super Tetris.state1", "super")
        live("Tetris.srm", "a save")
        cached(slot = 1, "Tetris.state1", "mine")

        restore()

        assertEquals(
            mapOf("Tetris 2.state1" to "sequel", "Super Tetris.state1" to "super", "Tetris.srm" to "a save", "Tetris.state1" to "mine"),
            contents(live)
        )
    }

    @Test
    fun `a state recorded as another game's stays and is not written over`() = runTest {
        library(RomPathOwnerRow(NES_GAME, "/roms/nes/Tetris.nes"))
        val nes = live("Tetris.state1", "nes")
        live("Tetris.state2", "gb")
        recordedAs(nes, NES_GAME, "nes")
        recordedAs(File(live, "Tetris.state2"), GAME, "gb")
        cached(slot = 1, "Tetris.state1", "mine one")
        cached(slot = 2, "Tetris.state2", "mine two")

        restore()

        assertEquals(mapOf("Tetris.state1" to "nes", "Tetris.state2" to "mine two"), contents(live))
        assertEquals(mapOf("Tetris.state2" to "gb"), contents(aside))
    }

    @Test
    fun `a state recorded as another version's makes room for this one's, and is moved aside first`() = runTest {
        recordedAs(live("Tetris.state1", "french"), GAME, "french", romFileId = 62L)
        cached(slot = 1, "Tetris.state1", "mine")

        restore()

        assertEquals(mapOf("Tetris.state1" to "mine"), contents(live))
        assertEquals(mapOf("Tetris.state1" to "french"), contents(aside))
    }

    @Test
    fun `an unrecorded state stays when another game has the same file name`() = runTest {
        library(RomPathOwnerRow(NES_GAME, "/roms/nes/Tetris.nes"))
        live("Tetris.state1", "whose")
        cached(slot = 1, "Tetris.state1", "mine")

        restore()

        assertEquals(mapOf("Tetris.state1" to "whose"), contents(live))
        assertEquals(emptyMap<String, String>(), contents(aside))
    }

    @Test
    fun `another account's state stays when it can't be archived`() = runTest {
        live("Tetris.state1", "theirs")
        cached(slot = 1, "Tetris.state1", "mine")
        coEvery { tracker.claim(any(), any()) } returns StateClaim.Foreign(9L)
        coEvery { manager.cacheState(any(), any(), any(), any(), any(), any(), any(), any(), any(), 9L) } returns null

        restore()

        assertEquals(mapOf("Tetris.state1" to "theirs"), contents(live))
    }

    @Test
    fun `a state that is already right is left as it is`() = runTest {
        live("Tetris.state1", "same").setLastModified(1_000_000)
        cached(slot = 1, "Tetris.state1", "same")

        restore()

        assertEquals(1_000_000, File(live, "Tetris.state1").lastModified())
        assertTrue(contents(aside).isEmpty())
        coVerify(exactly = 0) { tracker.clear(any(), any()) }
    }

    @Test
    fun `an auto state taken off the device stays off at launch, and comes back on a channel switch`() = runTest {
        val target = File(live, "Tetris.state.auto")
        cached(slot = -1, "Tetris.state.auto", "auto")
        recordedAs(target, GAME, "auto")

        useCase(SaveVersionKeys.mainOf(GAME), null, PACKAGE, CORE, keepsRemovedAutoState = true)
        assertFalse(target.exists())

        restore()
        assertEquals("auto", target.readText())
    }

    @Test
    fun `a placed state keeps the time it was made`() = runTest {
        cached(slot = 1, "Tetris.state1", "mine")

        restore()

        assertEquals(CACHED_AT.toEpochMilli(), File(live, "Tetris.state1").lastModified())
    }

    @Test
    fun `states are moved aside and placed off the caller's thread`() = runTest {
        val caller = Thread.currentThread()
        val movedOn = mutableListOf<Thread>()
        val placedOn = mutableListOf<Thread>()
        every { manager.displaceLiveState(any(), RETROARCH) } answers {
            movedOn.add(Thread.currentThread())
            firstArg<File>().delete()
        }
        coEvery { manager.calculateLiveStateHash(any()) } answers {
            placedOn.add(Thread.currentThread())
            "hash"
        }
        live("Tetris.state1", "old")
        cached(slot = 1, "Tetris.state1", "mine")

        restore()

        assertTrue(movedOn.isNotEmpty())
        assertTrue(placedOn.isNotEmpty())
        assertFalse(caller in movedOn + placedOn)
    }

    @Test
    fun `placing that can't be cancelled still finishes after its caller is`() = runTest {
        val reached = CompletableDeferred<Unit>()
        val release = CompletableDeferred<Unit>()
        live("Tetris.state1", "old")
        cached(slot = 1, "Tetris.state1", "mine")
        coEvery { manager.getStatesForCore(any(), any(), any(), any()) } coAnswers {
            reached.complete(Unit)
            release.await()
            cached.toList()
        }

        val placing = launch { withContext(NonCancellable) { restore() } }
        reached.await()
        placing.cancel()
        release.complete(Unit)
        placing.join()

        assertEquals(mapOf("Tetris.state1" to "mine"), contents(live))
    }

    private suspend fun restore() = useCase(SaveVersionKeys.mainOf(GAME), null, PACKAGE, CORE)

    private fun live(name: String, content: String): File = File(live, name).apply { writeText(content) }

    private fun cached(slot: Int, name: String, content: String) {
        File(cache, name).writeText(content)
        cached += StateCacheEntity(
            id = cached.size + 1L,
            gameId = GAME,
            platformSlug = "gb",
            emulatorId = RETROARCH,
            slotNumber = slot,
            channelName = "autosave",
            cachedAt = CACHED_AT,
            stateSize = content.length.toLong(),
            cachePath = name,
            coreId = CORE
        )
    }

    private fun library(vararg others: RomPathOwnerRow) {
        coEvery { gameDao.getAllRomPathOwners() } returns listOf(RomPathOwnerRow(GAME, "/roms/gb/Tetris.gb")) + others
    }

    private fun recordedAs(file: File, gameId: Long, content: String, romFileId: Long = 0L) {
        coEvery { tracker.recordOf(file.absolutePath, RETROARCH) } returns StateOwnershipEntity(
            statePath = file.absolutePath,
            emulatorId = RETROARCH,
            ownerUserId = 1L,
            contentHash = content,
            updatedAt = Instant.EPOCH,
            gameId = gameId,
            romFileId = romFileId
        )
    }

    private fun contents(dir: File): Map<String, String> =
        dir.listFiles().orEmpty().associate { it.name to it.readText() }

    private companion object {
        const val GAME = 1L
        const val NES_GAME = 2L
        const val RETROARCH = "retroarch"
        const val PACKAGE = "com.retroarch"
        const val CORE = "gambatte"
        val CACHED_AT: Instant = Instant.ofEpochSecond(1_700_000_000)
    }
}
