package com.nendo.argosy.domain.usecase.save

import com.nendo.argosy.data.emulator.CustomEmulatorOverlays
import com.nendo.argosy.data.emulator.EmulatorDef
import com.nendo.argosy.data.emulator.EmulatorDetector
import com.nendo.argosy.data.emulator.EmulatorRegistry
import com.nendo.argosy.data.emulator.EmulatorResolver
import com.nendo.argosy.data.emulator.InstalledEmulator
import com.nendo.argosy.data.emulator.SavePathRegistry
import com.nendo.argosy.data.emulator.SessionEmulator
import com.nendo.argosy.data.emulator.definitions.BundledEmulatorDefinitions
import com.nendo.argosy.data.local.dao.EmulatorConfigDao
import com.nendo.argosy.data.local.dao.GameDao
import com.nendo.argosy.data.local.entity.EmulatorConfigEntity
import com.nendo.argosy.data.local.entity.GameEntity
import com.nendo.argosy.data.model.GameSource
import com.nendo.argosy.data.preferences.SyncPreferences
import com.nendo.argosy.data.preferences.SyncPreferencesRepository
import com.nendo.argosy.data.remote.romm.RomMRepository
import com.nendo.argosy.data.repository.SaveSyncRepository
import com.nendo.argosy.data.repository.SaveSyncResult
import com.nendo.argosy.data.storage.FileAccessLayer
import com.nendo.argosy.data.sync.SaveVersion
import com.nendo.argosy.data.sync.VersionFile
import com.nendo.argosy.data.sync.fixtures.createOrUpdateSyncEntity
import com.nendo.argosy.data.sync.fixtures.invoke
import com.nendo.argosy.data.sync.fixtures.isUnchangedServerPlacement
import com.nendo.argosy.data.sync.fixtures.mainVersionFiles
import com.nendo.argosy.data.sync.fixtures.markUploadPending
import com.nendo.argosy.data.sync.fixtures.queueUpload
import com.nendo.argosy.data.sync.fixtures.syncStatesOnly
import com.nendo.argosy.data.sync.fixtures.uploadSave
import com.nendo.argosy.data.sync.fixtures.uploadStates
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkObject
import io.mockk.unmockkObject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class SyncSaveOnSessionEndUseCaseTest {

    private val saveSyncRepository = mockk<SaveSyncRepository>(relaxed = true)
    private val gameDao = mockk<GameDao>(relaxed = true)
    private val emulatorDetector = mockk<EmulatorDetector>(relaxed = true) {
        every { getByPackage(any()) } answers {
            com.nendo.argosy.data.emulator.EmulatorRegistry.getByPackage(firstArg())
        }
    }
    private val emulatorConfigDao = mockk<EmulatorConfigDao>(relaxed = true)
    private val preferencesRepository = mockk<SyncPreferencesRepository>(relaxed = true)
    private val romMRepository = mockk<RomMRepository>(relaxed = true)
    private val fileAccessLayer = mockk<FileAccessLayer>(relaxed = true)
    private val saveCacheManager = mockk<com.nendo.argosy.data.repository.SaveCacheManager>(relaxed = true)

    private val duckstation by lazy { EmulatorRegistry.getById("duckstation")!! }
    private val retroarch = EmulatorRegistry.getById("retroarch")!!

    private val game = GameEntity(
        id = GAME_ID,
        title = "Ape Escape",
        sortTitle = "ape escape",
        platformId = PLATFORM_ID,
        platformSlug = "psx",
        rommId = 100L,
        igdbId = null,
        localPath = "/roms/psx/ape.chd",
        source = GameSource.ROMM_SYNCED
    )

    private val useCase = SyncSaveOnSessionEndUseCase(
        saveSyncRepository = saveSyncRepository,
        gameDao = gameDao,
        activeSaveRepository = mockk(relaxed = true),
        emulatorResolver = EmulatorResolver(
            emulatorDetector = emulatorDetector,
            emulatorConfigDao = emulatorConfigDao,
            builtinPreferences = mockk(relaxed = true) { every { isBuiltinLibretroEnabled() } returns flowOf(true) },
            libretroCoreMgr = mockk(relaxed = true),
            installedAppResolver = mockk(relaxed = true) { every { isAppInstalled(any()) } returns false }
        ),
        syncPreferencesRepository = preferencesRepository,
        romMRepository = romMRepository,
        fileAccessLayer = fileAccessLayer,
        saveCacheManager = saveCacheManager,
        versionFiles = mainVersionFiles(gameDao)
    )

    @Before
    fun setUp() {
        BundledEmulatorDefinitions.publish()
        every { preferencesRepository.preferences } returns MutableStateFlow(SyncPreferences(saveSyncEnabled = true))
        coEvery { gameDao.getById(GAME_ID) } returns game
        coEvery { romMRepository.isConnected() } returns true
        coEvery { emulatorConfigDao.getByGameId(GAME_ID) } returns EmulatorConfigEntity(
            platformId = PLATFORM_ID,
            gameId = GAME_ID,
            packageName = duckstation.packageName,
            displayName = duckstation.displayName,
            coreName = null
        )
        coEvery { emulatorConfigDao.getDefaultForPlatform(any()) } returns null
        every { emulatorDetector.installedEmulators } returns MutableStateFlow(
            listOf(installed(duckstation), installed(retroarch))
        )
        coEvery {
            saveSyncRepository.discoverSavePath(any(), any(), any(), any())
        } returns null
        coEvery { saveSyncRepository.uploadStates(any(), any(), any(), any()) } returns null
    }

    @After
    fun tearDown() {
        CustomEmulatorOverlays.clear()
    }

    @Test
    fun `session end looks up saves under the emulator that actually ran`() = runTest {
        val result = useCase(GAME_ID, retroarch.packageName)

        assertEquals(SyncSaveOnSessionEndUseCase.Result.NoSaveFound, result)
        coVerify(exactly = 1) {
            saveSyncRepository.discoverSavePath(
                file = VersionFile.ofMain(game),
                emulatorId = "retroarch",
                coreName = any(),
                emulatorPackage = retroarch.packageName
            )
        }
        coVerify(exactly = 0) {
            saveSyncRepository.discoverSavePath(any(), "duckstation", any(), any())
        }
    }

    @Test
    fun `session end falls back to the launch resolver when the session recorded no package`() = runTest {
        useCase(GAME_ID, "")

        coVerify(exactly = 1) {
            saveSyncRepository.discoverSavePath(any(), "duckstation", any(), any())
        }
    }

    @Test
    fun `a save only the file access layer can reach is still uploaded`() = runTest {
        val restricted = "/storage/emulated/0/Android/data/com.github.stenzek.duckstation/files/memcards/ape.mcd"
        coEvery {
            saveSyncRepository.discoverSavePath(any(), any(), any(), any())
        } returns restricted
        every { fileAccessLayer.exists(restricted) } returns true
        every { fileAccessLayer.isDirectory(restricted) } returns false
        every { fileAccessLayer.lastModified(restricted) } returns 1_000L
        coEvery { saveSyncRepository.uploadSave(GAME_ID, any(), any(), any(), any(), any()) } returns
            SaveSyncResult.Success(rommSaveId = 5L)

        val result = useCase(GAME_ID, duckstation.packageName)

        assertEquals(SyncSaveOnSessionEndUseCase.Result.Uploaded(rommSaveId = 5L), result)
    }

    @Test
    fun `a save still byte-identical to the server save placed before launch is not uploaded`() = runTest {
        val save = givenReadableSave()
        coEvery { saveCacheManager.isUnchangedServerPlacement(GAME_ID, "duckstation", any(), save) } returns true

        val result = useCase(GAME_ID, duckstation.packageName)

        assertEquals(SyncSaveOnSessionEndUseCase.Result.NoChange, result)
        coVerify(exactly = 0) { saveSyncRepository.uploadSave(any(), any(), any(), any(), any(), any()) }
        coVerify(exactly = 0) { saveSyncRepository.queueUpload(any(), any(), any(), any()) }
    }

    private val french = SaveVersion(GAME_ID, 62L)

    private fun useCaseWith(version: SaveVersion) = SyncSaveOnSessionEndUseCase(
        saveSyncRepository = saveSyncRepository,
        gameDao = gameDao,
        activeSaveRepository = mockk(relaxed = true),
        emulatorResolver = mockk { coEvery { resolveSessionEmulator(any(), any(), any(), any()) } returns SessionEmulator("com.retroarch", "retroarch") },
        syncPreferencesRepository = preferencesRepository,
        romMRepository = romMRepository,
        fileAccessLayer = fileAccessLayer,
        saveCacheManager = saveCacheManager,
        versionFiles = mockk {
            coEvery { resolve(version) } returns VersionFile(version, game.copy(localPath = "/roms/psx/ape (France).chd"), variantFileId = 40L)
        }
    )

    @Test
    fun `another version's save uploads for that version`() = runTest {
        givenReadableSave()
        coEvery { saveCacheManager.isUnchangedServerPlacement(any(), any(), any(), any()) } returns false
        coEvery { saveSyncRepository.uploadSave(french, any(), any(), any(), any(), any()) } returns SaveSyncResult.Success(rommSaveId = 6L)

        val result = useCaseWith(french)(french, "com.retroarch", channelName = "autosave")

        assertEquals(SyncSaveOnSessionEndUseCase.Result.Uploaded(rommSaveId = 6L), result)
        coVerify(exactly = 1) { saveSyncRepository.markUploadPending(french, "retroarch", "autosave") }
        coVerify(exactly = 0) { saveSyncRepository.uploadSave(GAME_ID, any(), any(), any(), any(), any()) }
    }

    @Test
    fun `a version an older server has no place for ends quietly`() = runTest {
        givenReadableSave()
        coEvery { saveCacheManager.isUnchangedServerPlacement(any(), any(), any(), any()) } returns false
        coEvery { saveSyncRepository.uploadSave(french, any(), any(), any(), any(), any()) } returns SaveSyncResult.KeptOnDevice

        assertEquals(SyncSaveOnSessionEndUseCase.Result.NotConfigured, useCaseWith(french)(french, "com.retroarch"))
        coVerify(exactly = 0) { saveSyncRepository.queueUpload(any(), any(), any(), any()) }
    }

    @Test
    fun `a version RomM has no file for keeps its save here and queues nothing, offline too`() = runTest {
        val localOnly = SaveVersion(GAME_ID, -40L)
        givenReadableSave()
        coEvery { romMRepository.isConnected() } returns false
        coEvery { saveSyncRepository.uploadSave(localOnly, any(), any(), any(), any(), any()) } returns SaveSyncResult.KeptOnDevice

        assertEquals(SyncSaveOnSessionEndUseCase.Result.NotConfigured, useCaseWith(localOnly)(localOnly, "com.retroarch"))

        coVerify(exactly = 1) { saveSyncRepository.uploadSave(localOnly, "retroarch", any(), any(), any(), any()) }
        coVerify(exactly = 0) { saveSyncRepository.queueUpload(any(), any(), any(), any()) }
        coVerify(exactly = 0) { saveSyncRepository.createOrUpdateSyncEntity(any(), any(), any(), any(), any(), any()) }
        coVerify(exactly = 0) { romMRepository.checkConnection() }
    }

    @Test
    fun `an unchanged save still sends the session's states`() = runTest {
        val save = givenReadableSave()
        coEvery { saveCacheManager.isUnchangedServerPlacement(GAME_ID, "duckstation", any(), save) } returns true

        useCase(GAME_ID, duckstation.packageName)

        coVerify(exactly = 1) { saveSyncRepository.uploadStates(GAME_ID, "duckstation", any(), false) }
    }

    @Test
    fun `states of a game with no save go to the channel it plays on`() = runTest {
        coEvery { saveSyncRepository.uploadStates(GAME_ID, "duckstation", "speedrun", false) } returns SaveSyncResult.Success()

        val result = useCase.syncStatesOnly(GAME_ID, duckstation.packageName, channelName = "speedrun")

        assertEquals(SyncSaveOnSessionEndUseCase.Result.Uploaded(), result)
    }

    @Test
    fun `states are left alone with save sync off`() = runTest {
        every { preferencesRepository.preferences } returns MutableStateFlow(SyncPreferences(saveSyncEnabled = false))

        assertEquals(
            SyncSaveOnSessionEndUseCase.Result.NotConfigured,
            useCase.syncStatesOnly(GAME_ID, duckstation.packageName)
        )
        coVerify(exactly = 0) { saveSyncRepository.uploadStates(any(), any(), any(), any()) }
    }

    @Test
    fun `offline at session end queues the upload`() = runTest {
        val save = givenReadableSave()
        coEvery { romMRepository.isConnected() } returns false

        val result = useCase(GAME_ID, duckstation.packageName)

        assertEquals(SyncSaveOnSessionEndUseCase.Result.Queued, result)
        coVerify(exactly = 1) { romMRepository.checkConnection() }
        coVerify(exactly = 1) { saveSyncRepository.queueUpload(GAME_ID, "duckstation", save, any()) }
        coVerify(exactly = 0) { saveSyncRepository.uploadSave(any(), any(), any(), any(), any(), any()) }
    }

    @Test
    fun `a changed save is recorded as waiting to upload before the upload starts`() = runTest {
        givenReadableSave()
        coEvery { saveSyncRepository.uploadSave(GAME_ID, any(), any(), any(), any(), any()) } returns SaveSyncResult.NotConfigured

        useCase(GAME_ID, duckstation.packageName, channelName = "speedrun")

        io.mockk.coVerifyOrder {
            saveSyncRepository.createOrUpdateSyncEntity(GAME_ID, any(), "duckstation", any(), any(), "speedrun")
            saveSyncRepository.markUploadPending(GAME_ID, "duckstation", "speedrun")
            saveSyncRepository.uploadSave(GAME_ID, "duckstation", "speedrun", any(), any(), any())
        }
    }

    @Test
    fun `a failed upload while connected queues it`() = runTest {
        val save = givenReadableSave()
        coEvery { saveSyncRepository.uploadSave(GAME_ID, any(), any(), any(), any(), any()) } returns
            SaveSyncResult.Error("server refused")

        val result = useCase(GAME_ID, duckstation.packageName)

        assertEquals(SyncSaveOnSessionEndUseCase.Result.Queued, result)
        coVerify(exactly = 1) { saveSyncRepository.uploadSave(GAME_ID, "duckstation", any(), any(), any(), any()) }
        coVerify(exactly = 1) { saveSyncRepository.queueUpload(GAME_ID, "duckstation", save, any()) }
    }

    @Test
    fun `a steam game, which never carries a rom id, skips save sync at session end`() = runTest {
        coEvery { gameDao.getById(GAME_ID) } returns game.copy(
            platformSlug = "steam",
            rommId = null,
            localPath = null,
            steamAppId = 400L,
            source = GameSource.STEAM
        )

        val result = useCase(GAME_ID, "app.gamenative")

        assertEquals(SyncSaveOnSessionEndUseCase.Result.NotConfigured, result)
        coVerify(exactly = 0) { saveSyncRepository.uploadSave(any(), any(), any(), any(), any(), any()) }
        coVerify(exactly = 0) { saveSyncRepository.queueUpload(any(), any(), any(), any()) }
    }

    @Test
    fun `canSync answers for the emulator that actually ran`() = runTest {
        mockkObject(SavePathRegistry)
        try {
            every { SavePathRegistry.canSyncWithSettings("retroarch", true, any()) } returns true
            every { SavePathRegistry.canSyncWithSettings("duckstation", true, any()) } returns false

            assertTrue(useCase.canSync(GAME_ID, retroarch.packageName))
        } finally {
            unmockkObject(SavePathRegistry)
        }
    }

    private fun givenReadableSave(): String {
        val save = "/saves/duckstation/memcards/test-game.mcd"
        coEvery {
            saveSyncRepository.discoverSavePath(any(), any(), any(), any())
        } returns save
        every { fileAccessLayer.exists(save) } returns true
        every { fileAccessLayer.isDirectory(save) } returns false
        every { fileAccessLayer.lastModified(save) } returns 1_000L
        return save
    }

    private fun installed(def: EmulatorDef) =
        InstalledEmulator(def = def, versionName = "1.0", versionCode = 1L)

    private companion object {
        const val GAME_ID = 1L
        const val PLATFORM_ID = 10L
    }
}
