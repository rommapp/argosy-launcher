package com.nendo.argosy.domain.usecase.state

import com.nendo.argosy.data.emulator.EmulatorDetector
import com.nendo.argosy.data.emulator.EmulatorRegistry
import com.nendo.argosy.data.emulator.EmulatorResolver
import com.nendo.argosy.data.emulator.InstalledEmulator
import com.nendo.argosy.data.emulator.StateSerialResolver
import com.nendo.argosy.data.emulator.definitions.BundledDefinitionsRule
import com.nendo.argosy.data.local.dao.EmulatorConfigDao
import com.nendo.argosy.data.local.dao.GameDao
import com.nendo.argosy.data.local.entity.EmulatorConfigEntity
import com.nendo.argosy.data.local.entity.GameEntity
import com.nendo.argosy.data.local.entity.StateCacheEntity
import com.nendo.argosy.data.local.entity.StateOwnershipEntity
import com.nendo.argosy.data.preferences.AccountSwitchMarkerStore
import com.nendo.argosy.data.preferences.SyncPreferences
import com.nendo.argosy.data.preferences.SyncPreferencesRepository
import com.nendo.argosy.data.repository.DiscoveredState
import com.nendo.argosy.data.repository.StateCacheManager
import com.nendo.argosy.data.sync.SaveVersion
import com.nendo.argosy.data.sync.SaveVersionKeys
import com.nendo.argosy.data.sync.StateClaim
import com.nendo.argosy.data.sync.StateOwnershipTracker
import com.nendo.argosy.data.sync.VersionFile
import com.nendo.argosy.data.sync.fixtures.adoptOffSessionStates
import com.nendo.argosy.data.sync.fixtures.invoke
import com.nendo.argosy.data.sync.fixtures.mainVersionFiles
import com.nendo.argosy.data.sync.snapshot.SnapshotSyncRouter
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import java.io.File
import java.time.Instant

/**
 * With Secure Saves off, states written outside a session are adopted, except a slot whose file is
 * byte-identical to the cached state for that slot: that file is one Argosy put there, and adopting
 * it would upload a second server copy of the same state. With Secure Saves on, a file no newer than
 * the cached state for that slot isn't adopted either.
 */
class SyncStatesOnSessionEndUseCaseTest {

    @get:Rule
    val definitions = BundledDefinitionsRule()

    private val stateCacheManager = mockk<StateCacheManager>(relaxed = true)
    private val gameDao = mockk<GameDao>()
    private val emulatorDetector = mockk<EmulatorDetector>(relaxed = true) {
        every { getByPackage(any()) } answers {
            com.nendo.argosy.data.emulator.EmulatorRegistry.getByPackage(firstArg())
        }
    }
    private val emulatorConfigDao = mockk<EmulatorConfigDao>(relaxed = true)
    private val preferencesRepository = mockk<SyncPreferencesRepository>()
    private val ownershipTracker = mockk<StateOwnershipTracker>()
    private val accountSwitchMarkerStore = mockk<AccountSwitchMarkerStore>()
    private val serialResolver = mockk<StateSerialResolver>()
    private val fileAccessLayer = mockk<com.nendo.argosy.data.storage.FileAccessLayer>(relaxed = true)
    private val snapshotRouter = mockk<SnapshotSyncRouter>()
    private val preferences = MutableStateFlow(SyncPreferences(secureSaves = false))

    private val game = mockk<GameEntity> {
        every { id } returns GAME_ID
        every { platformId } returns PLATFORM_ID
        every { localPath } returns "/roms/game.sfc"
        every { platformSlug } returns "snes"
        every { rommId } returns null
        every { mainRomFileId } returns 0L
    }
    private val mainFile = VersionFile(MAIN, game, variantFileId = null)
    private val file = File("slot1.state1")
    private val existing = StateCacheEntity(
        id = 11L,
        gameId = GAME_ID,
        platformSlug = "snes",
        emulatorId = EmulatorRegistry.BUILTIN_ID,
        slotNumber = 1,
        cachedAt = Instant.ofEpochSecond(1_000),
        stateSize = 1,
        cachePath = "cached"
    )

    private lateinit var useCase: SyncStatesOnSessionEndUseCase

    @Before
    fun setUp() {
        coEvery { gameDao.getById(GAME_ID) } returns game
        every { preferencesRepository.preferences } returns preferences
        coEvery { emulatorConfigDao.getByGameId(any()) } returns null
        coEvery { emulatorConfigDao.getDefaultForPlatform(any()) } returns null
        every { emulatorDetector.installedEmulators } returns MutableStateFlow(emptyList())
        every { emulatorDetector.getPreferredEmulator(any(), any()) } returns null
        coEvery { ownershipTracker.claim(any(), any()) } returns StateClaim.Mine
        coEvery { ownershipTracker.recordOf(any(), any()) } returns null
        coEvery { stateCacheManager.calculateLiveStateHash(any()) } returns LIVE_HASH
        coEvery { accountSwitchMarkerStore.isSwitching() } returns false
        coEvery {
            stateCacheManager.discoverStatesForGame(any(), any(), any(), any(), any())
        } returns listOf(DiscoveredState(file, slotNumber = 1, lastModified = Instant.ofEpochSecond(2_000)))
        coEvery { serialResolver.serialsFor(any(), any()) } returns emptySet()
        coEvery { stateCacheManager.getStateBySlot(MAIN, any(), 1, any(), any()) } returns existing
        coEvery {
            stateCacheManager.cacheState(any(), any(), any(), any(), any(), any(), any(), any(), any(), any())
        } returns 42L

        useCase = SyncStatesOnSessionEndUseCase(
            stateCacheManager = stateCacheManager,
            gameDao = gameDao,
            activeSaveRepository = mockk(relaxed = true),
            coreVersionExtractor = mockk(relaxed = true),
            syncPreferencesRepository = preferencesRepository,
            stateOwnershipTracker = ownershipTracker,
            emulatorResolver = EmulatorResolver(
                emulatorDetector = emulatorDetector,
                emulatorConfigDao = emulatorConfigDao,
                builtinPreferences = mockk { every { isBuiltinLibretroEnabled() } returns flowOf(true) },
                libretroCoreMgr = mockk(relaxed = true),
                installedAppResolver = mockk(relaxed = true) { every { isAppInstalled(any()) } returns false }
            ),
            accountSwitchMarkerStore = accountSwitchMarkerStore,
            stateSerialResolver = serialResolver,
            fileAccessLayer = fileAccessLayer,
            versionFiles = mainVersionFiles(gameDao),
            snapshotRouter = dagger.Lazy { snapshotRouter }
        )
    }

    private fun aStateWaitsToUpload(emulatorId: String) {
        preferences.value = SyncPreferences(secureSaves = false, saveSyncEnabled = true)
        every { game.rommId } returns ROMM_ID
        coEvery { stateCacheManager.getByGameAndEmulator(MAIN, emulatorId) } returns listOf(
            existing.copy(emulatorId = emulatorId, syncStatus = StateCacheEntity.STATUS_PENDING_UPLOAD)
        )
        coEvery { stateCacheManager.queueStateForUpload(any(), any(), any(), any()) } returns true
        coEvery { snapshotRouter.placesStates(any(), any()) } returns false
    }

    @Test
    fun `states a snapshot carries are cached but never uploaded a second time on their own`() = runTest {
        aStateWaitsToUpload(EmulatorRegistry.BUILTIN_ID)
        coEvery { snapshotRouter.placesStates(MAIN, EmulatorRegistry.BUILTIN_ID) } returns true

        assertEquals(StateSyncResult.Cached(1, 0), useCase(GAME_ID, EmulatorRegistry.BUILTIN_PACKAGE))

        coVerify(exactly = 0) { stateCacheManager.queueStateForUpload(any(), any(), any(), any()) }
        coVerify(exactly = 0) { stateCacheManager.processPendingStateUploads() }
    }

    @Test
    fun `without snapshots the built-in player's states still upload`() = runTest {
        aStateWaitsToUpload(EmulatorRegistry.BUILTIN_ID)

        assertEquals(StateSyncResult.Cached(1, 1), useCase(GAME_ID, EmulatorRegistry.BUILTIN_PACKAGE))

        coVerify { stateCacheManager.queueStateForUpload(existing.id, GAME_ID, ROMM_ID, EmulatorRegistry.BUILTIN_ID) }
    }

    @Test
    fun `RetroArch states still upload on a snapshot server`() = runTest {
        aStateWaitsToUpload("retroarch")
        coEvery { snapshotRouter.placesStates(MAIN, EmulatorRegistry.BUILTIN_ID) } returns true

        assertEquals(StateSyncResult.Cached(1, 1), useCase(GAME_ID, EmulatorRegistry.getById("retroarch")!!.packageName))

        coVerify { stateCacheManager.queueStateForUpload(existing.id, GAME_ID, ROMM_ID, "retroarch") }
    }

    @Test
    fun `session end files states under the emulator that ran, not the configured one`() = runTest {
        val retroarch = EmulatorRegistry.getById("retroarch")!!
        coEvery { emulatorConfigDao.getByGameId(GAME_ID) } returns EmulatorConfigEntity(
            platformId = PLATFORM_ID,
            gameId = GAME_ID,
            packageName = EmulatorRegistry.BUILTIN_PACKAGE,
            displayName = null,
            coreName = null
        )

        useCase(GAME_ID, retroarch.packageName, queueUploads = false)

        coVerify {
            stateCacheManager.discoverStatesForGame(mainFile, "retroarch", any(), retroarch.packageName, any())
        }
    }

    @Test
    fun `a RetroArch fork session files states under the retroarch family id`() = runTest {
        val forkPackage = "com.retroarch.aarch64.nightly"

        useCase(GAME_ID, forkPackage, queueUploads = false)

        coVerify {
            stateCacheManager.discoverStatesForGame(mainFile, "retroarch", any(), forkPackage, any())
        }
    }

    @Test
    fun `a session with no recorded package files states under the emulator the launch resolves`() = runTest {
        val retroarch = EmulatorRegistry.getById("retroarch")!!
        val installed = InstalledEmulator(def = retroarch, versionName = "1.0", versionCode = 1L)
        every { emulatorDetector.installedEmulators } returns MutableStateFlow(listOf(installed))
        every { emulatorDetector.getPreferredEmulator("snes", any()) } returns installed

        useCase(GAME_ID, "", queueUploads = false)

        coVerify {
            stateCacheManager.discoverStatesForGame(mainFile, "retroarch", any(), retroarch.packageName, any())
        }
    }

    @Test
    fun `off-session state matching the cached slot is not adopted`() = runTest {
        coEvery { stateCacheManager.hasSameContent(existing, file) } returns true

        useCase.adoptOffSessionStates(GAME_ID, EmulatorRegistry.BUILTIN_PACKAGE, queueUploads = false)

        coVerify(exactly = 0) {
            stateCacheManager.cacheState(any(), any(), any(), any(), any(), any(), any(), any(), any(), any())
        }
    }

    @Test
    fun `off-session state that differs from the cached slot is adopted`() = runTest {
        coEvery { stateCacheManager.hasSameContent(existing, file) } returns false

        val result = useCase.adoptOffSessionStates(GAME_ID, EmulatorRegistry.BUILTIN_PACKAGE, queueUploads = false)

        assertEquals(StateSyncResult.Cached(1, 0), result)
        coVerify { stateCacheManager.markForUpload(42L) }
    }

    @Test
    fun `an off-session state older than the server copy uploads as its own state`() = runTest {
        coEvery { stateCacheManager.hasSameContent(any(), any()) } returns false
        coEvery { stateCacheManager.getStateBySlot(MAIN, any(), 1, any(), any()) } returns existing.copy(
            rommSaveId = 99L,
            serverUpdatedAt = Instant.ofEpochSecond(3_000)
        )

        useCase.adoptOffSessionStates(GAME_ID, EmulatorRegistry.BUILTIN_PACKAGE, queueUploads = false)

        coVerify { stateCacheManager.clearServerLink(existing.id) }
    }

    @Test
    fun `an off-session state newer than the server copy keeps its server link`() = runTest {
        coEvery { stateCacheManager.hasSameContent(any(), any()) } returns false
        coEvery { stateCacheManager.getStateBySlot(MAIN, any(), 1, any(), any()) } returns existing.copy(
            rommSaveId = 99L,
            serverUpdatedAt = Instant.ofEpochSecond(1_500)
        )

        useCase.adoptOffSessionStates(GAME_ID, EmulatorRegistry.BUILTIN_PACKAGE, queueUploads = false)

        coVerify(exactly = 0) { stateCacheManager.clearServerLink(any()) }
    }

    @Test
    fun `a slot no newer than its cache is not hashed`() = runTest {
        coEvery {
            stateCacheManager.discoverStatesForGame(any(), any(), any(), any(), any())
        } returns listOf(DiscoveredState(file, slotNumber = 1, lastModified = Instant.ofEpochSecond(500)))

        useCase.adoptOffSessionStates(GAME_ID, EmulatorRegistry.BUILTIN_PACKAGE, queueUploads = false)

        coVerify(exactly = 0) { stateCacheManager.hasSameContent(any(), any()) }
    }

    @Test
    fun `nothing is adopted during an account switch`() = runTest {
        coEvery { accountSwitchMarkerStore.isSwitching() } returns true

        val result = useCase.adoptOffSessionStates(GAME_ID, EmulatorRegistry.BUILTIN_PACKAGE, queueUploads = false)

        assertEquals(StateSyncResult.NotConfigured, result)
        coVerify(exactly = 0) {
            stateCacheManager.discoverStatesForGame(any(), any(), any(), any(), any())
        }
    }

    private fun writtenOutsideAt(epochSecond: Long) {
        preferences.value = SyncPreferences(secureSaves = true)
        recorded(contentHash = "before", coreId = "snes9x")
        coEvery {
            stateCacheManager.discoverStatesForGame(any(), any(), any(), any(), any())
        } returns listOf(DiscoveredState(file, slotNumber = 1, lastModified = Instant.ofEpochSecond(epochSecond)))
        coEvery { stateCacheManager.hasSameContent(any(), any()) } returns false
    }

    @Test
    fun `with Secure Saves on a newer state made outside Argosy is kept`() = runTest {
        writtenOutsideAt(2_000)

        assertEquals(StateSyncResult.Cached(1, 0), launchMain())
        coVerify { stateCacheManager.markForUpload(42L) }
    }

    @Test
    fun `with Secure Saves on an older or equally old state does not replace the one Argosy holds`() = runTest {
        for (writtenAt in listOf(500L, 1_000L)) {
            writtenOutsideAt(writtenAt)
            assertEquals(StateSyncResult.Cached(0, 0), launchMain())
        }
    }

    @Test
    fun `with Secure Saves on a changed state is kept when Argosy's own copy is gone`() = runTest {
        writtenOutsideAt(500)
        coEvery { stateCacheManager.getStateBySlot(MAIN, any(), 1, any(), any()) } returns null

        assertEquals(StateSyncResult.Cached(1, 0), launchMain())
    }

    @Test
    fun `with Secure Saves on another version's newer state goes into its own history, an older one is set aside`() = runTest {
        every { stateCacheManager.copyLiveStateAside(any(), any()) } returns true
        coEvery { stateCacheManager.hasStatesForGame(MAIN) } returns true
        coEvery { stateCacheManager.getStateBySlot(FRENCH, any(), 1, any(), any()) } returns existing

        writtenOutsideAt(500)
        recorded(contentHash = "before", coreId = "snes9x", romFileId = FRENCH.romFileId)
        launchMain()
        cachedFor(FRENCH, times = 0)
        io.mockk.verify(exactly = 1) { stateCacheManager.copyLiveStateAside(any(), any()) }

        writtenOutsideAt(2_000)
        recorded(contentHash = "before", coreId = "snes9x", romFileId = FRENCH.romFileId)
        launchMain()
        cachedFor(FRENCH, times = 1)
        cachedFor(MAIN, times = 0)
    }

    @Test
    fun `with Secure Saves on a state in a slot Argosy never held is kept`() = runTest {
        preferences.value = SyncPreferences(secureSaves = true)
        coEvery { stateCacheManager.getStateBySlot(MAIN, any(), 1, any(), any()) } returns null

        val result = useCase.adoptOffSessionStates(GAME_ID, EmulatorRegistry.BUILTIN_PACKAGE, queueUploads = false)

        assertEquals(StateSyncResult.Cached(1, 0), result)
    }

    @Test
    fun `a state the player wrote but no session end cached is kept, under the core that made it`() = runTest {
        preferences.value = SyncPreferences(secureSaves = true)
        recorded(contentHash = null, coreId = "bsnes")

        useCase.adoptOffSessionStates(GAME_ID, EmulatorRegistry.BUILTIN_PACKAGE, queueUploads = false)

        coVerify {
            stateCacheManager.cacheState(any(), any(), any(), any(), any(), "bsnes", any(), any(), any(), any())
        }
    }

    @Test
    fun `a core changed in settings while the game was open does not relabel its states`() = runTest {
        recorded(contentHash = null, coreId = "bsnes")

        useCase(GAME_ID, EmulatorRegistry.BUILTIN_PACKAGE, queueUploads = false)

        coVerify {
            stateCacheManager.cacheState(any(), any(), any(), any(), any(), "bsnes", any(), any(), any(), any())
        }
    }

    @Test
    fun `bytes Argosy already cached are not adopted again, even when their cached copy was deleted`() = runTest {
        recorded(contentHash = LIVE_HASH, coreId = "snes9x")
        coEvery { stateCacheManager.getStateBySlot(MAIN, any(), 1, any(), any()) } returns null

        val result = useCase.adoptOffSessionStates(GAME_ID, EmulatorRegistry.BUILTIN_PACKAGE, queueUploads = false)

        assertEquals(StateSyncResult.Cached(0, 0), result)
    }

    @Test
    fun `another game's recorded state is never cached as this game's`() = runTest {
        recorded(contentHash = LIVE_HASH, coreId = "snes9x", gameId = 77L)

        val result = useCase(GAME_ID, EmulatorRegistry.BUILTIN_PACKAGE, queueUploads = false)

        assertEquals(StateSyncResult.Cached(0, 0), result)
    }

    private suspend fun launchMain() = useCase.adoptOffSessionStates(GAME_ID, EmulatorRegistry.BUILTIN_PACKAGE, queueUploads = false)

    private fun cachedFor(version: SaveVersion, times: Int) = coVerify(exactly = times) {
        stateCacheManager.cacheState(version, any(), any(), any(), any(), any(), any(), any(), any(), any())
    }

    @Test
    fun `another version's known state stays that version's when the launching one has its own`() = runTest {
        recorded(contentHash = LIVE_HASH, coreId = "snes9x", romFileId = FRENCH.romFileId)
        coEvery { stateCacheManager.hasStatesForGame(MAIN) } returns true

        assertEquals(StateSyncResult.Cached(0, 0), launchMain())
        cachedFor(MAIN, times = 0)
        cachedFor(FRENCH, times = 0)
    }

    @Test
    fun `another version's changed state is kept in its own history first`() = runTest {
        recorded(contentHash = "before", coreId = "snes9x", romFileId = FRENCH.romFileId)
        coEvery { stateCacheManager.hasStatesForGame(MAIN) } returns true

        assertEquals(StateSyncResult.Cached(0, 0), launchMain())
        cachedFor(FRENCH, times = 1)
        cachedFor(MAIN, times = 0)
    }

    @Test
    fun `a version with no states takes over the ones on the device, after the other version's copy`() = runTest {
        recorded(contentHash = "before", coreId = "snes9x", romFileId = FRENCH.romFileId)
        coEvery { stateCacheManager.hasStatesForGame(MAIN) } returns false
        coEvery { stateCacheManager.getStateBySlot(MAIN, any(), 1, any(), any()) } returns null

        assertEquals(StateSyncResult.Cached(1, 0), launchMain())
        io.mockk.coVerifyOrder {
            stateCacheManager.cacheState(FRENCH, any(), any(), any(), any(), any(), any(), any(), any(), any())
            stateCacheManager.cacheState(MAIN, any(), any(), any(), any(), any(), any(), any(), any(), any())
        }
    }

    @Test
    fun `an older state of another version is set aside off the caller's thread`() = runTest {
        val caller = Thread.currentThread()
        val copiedOn = mutableListOf<Thread>()
        every { stateCacheManager.copyLiveStateAside(any(), any()) } answers {
            copiedOn.add(Thread.currentThread())
            true
        }
        coEvery { stateCacheManager.hasStatesForGame(MAIN) } returns true
        coEvery { stateCacheManager.getStateBySlot(FRENCH, any(), 1, any(), any()) } returns existing
        writtenOutsideAt(500)
        recorded(contentHash = "before", coreId = "snes9x", romFileId = FRENCH.romFileId)

        launchMain()

        assertEquals(1, copiedOn.size)
        org.junit.Assert.assertNotEquals(caller, copiedOn.single())
    }

    @Test
    fun `another version's state that cannot be kept stops the launch from clearing any`() = runTest {
        recorded(contentHash = "before", coreId = "snes9x", romFileId = FRENCH.romFileId)
        coEvery {
            stateCacheManager.cacheState(FRENCH, any(), any(), any(), any(), any(), any(), any(), any(), any())
        } returns null

        assertEquals(StateSyncResult.NotConfigured, launchMain())
        cachedFor(MAIN, times = 0)
    }

    @Test
    fun `a session end takes a shared state only once the session wrote it`() = runTest {
        coEvery { stateCacheManager.getStateBySlot(MAIN, any(), 1, any(), any()) } returns null
        recorded(contentHash = LIVE_HASH, coreId = "snes9x", romFileId = FRENCH.romFileId)
        assertEquals(StateSyncResult.Cached(0, 0), useCase(GAME_ID, EmulatorRegistry.BUILTIN_PACKAGE, queueUploads = false))

        recorded(contentHash = "before", coreId = "snes9x", romFileId = FRENCH.romFileId)
        assertEquals(StateSyncResult.Cached(1, 0), useCase(GAME_ID, EmulatorRegistry.BUILTIN_PACKAGE, queueUploads = false))
        cachedFor(MAIN, times = 1)
        cachedFor(FRENCH, times = 0)
    }

    private fun recorded(contentHash: String?, coreId: String, gameId: Long = GAME_ID, romFileId: Long = 0L) {
        coEvery { ownershipTracker.recordOf(any(), any()) } returns StateOwnershipEntity(
            statePath = file.absolutePath,
            emulatorId = EmulatorRegistry.BUILTIN_ID,
            ownerUserId = 1L,
            contentHash = contentHash,
            updatedAt = Instant.EPOCH,
            gameId = gameId,
            slotNumber = 1,
            coreId = coreId,
            romFileId = romFileId
        )
    }

    @Test
    fun `the game's trusted serials reach the repair and the discovery`() = runTest {
        coEvery { serialResolver.serialsFor(mainFile, any()) } returns setOf("SLUS-00001")

        useCase(GAME_ID, EmulatorRegistry.BUILTIN_PACKAGE, queueUploads = false)

        coVerify { stateCacheManager.detachForeignSerialStates(MAIN, setOf("SLUS-00001")) }
        coVerify {
            stateCacheManager.discoverStatesForGame(mainFile, any(), setOf("SLUS-00001"), any(), any())
        }
    }

    @Test
    fun `the slot is compared with the cached row the session's core writes`() = runTest {
        val lookedUpCore = io.mockk.slot<String?>()
        val cachedCore = io.mockk.slot<String?>()
        coEvery { stateCacheManager.getStateBySlot(MAIN, any(), 1, any(), captureNullable(lookedUpCore)) } returns null
        coEvery {
            stateCacheManager.cacheState(any(), any(), any(), any(), any(), captureNullable(cachedCore), any(), any(), any(), any())
        } returns 42L

        useCase(GAME_ID, EmulatorRegistry.BUILTIN_PACKAGE, queueUploads = false)

        assertEquals(cachedCore.captured, lookedUpCore.captured)
    }

    @Test
    fun `discovered state files are opened for reading before they are cached`() = runTest {
        useCase(GAME_ID, EmulatorRegistry.BUILTIN_PACKAGE, queueUploads = false)

        io.mockk.coVerifyOrder {
            fileAccessLayer.prepareFolderAccess(*anyVararg())
            stateCacheManager.cacheState(any(), any(), any(), any(), any(), any(), any(), any(), any(), any())
        }
    }

    @Test
    fun `session end still caches a newer slot without comparing content`() = runTest {
        useCase(GAME_ID, EmulatorRegistry.BUILTIN_PACKAGE, queueUploads = false)

        coVerify(exactly = 0) { stateCacheManager.hasSameContent(any(), any()) }
        coVerify { stateCacheManager.markForUpload(42L) }
    }

    private companion object {
        const val GAME_ID = 5L
        val MAIN = SaveVersionKeys.mainOf(GAME_ID)
        val FRENCH = SaveVersion(GAME_ID, 62L)
        const val ROMM_ID = 60L
        const val PLATFORM_ID = 9L
        const val LIVE_HASH = "live"
    }
}
