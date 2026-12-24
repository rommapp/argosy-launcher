package com.nendo.argosy.domain.usecase.state

import com.nendo.argosy.data.emulator.ArchiveRomNaming
import com.nendo.argosy.data.emulator.CustomEmulatorOverlays
import com.nendo.argosy.data.emulator.EmulatorDetector
import com.nendo.argosy.data.emulator.EmulatorRegistry
import com.nendo.argosy.data.emulator.LibretroStatePathResolver
import com.nendo.argosy.data.emulator.LiveStateFolders
import com.nendo.argosy.data.emulator.definitions.BundledEmulatorDefinitions
import com.nendo.argosy.libretro.LibretroStateSlots
import com.nendo.argosy.data.local.dao.GameDao
import com.nendo.argosy.data.local.entity.GameEntity
import com.nendo.argosy.data.local.entity.StateCacheEntity
import com.nendo.argosy.data.repository.StateCacheManager
import com.nendo.argosy.data.sync.LiveStateOwners
import com.nendo.argosy.data.sync.SaveVersionKeys
import com.nendo.argosy.data.sync.StateClaim
import com.nendo.argosy.data.sync.StateOwnershipTracker
import com.nendo.argosy.data.sync.fixtures.mainVersionFiles
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class RestoreCachedStatesKeptInPlaceTest {

    @get:Rule
    val temp = TemporaryFolder()

    @Before
    fun setUp() {
        BundledEmulatorDefinitions.publish()
    }

    @After
    fun tearDown() {
        CustomEmulatorOverlays.clear()
    }

    @Test
    fun `a live state that could not be moved aside is never overwritten by the restore`() = runTest {
        val liveDir = temp.newFolder("live")
        val romFile = File("/roms/snes/Game.sfc")
        val stateName = LibretroStateSlots.fileName(ArchiveRomNaming.liveBaseName(romFile, "snes", false), 1)
        val live = File(liveDir, stateName).apply { writeText("live progress") }
        val cached = File(temp.newFolder("cache"), stateName).apply { writeText("older cache") }

        val game = mockk<GameEntity>(relaxed = true) {
            every { id } returns 1L
            every { localPath } returns romFile.absolutePath
            every { platformSlug } returns "snes"
        }
        val state = state(EmulatorRegistry.BUILTIN_ID, slot = 1)
        val gameDao = mockk<GameDao> {
            coEvery { getById(1L) } returns game
            coEvery { getAllRomPathOwners() } returns emptyList()
        }
        val detector = mockk<EmulatorDetector> {
            every { getByPackage(EmulatorRegistry.BUILTIN_PACKAGE) } returns EmulatorRegistry.getById(EmulatorRegistry.BUILTIN_ID)
        }
        val stateCacheManager = mockk<StateCacheManager>(relaxed = true) {
            coEvery { getStatesForCore(SaveVersionKeys.mainOf(1L), EmulatorRegistry.BUILTIN_ID, null, "snes9x") } returns listOf(state)
            every { getCacheFile(state) } returns cached
            every { displaceLiveState(any(), any()) } returns false
        }
        val tracker = mockk<StateOwnershipTracker>(relaxed = true) {
            coEvery { claim(any(), any()) } returns StateClaim.Mine
            coEvery { recordOf(any(), any()) } returns null
        }
        val pathResolver = mockk<LibretroStatePathResolver> {
            coEvery { liveStateBaseDir(1L) } returns liveDir
        }

        val useCase = RestoreCachedStatesUseCase(
            stateCacheManager = stateCacheManager,
            versionFiles = mainVersionFiles(gameDao),
            emulatorDetector = detector,
            coreVersionExtractor = mockk(relaxed = true),
            liveStateFolders = LiveStateFolders(mockk { coEvery { getByEmulator(any()) } returns null }, mockk(), pathResolver),
            stateOwnershipTracker = tracker,
            liveStateOwners = LiveStateOwners(gameDao, tracker) { stateCacheManager },
            stateSerialResolver = mockk { coEvery { serialsFor(any(), any()) } returns emptySet() },
            fileAccessLayer = mockk(relaxed = true)
        )

        useCase(version = SaveVersionKeys.mainOf(1L), channelName = null, emulatorPackage = EmulatorRegistry.BUILTIN_PACKAGE, coreId = "snes9x")

        assertEquals("live progress", live.readText())
    }

    @Test
    fun `restore never displaces or writes another game's duckstation state`() = runTest {
        val liveDir = temp.newFolder("savestates")
        val cacheDir = temp.newFolder("duck-cache")
        val ownLive = File(liveDir, "SLUS-00001_1.sav").apply { writeText("own live") }
        val foreignLive = File(liveDir, "SCUS-94163_1.sav").apply { writeText("other game") }
        val ownCached = File(cacheDir, "SLUS-00001_1.sav").apply { writeText("own cached") }
        val foreignCached = File(cacheDir, "SCUS-94163_2.sav").apply { writeText("stale foreign copy") }
        val duckstation = EmulatorRegistry.getById("duckstation")!!

        val game = mockk<GameEntity>(relaxed = true) {
            every { id } returns 1L
            every { localPath } returns "/roms/psx/Game (USA).chd"
            every { platformSlug } returns "psx"
        }
        val ownState = state("duckstation", slot = 1)
        val foreignState = state("duckstation", slot = 2)
        val stateCacheManager = mockk<StateCacheManager>(relaxed = true) {
            coEvery { getStatesForCore(SaveVersionKeys.mainOf(1L), "duckstation", null, "duckstation") } returns listOf(ownState, foreignState)
            every { getCacheFile(ownState) } returns ownCached
            every { getCacheFile(foreignState) } returns foreignCached
            every { displaceLiveState(any(), any()) } returns true
        }
        val saveConfigDao = mockk<com.nendo.argosy.data.local.dao.EmulatorSaveConfigDao> {
            coEvery { getByEmulator("duckstation") } returns com.nendo.argosy.data.local.entity.EmulatorSaveConfigEntity(
                emulatorId = "duckstation",
                savePathPattern = "",
                isAutoDetected = false,
                statePathPattern = liveDir.absolutePath,
                isUserStateOverride = true
            )
        }

        val useCase = RestoreCachedStatesUseCase(
            stateCacheManager = stateCacheManager,
            versionFiles = mainVersionFiles(mockk { coEvery { getById(1L) } returns game }),
            emulatorDetector = mockk { every { getByPackage(duckstation.packageName) } returns duckstation },
            coreVersionExtractor = mockk { coEvery { getCoreIdForEmulator("duckstation", game) } returns "duckstation" },
            liveStateFolders = LiveStateFolders(saveConfigDao, mockk(), mockk()),
            stateOwnershipTracker = mockk(relaxed = true) {
                coEvery { claim(any(), any()) } returns StateClaim.Mine
                coEvery { recordOf(any(), any()) } returns null
            },
            liveStateOwners = mockk(),
            stateSerialResolver = mockk { coEvery { serialsFor(match { it.isMain }, "duckstation") } returns setOf("SLUS-00001") },
            fileAccessLayer = mockk(relaxed = true)
        )

        useCase(version = SaveVersionKeys.mainOf(1L), channelName = null, emulatorPackage = duckstation.packageName)

        io.mockk.verify(exactly = 1) { stateCacheManager.displaceLiveState(ownLive, "duckstation") }
        io.mockk.verify(exactly = 0) { stateCacheManager.displaceLiveState(foreignLive, any()) }
        io.mockk.coVerify { stateCacheManager.detachForeignSerialStates(SaveVersionKeys.mainOf(1L), setOf("SLUS-00001")) }
        assertEquals("other game", foreignLive.readText())
        assertEquals("own cached", ownLive.readText())
        assertEquals(false, File(liveDir, "SCUS-94163_2.sav").exists())
        assertEquals(false, File(liveDir, "SLUS-00001_2.sav").exists())
    }

    private fun state(emulatorId: String, slot: Int) = StateCacheEntity(
        id = slot.toLong(),
        gameId = 1L,
        platformSlug = "any",
        emulatorId = emulatorId,
        slotNumber = slot,
        cachedAt = java.time.Instant.EPOCH,
        stateSize = 1,
        cachePath = "cached"
    )
}
