package com.nendo.argosy.data.repository

import com.nendo.argosy.data.emulator.CustomEmulatorOverlays
import com.nendo.argosy.data.emulator.EmulatorResolver
import com.nendo.argosy.data.emulator.definitions.BundledEmulatorDefinitions
import com.nendo.argosy.data.local.dao.GameDao
import com.nendo.argosy.data.local.dao.PendingSyncQueueDao
import com.nendo.argosy.data.local.dao.SaveCacheDao
import com.nendo.argosy.data.local.dao.SaveSyncDao
import com.nendo.argosy.data.local.entity.GameEntity
import com.nendo.argosy.data.local.entity.PendingSyncQueueEntity
import com.nendo.argosy.data.local.entity.SaveSyncEntity
import com.nendo.argosy.data.local.entity.SyncType
import com.nendo.argosy.data.local.entity.SyncPriority
import com.nendo.argosy.data.model.GameSource
import com.nendo.argosy.data.preferences.SyncPreferences
import com.nendo.argosy.data.preferences.SyncPreferencesRepository
import com.nendo.argosy.data.remote.romm.RomMSave
import com.nendo.argosy.data.sync.SaveClaim
import com.nendo.argosy.data.sync.SaveLookup
import com.nendo.argosy.data.sync.SaveOwnershipTracker
import com.nendo.argosy.data.sync.SavePathResolver
import com.nendo.argosy.data.sync.SyncQueueManager
import com.nendo.argosy.data.sync.VersionFile
import com.nendo.argosy.data.sync.fixtures.calculateLocalSaveHash
import com.nendo.argosy.data.sync.fixtures.checkSavesForGame
import com.nendo.argosy.data.sync.fixtures.downloadSave
import com.nendo.argosy.data.sync.fixtures.downloadToCache
import com.nendo.argosy.data.sync.fixtures.getActiveChannel
import com.nendo.argosy.data.sync.fixtures.getActiveRow
import com.nendo.argosy.data.sync.fixtures.mainVersionFiles
import com.nendo.argosy.data.sync.fixtures.markUploadPending
import com.nendo.argosy.data.sync.fixtures.probeLocalSave
import com.nendo.argosy.data.sync.fixtures.refreshCacheFromSystem
import com.nendo.argosy.data.sync.fixtures.saveWithin
import com.nendo.argosy.data.sync.fixtures.syncSavesForNewDownload
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import java.io.File
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class SaveSyncOrchestratorTest {

    private lateinit var saveSyncDao: SaveSyncDao
    private lateinit var pendingSyncQueueDao: PendingSyncQueueDao
    private lateinit var gameDao: GameDao
    private lateinit var emulatorResolver: EmulatorResolver
    private lateinit var savePathResolver: SavePathResolver
    private lateinit var syncPreferencesRepository: SyncPreferencesRepository
    private lateinit var syncQueueManager: SyncQueueManager
    private lateinit var mockApiClient: SaveSyncApiClient
    private lateinit var apiClient: dagger.Lazy<SaveSyncApiClient>
    private lateinit var saveCacheDao: SaveCacheDao
    private lateinit var saveCacheManager: SaveCacheManager
    private lateinit var saveOwnershipTracker: SaveOwnershipTracker
    private lateinit var activeSaveRepository: ActiveSaveRepository
    private lateinit var orchestrator: SaveSyncOrchestrator
    private val fileAccessLayer = mockk<com.nendo.argosy.data.storage.FileAccessLayer>(relaxed = true)
    private val saveHandlerRegistry =
        mockk<com.nendo.argosy.data.sync.platform.PlatformSaveHandlerRegistry>(relaxed = true)

    private val testGame = GameEntity(
        id = 1L,
        title = "Pokemon Violet",
        sortTitle = "pokemon violet",
        platformId = 2L,
        platformSlug = "switch",
        rommId = 200L,
        igdbId = null,
        localPath = "/storage/roms/switch/Pokemon Violet.nsp",
        source = GameSource.ROMM_SYNCED
    )

    @After
    fun tearDown() {
        CustomEmulatorOverlays.clear()
    }

    @Before
    fun setup() {
        BundledEmulatorDefinitions.publish()
        saveSyncDao = mockk(relaxed = true)
        pendingSyncQueueDao = mockk(relaxed = true)
        gameDao = mockk(relaxed = true)
        emulatorResolver = mockk(relaxed = true)
        savePathResolver = mockk(relaxed = true)
        syncPreferencesRepository = mockk(relaxed = true)
        syncQueueManager = SyncQueueManager()
        mockApiClient = mockk(relaxed = true)
        apiClient = dagger.Lazy { mockApiClient }
        saveCacheDao = mockk(relaxed = true)
        saveCacheManager = mockk(relaxed = true)
        saveOwnershipTracker = mockk(relaxed = true)
        coEvery { saveOwnershipTracker.otherGameAt(any(), any(), any()) } returns null
        coEvery { saveOwnershipTracker.otherVersionAt(any(), any(), any()) } returns null
        activeSaveRepository = mockk(relaxed = true)
        coEvery { activeSaveRepository.getActiveRow(any()) } returns null
        coEvery {
            savePathResolver.discoverSavePathChecked(any(), any(), any(), any())
        } returns SaveLookup.Absent

        val prefs = SyncPreferences(saveSyncEnabled = true)
        every { syncPreferencesRepository.preferences } returns MutableStateFlow(prefs)

        coEvery { gameDao.getById(1L) } returns testGame

        orchestrator = SaveSyncOrchestrator(
            saveSyncDao = saveSyncDao,
            saveCacheDao = saveCacheDao,
            saveCacheManager = dagger.Lazy { saveCacheManager },
            activeSaveRepository = activeSaveRepository,
            serverSaveGate = ServerSaveGate(activeSaveRepository, saveSyncDao, syncPreferencesRepository),
            pendingSyncQueueDao = pendingSyncQueueDao,
            gameDao = gameDao,
            versionFiles = mainVersionFiles(gameDao),
            emulatorResolver = emulatorResolver,
            savePathResolver = savePathResolver,
            syncPreferencesRepository = syncPreferencesRepository,
            syncQueueManager = syncQueueManager,
            apiClient = apiClient,
            payloadCodec = com.nendo.argosy.data.sync.SyncPayloadCodec(com.squareup.moshi.Moshi.Builder().build()),
            saveHandlerRegistry = saveHandlerRegistry,
            saveAccessNotices = com.nendo.argosy.data.sync.SaveAccessNotices(),
            saveOwnershipTracker = saveOwnershipTracker,
            accountSwitchMarkerStore = mockk(relaxed = true),
            fileAccessLayer = fileAccessLayer,
            gameArtDao = mockk(relaxed = true),
            diskJudge = ActiveSaveDiskJudge(saveCacheDao, saveSyncDao, saveOwnershipTracker, gameDao),
            liveSavePath = com.nendo.argosy.data.sync.LiveSavePath(emulatorResolver, gameDao),
            sharedSaves = com.nendo.argosy.data.sync.fixtures.noSharedSaves(),
            missedSaves = mockk(relaxed = true)
        )
    }

    @Test
    fun `a changed save is marked waiting to upload only on a snapshot server`() = runTest {
        coEvery { syncPreferencesRepository.getRommUserId() } returns 3L
        every { saveHandlerRegistry.sigil.unitsEnabled() } returns false
        orchestrator.markUploadPending(1L, "eden", null)
        coVerify(exactly = 0) { saveSyncDao.markUploadPending(any(), any(), any(), any(), any()) }

        every { saveHandlerRegistry.sigil.unitsEnabled() } returns true
        orchestrator.markUploadPending(1L, "eden", null)
        coVerify(exactly = 1) { saveSyncDao.markUploadPending(1L, 0L, "eden", "autosave", 3L) }
    }

    @Test
    fun `refreshCacheFromSystem finishes the cache write when its caller is cancelled`() = runTest {
        val saveFile = File.createTempFile("refresh", ".srm").apply {
            writeText("save")
            deleteOnExit()
        }
        coEvery {
            savePathResolver.discoverSavePathChecked(any(), any(), any(), any())
        } returns SaveLookup.Found(saveFile.path)
        coEvery { saveOwnershipTracker.claim(any(), any()) } returns SaveClaim.Unowned
        coEvery { saveCacheDao.getMostRecent(any(), any(), any()) } returns null
        coEvery { saveCacheDao.getMostRecentInChannel(any(), any(), any(), any()) } returns null
        val writeStarted = CompletableDeferred<Unit>()
        var writeFinished = false
        coEvery {
            saveCacheManager.cacheCurrentSave(any(), any(), any(), any(), any(), any(), any(), any(), any(), any(), any(), any())
        } coAnswers {
            writeStarted.complete(Unit)
            delay(50)
            writeFinished = true
            SaveCacheManager.CacheResult.Created(0L)
        }

        val refresh = launch(Dispatchers.IO) {
            orchestrator.refreshCacheFromSystem(1L, "retroarch", null, null)
        }
        writeStarted.await()
        refresh.cancelAndJoin()

        assertTrue(writeFinished)
    }

    private fun gamesSharingFolder(firstKey: String, secondKey: String): List<GameEntity> {
        val folder = kotlin.io.path.createTempDirectory("shared_saves").toFile().apply { deleteOnExit() }
        val games = listOf(testGame, testGame.copy(id = 2L, title = "Heart and Soul"))
        val saves = games.zip(listOf(firstKey, secondKey))
        coEvery {
            savePathResolver.discoverSavePathChecked(any(), any(), any(), any())
        } returns SaveLookup.Found(folder.path)
        saves.forEach { (game, key) ->
            val save = com.nendo.argosy.data.sync.platform.SaveWithinRoot(key, listOf(File(folder, key)))
            coEvery { saveHandlerRegistry.sigil.saveWithin(game.id, "pokedaisy", folder.path) } returns save
            every { savePathResolver.newestWriteTime(save) } returns 2_000L
        }
        coEvery { saveOwnershipTracker.claim(any(), any()) } returns SaveClaim.Unowned
        coEvery { saveCacheDao.getMostRecent(any(), any(), any()) } returns null
        coEvery { saveCacheDao.getMostRecentInChannel(any(), any(), any(), any()) } returns null
        coEvery {
            saveCacheManager.cacheCurrentSave(any(), any(), any(), any(), any(), any(), any(), any(), any(), any(), any(), any(), any())
        } returns SaveCacheManager.CacheResult.Created(0L)
        return games
    }

    @Test
    fun `every game in a shared save folder is read in one pass`() = runTest {
        val pass = mutableSetOf<String>()
        val outcomes = gamesSharingFolder("violet.sav", "heart and soul.sav")
            .map { orchestrator.refreshCacheFromSystem(it, "pokedaisy", null, 3L, pass) }

        assertEquals(List(2) { SaveSyncOrchestrator.RefreshOutcome.Dirtied }, outcomes)
    }

    @Test
    fun `two library games that write the same save in a folder are read once a pass`() = runTest {
        val pass = mutableSetOf<String>()
        val outcomes = gamesSharingFolder("violet.sav", "violet.sav")
            .map { orchestrator.refreshCacheFromSystem(it, "pokedaisy", null, 3L, pass) }

        assertEquals(
            listOf(SaveSyncOrchestrator.RefreshOutcome.Dirtied, SaveSyncOrchestrator.RefreshOutcome.Unchanged),
            outcomes
        )
    }

    @Test
    fun `a save in a shared folder is cached again only when it was written since and is a new version`() = runTest {
        val game = gamesSharingFolder("violet.sav", "heart and soul.sav").first()
        val latest = mockk<com.nendo.argosy.data.local.entity.SaveCacheEntity>(relaxed = true)
        coEvery { saveCacheDao.getMostRecentInChannel(any(), any(), any(), any()) } returns latest
        coEvery { saveSyncDao.getByGameEmulatorAndChannel(any(), any(), any(), any(), any()) } returns null
        coEvery { saveCacheDao.getAllByGameChannelAndHash(any(), any(), any(), any(), any()) } returns emptyList()
        coEvery { saveCacheDao.getLatestByGameChannelAndIdentity(any(), any(), any(), any(), any()) } returns null
        coEvery { saveHandlerRegistry.sigil.collectHashes(any(), any(), any()) } returns
            com.nendo.argosy.data.sync.platform.SigilCollect.Found(null, 1L, "violet.sav", "new", "new-identity")
        suspend fun refresh() = orchestrator.refreshCacheFromSystem(game, "pokedaisy", null, 3L)

        every { latest.cachedAt } returns java.time.Instant.ofEpochMilli(1_000L)
        assertEquals(SaveSyncOrchestrator.RefreshOutcome.Dirtied, refresh())

        coEvery { saveCacheDao.getAllByGameChannelAndHash(any(), any(), any(), any(), "new") } returns listOf(latest)
        assertEquals(SaveSyncOrchestrator.RefreshOutcome.Unchanged, refresh())

        coEvery { saveCacheDao.getAllByGameChannelAndHash(any(), any(), any(), any(), "new") } returns emptyList()
        every { latest.cachedAt } returns java.time.Instant.ofEpochMilli(3_000L)
        assertEquals(SaveSyncOrchestrator.RefreshOutcome.Unchanged, refresh())

        every { savePathResolver.newestWriteTime(any()) } returns null
        assertEquals(SaveSyncOrchestrator.RefreshOutcome.Dirtied, refresh())

        coEvery { saveCacheDao.getAllByGameChannelAndHash(any(), any(), any(), any(), "new") } returns listOf(latest)
        assertEquals(SaveSyncOrchestrator.RefreshOutcome.Unchanged, refresh())
    }

    @Test
    fun `a manual sync queues a shared folder save with no file time only when it is a new version`() = runTest {
        val game = gamesSharingFolder("violet.sav", "heart and soul.sav").first()
        val folder = (savePathResolver.discoverSavePathChecked(VersionFile.ofMain(game), "", null, null) as SaveLookup.Found).path
        val row = mockk<com.nendo.argosy.data.local.entity.SaveSyncEntity>(relaxed = true)
        every { row.lastSyncedAt } returns java.time.Instant.ofEpochMilli(1_000L)
        every { row.localContentHash } returns "synced"
        coEvery { saveSyncDao.getByGameEmulatorAndChannel(any(), any(), any(), any(), any()) } returns row
        coEvery { saveCacheDao.getAllByGameChannelAndHash(any(), any(), any(), any(), any()) } returns emptyList()
        coEvery { saveCacheDao.getLatestByGameChannelAndIdentity(any(), any(), any(), any(), any()) } returns null
        coEvery { gameDao.getDownloadedRommGameIds() } returns listOf(game.id)
        coEvery { gameDao.getByIds(any()) } returns listOf(game)
        coEvery { mockApiClient.resolveEmulatorForGame(any()) } returns "pokedaisy"
        coEvery { activeSaveRepository.getActiveChannel(any()) } returns null
        coEvery {
            savePathResolver.discoverSavePath(any(), any(), any(), any())
        } returns folder
        every { savePathResolver.newestWriteTime(any()) } returns null
        every { savePathResolver.findNewestFileTime(any()) } returns 9_000L
        suspend fun queuedWith(hash: String): Int {
            coEvery { saveHandlerRegistry.sigil.collectHashes(any(), any(), any()) } returns
                com.nendo.argosy.data.sync.platform.SigilCollect.Found(null, 1L, "violet.sav", hash, "$hash-identity")
            return orchestrator.scanAndQueueLocalChanges(secureSaves = true)
        }

        assertEquals(0, queuedWith("synced"))
        assertEquals(1, queuedWith("new"))
    }

    // --- syncSavesForNewDownload ---

    @Test
    fun `syncSavesForNewDownload places only the newest autosave and caches the rest as history`() = runTest {
        val olderAutosave = makeServerSave(id = 1L, fileName = "Pok\u00e9mon Violet [2024-01-15 12-00-00].srm", updatedAt = "2025-01-10T00:00:00Z")
        val newestAutosave = makeServerSave(id = 2L, fileName = "Pok\u00e9mon Violet.srm", updatedAt = "2025-01-15T00:00:00Z")
        val checkpoint = makeServerSave(id = 3L, fileName = "checkpoint.srm", updatedAt = "2025-02-01T00:00:00Z")
        coEvery { mockApiClient.checkSavesForGame(1L, 200L) } returns listOf(olderAutosave, newestAutosave, checkpoint)
        coEvery { mockApiClient.downloadToCache(any(), any(), any()) } returns 10L
        coEvery { mockApiClient.downloadSave(any(), any(), any(), any(), any(), any()) } returns SaveSyncResult.Success()

        orchestrator.syncSavesForNewDownload(1L, 200L, "yuzu")

        coVerify(exactly = 1) {
            mockApiClient.downloadSave(1L, "yuzu", "autosave", false, 2L, placeOutsideChannel = true)
        }
        coVerify(exactly = 1) { mockApiClient.downloadSave(any(), any(), any(), any(), any(), any()) }
        coVerify { mockApiClient.downloadToCache(1L, 1L, "autosave") }
        coVerify { mockApiClient.downloadToCache(3L, 1L, "checkpoint") }
        coVerify(exactly = 0) { mockApiClient.downloadToCache(2L, any(), any()) }
        coVerify(exactly = 0) { saveSyncDao.upsert(any()) }
    }

    @Test
    fun `syncSavesForNewDownload without an autosave places the newest save in its own slot`() = runTest {
        val serverSave = makeServerSave(id = 1L, fileName = "Ch\u00e9ckpoint.srm")
        coEvery { mockApiClient.checkSavesForGame(1L, 200L) } returns listOf(serverSave)
        coEvery { mockApiClient.downloadSave(any(), any(), any(), any(), any(), any()) } returns SaveSyncResult.Success()

        orchestrator.syncSavesForNewDownload(1L, 200L, "yuzu")

        coVerify(exactly = 1) {
            mockApiClient.downloadSave(1L, "yuzu", "Ch\u00e9ckpoint", false, 1L, placeOutsideChannel = true)
        }
    }

    @Test
    fun `syncSavesForNewDownload keeps history even when placing the head fails`() = runTest {
        val older = makeServerSave(id = 1L, fileName = "Pok\u00e9mon Violet [2024-01-15 12-00-00].srm", updatedAt = "2025-01-10T00:00:00Z")
        val head = makeServerSave(id = 2L, fileName = "Pok\u00e9mon Violet.srm", updatedAt = "2025-01-15T00:00:00Z")
        coEvery { mockApiClient.checkSavesForGame(1L, 200L) } returns listOf(older, head)
        coEvery { mockApiClient.downloadToCache(any(), any(), any()) } returns 10L
        coEvery { mockApiClient.downloadSave(any(), any(), any(), any(), any(), any()) } returns SaveSyncResult.Error("network error")

        orchestrator.syncSavesForNewDownload(1L, 200L, "yuzu")

        coVerify { mockApiClient.downloadToCache(1L, 1L, "autosave") }
    }

    @Test
    fun `syncSavesForNewDownload save sync disabled skips entirely`() = runTest {
        val disabledPrefs = SyncPreferences(saveSyncEnabled = false)
        every { syncPreferencesRepository.preferences } returns MutableStateFlow(disabledPrefs)

        orchestrator.syncSavesForNewDownload(1L, 200L, "yuzu")

        coVerify(exactly = 0) { mockApiClient.checkSavesForGame(any(), any()) }
    }

    // --- downloadPendingServerSaves ---

    @Test
    fun `downloadPendingServerSaves downloads all pending entities`() = runTest {
        val entity1 = makeSyncEntity(id = 1L, gameId = 1L)
        val entity2 = makeSyncEntity(id = 2L, gameId = 1L, channelName = "slot1")
        coEvery { saveSyncDao.getPendingDownloads(any()) } returns listOf(entity1, entity2)
        coEvery { mockApiClient.downloadSave(any(), any(), any(), any(), any(), any()) } returns SaveSyncResult.Success()

        val result = orchestrator.downloadPendingServerSaves()

        assertEquals(2, result)
    }

    @Test
    fun `a pending record named after an archived save is dropped unless this device uses that slot`() = runTest {
        val slot = "0014f200 [2026-12-11_14-13-06-447]"
        coEvery { saveSyncDao.getPendingDownloads(any()) } returns listOf(makeSyncEntity(id = 7L, gameId = 1L, channelName = slot))
        coEvery { mockApiClient.downloadSave(any(), any(), any(), any(), any(), any()) } returns SaveSyncResult.Success(noOp = true)

        coEvery { activeSaveRepository.getActiveChannel(1L) } returns slot
        coEvery { saveCacheDao.getMostRecentInChannel(1L, 0L, any(), slot) } returns null
        orchestrator.downloadPendingServerSaves()
        coEvery { activeSaveRepository.getActiveChannel(1L) } returns "autosave"
        coEvery { saveCacheDao.getMostRecentInChannel(1L, 0L, any(), slot) } returns mockk(relaxed = true)
        orchestrator.downloadPendingServerSaves()
        coVerify(exactly = 0) { saveSyncDao.deleteById(any()) }

        coEvery { saveCacheDao.getMostRecentInChannel(1L, 0L, any(), slot) } returns null
        orchestrator.downloadPendingServerSaves()
        coVerify(exactly = 1) { saveSyncDao.deleteById(7L) }
    }

    @Test
    fun `a new download places the newest archived save as the autosave only when there is no autosave`() = runTest {
        val older = makeServerSave(id = 1L, fileName = "00164800 [2026-12-11_13-08-29-890].zip", updatedAt = "2026-12-11T13:08:29Z")
        val newer = makeServerSave(id = 2L, fileName = "00164800 [2026-12-11_14-27-14-031].zip", updatedAt = "2026-12-11T14:27:14Z")
        val autosave = makeServerSave(id = 3L, fileName = "Pokemon Violet.zip", updatedAt = "2026-12-01T00:00:00Z")
        coEvery { mockApiClient.downloadToCache(any(), any(), any()) } returns 10L
        coEvery { mockApiClient.downloadSave(any(), any(), any(), any(), any(), any()) } returns SaveSyncResult.Success()

        coEvery { mockApiClient.checkSavesForGame(1L, 200L) } returns listOf(older, newer)
        orchestrator.syncSavesForNewDownload(1L, 200L, "eden")
        coVerify(exactly = 1) { mockApiClient.downloadSave(1L, "eden", "autosave", any(), 2L, any()) }

        coEvery { mockApiClient.checkSavesForGame(1L, 200L) } returns listOf(older, newer, autosave)
        orchestrator.syncSavesForNewDownload(1L, 200L, "eden")
        coVerify(exactly = 1) { mockApiClient.downloadSave(1L, "eden", "autosave", any(), 3L, any()) }
    }

    @Test
    fun `a pending save of a game Peanuts runs without a ROM file is downloaded`() = runTest {
        coEvery { saveSyncDao.getPendingDownloads(any()) } returns listOf(makeSyncEntity(id = 1L, gameId = 1L))
        coEvery { mockApiClient.downloadSave(any(), any(), any(), any(), any(), any()) } returns SaveSyncResult.Success()

        coEvery { gameDao.getById(1L) } returns testGame.copy(localPath = null)
        assertEquals(0, orchestrator.downloadPendingServerSaves())

        coEvery { gameDao.getById(1L) } returns testGame.copy(localPath = null, playableInPeanuts = true)
        assertEquals(1, orchestrator.downloadPendingServerSaves())
    }

    @Test
    fun `a pending download that changes nothing is neither counted nor announced as synced`() = runTest {
        val entity = makeSyncEntity(id = 1L, gameId = 1L)
        coEvery { saveSyncDao.getPendingDownloads(any()) } returns listOf(entity)
        coEvery { mockApiClient.downloadSave(any(), any(), any(), any(), any(), any()) } returns SaveSyncResult.Success(noOp = true)

        val result = orchestrator.downloadPendingServerSaves()

        assertEquals(0, result)
        assertEquals(emptyList<Any>(), syncQueueManager.state.value.operations)
    }

    @Test
    fun `a disk holding the local form of the last transfer is not a local change`() = runTest {
        val entity = makeSyncEntity(id = 1L, gameId = 1L).copy(
            localSavePath = "/saves/game.srm",
            lastUploadedHash = "server-form",
            localContentHash = "local-form"
        )
        coEvery { saveSyncDao.getPendingDownloads(any()) } returns listOf(entity)
        every { fileAccessLayer.exists("/saves/game.srm") } returns true
        coEvery { saveCacheManager.calculateLocalSaveHash("/saves/game.srm", 1L, "yuzu") } returns "local-form"
        coEvery { mockApiClient.downloadSave(any(), any(), any(), any(), any(), any()) } returns SaveSyncResult.Success()

        val result = orchestrator.downloadPendingServerSaves()

        assertEquals(1, result)
        coVerify(exactly = 0) { saveSyncDao.upsert(match { it.syncStatus == SaveSyncEntity.STATUS_CONFLICT }) }
    }

    @Test
    fun `a disk that moved since the last transfer is left as a conflict`() = runTest {
        val entity = makeSyncEntity(id = 1L, gameId = 1L).copy(
            localSavePath = "/saves/game.srm",
            lastUploadedHash = "server-form",
            localContentHash = "local-form"
        )
        coEvery { saveSyncDao.getPendingDownloads(any()) } returns listOf(entity)
        every { fileAccessLayer.exists("/saves/game.srm") } returns true
        coEvery { saveCacheManager.calculateLocalSaveHash("/saves/game.srm", 1L, "yuzu") } returns "new-progress"

        val result = orchestrator.downloadPendingServerSaves()

        assertEquals(0, result)
        coVerify(exactly = 0) { mockApiClient.downloadSave(any(), any(), any(), any(), any(), any()) }
    }

    @Test
    fun `a save cached under Eden stable is judged from the nightly folder the game launches with`() = runTest {
        val stablePath = "/storage/emulated/0/Android/data/dev.eden.eden_emulator/files/nand/user/save"
        val nightlyPath = "/storage/emulated/0/Android/data/dev.eden.eden_emulator.nightly/files/nand/user/save"
        val entity = makeSyncEntity(id = 1L, gameId = 1L).copy(
            localSavePath = stablePath,
            lastUploadedHash = "server-form",
            localContentHash = "local-form"
        )
        coEvery { saveSyncDao.getPendingDownloads(any()) } returns listOf(entity)
        coEvery { emulatorResolver.getEmulatorPackageForGame(1L, 2L, "switch") } returns "dev.eden.eden_emulator.nightly"
        every { fileAccessLayer.exists(stablePath) } returns false
        every { fileAccessLayer.exists(nightlyPath) } returns true
        coEvery { saveCacheManager.calculateLocalSaveHash(nightlyPath, 1L, "yuzu") } returns "new-progress"
        coEvery { mockApiClient.downloadSave(any(), any(), any(), any(), any(), any()) } returns SaveSyncResult.Success()

        val result = orchestrator.downloadPendingServerSaves()

        assertEquals(0, result)
        coVerify(exactly = 0) { mockApiClient.downloadSave(any(), any(), any(), any(), any(), any()) }
        coVerify(exactly = 0) { saveCacheManager.calculateLocalSaveHash(stablePath, any(), any()) }
        coVerify { saveSyncDao.upsert(match { it.id == 1L && it.syncStatus == SaveSyncEntity.STATUS_CONFLICT }) }
    }

    @Test
    fun `a disk already holding the server's newest save is marked synced without a write`() = runTest {
        val entity = makeSyncEntity(id = 1L, gameId = 1L).copy(
            localSavePath = "/saves/game.srm",
            lastUploadedHash = "old-transfer",
            localContentHash = "old-transfer"
        )
        coEvery { saveSyncDao.getPendingDownloads(any()) } returns listOf(entity)
        every { fileAccessLayer.exists("/saves/game.srm") } returns true
        coEvery { saveCacheManager.calculateLocalSaveHash("/saves/game.srm", 1L, "yuzu") } returns "current"
        coEvery { mockApiClient.checkSavesForGame(1L, 200L) } returns listOf(
            makeServerSave(10L, "game [old].srm", "2025-01-10T12:00:00Z").copy(contentHash = "old-transfer"),
            makeServerSave(11L, "game [new].srm", "2025-01-15T12:00:00Z").copy(contentHash = "current")
        )

        val result = orchestrator.downloadPendingServerSaves()

        assertEquals(0, result)
        coVerify(exactly = 0) { mockApiClient.downloadSave(any(), any(), any(), any(), any(), any()) }
        coVerify(exactly = 0) { saveSyncDao.upsert(match { it.syncStatus == SaveSyncEntity.STATUS_CONFLICT }) }
        coVerify {
            saveSyncDao.upsert(match {
                it.id == 1L && it.syncStatus == SaveSyncEntity.STATUS_SYNCED && it.rommSaveId == 11L &&
                    it.lastUploadedHash == "current"
            })
        }
    }

    @Test
    fun `a disk matching only an older server save stays a conflict`() = runTest {
        val entity = makeSyncEntity(id = 1L, gameId = 1L).copy(
            localSavePath = "/saves/game.srm",
            lastUploadedHash = "old-transfer",
            localContentHash = "old-transfer"
        )
        coEvery { saveSyncDao.getPendingDownloads(any()) } returns listOf(entity)
        every { fileAccessLayer.exists("/saves/game.srm") } returns true
        coEvery { saveCacheManager.calculateLocalSaveHash("/saves/game.srm", 1L, "yuzu") } returns "current"
        coEvery { mockApiClient.checkSavesForGame(1L, 200L) } returns listOf(
            makeServerSave(10L, "game [old].srm", "2025-01-10T12:00:00Z").copy(contentHash = "current"),
            makeServerSave(11L, "game [new].srm", "2025-01-15T12:00:00Z").copy(contentHash = "someone-else")
        )

        val result = orchestrator.downloadPendingServerSaves()

        assertEquals(0, result)
        coVerify(exactly = 0) { mockApiClient.downloadSave(any(), any(), any(), any(), any(), any()) }
        coVerify { saveSyncDao.upsert(match { it.id == 1L && it.syncStatus == SaveSyncEntity.STATUS_CONFLICT }) }
    }

    @Test
    fun `a newest state-shaped server save matching the disk never settles the save`() = runTest {
        val entity = makeSyncEntity(id = 1L, gameId = 1L).copy(
            localSavePath = "/saves/game.srm",
            lastUploadedHash = "old-transfer",
            localContentHash = "old-transfer"
        )
        coEvery { saveSyncDao.getPendingDownloads(any()) } returns listOf(entity)
        every { fileAccessLayer.exists("/saves/game.srm") } returns true
        coEvery { saveCacheManager.calculateLocalSaveHash("/saves/game.srm", 1L, "yuzu") } returns "current"
        coEvery { mockApiClient.checkSavesForGame(1L, 200L) } returns listOf(
            makeServerSave(10L, "game.srm", "2025-01-10T12:00:00Z").copy(contentHash = "someone-else"),
            makeServerSave(11L, "game.state1", "2025-01-15T12:00:00Z").copy(contentHash = "current")
        )

        assertEquals(0, orchestrator.downloadPendingServerSaves())
        coVerify(exactly = 0) { mockApiClient.downloadSave(any(), any(), any(), any(), any(), any()) }
        coVerify(exactly = 0) { saveSyncDao.upsert(match { it.syncStatus == SaveSyncEntity.STATUS_SYNCED }) }
        coVerify { saveSyncDao.upsert(match { it.id == 1L && it.syncStatus == SaveSyncEntity.STATUS_CONFLICT }) }
    }

    @Test
    fun `a named channel never settles from a matching autosave-bucket save`() = runTest {
        val entity = makeSyncEntity(id = 1L, gameId = 1L, channelName = "slot1").copy(
            localSavePath = "/saves/game.srm",
            lastUploadedHash = "old-transfer",
            localContentHash = "old-transfer"
        )
        coEvery { saveSyncDao.getPendingDownloads(any()) } returns listOf(entity)
        every { fileAccessLayer.exists("/saves/game.srm") } returns true
        coEvery { saveCacheManager.calculateLocalSaveHash("/saves/game.srm", 1L, "yuzu") } returns "current"
        coEvery { mockApiClient.checkSavesForGame(1L, 200L) } returns listOf(
            makeServerSave(10L, "game.srm", "2025-01-15T12:00:00Z").copy(contentHash = "current"),
            makeServerSave(11L, "game [slot1].srm", "2025-01-10T12:00:00Z").copy(slot = "slot1", contentHash = "someone-else")
        )

        assertEquals(0, orchestrator.downloadPendingServerSaves())
        coVerify(exactly = 0) { mockApiClient.downloadSave(any(), any(), any(), any(), any(), any()) }
        coVerify(exactly = 0) { saveSyncDao.upsert(match { it.syncStatus == SaveSyncEntity.STATUS_SYNCED }) }
        coVerify { saveSyncDao.upsert(match { it.id == 1L && it.syncStatus == SaveSyncEntity.STATUS_CONFLICT }) }
    }

    @Test
    fun `a save on disk with no sync record is left as a conflict rather than overwritten`() = runTest {
        val untracked = makeSyncEntity(id = 1L, gameId = 1L)
        coEvery { saveSyncDao.getPendingDownloads(any()) } returns listOf(untracked)
        coEvery {
            savePathResolver.discoverSavePathChecked(any(), any(), any(), any())
        } returns SaveLookup.Found("/saves/card.ps2")
        coEvery { saveCacheManager.probeLocalSave("/saves/card.ps2", 1L, "yuzu") } returns
            SaveCacheManager.LocalSaveProbe.Present("newer-local-progress")

        val result = orchestrator.downloadPendingServerSaves()

        assertEquals(0, result)
        coVerify(exactly = 0) { mockApiClient.downloadSave(any(), any(), any(), any(), any(), any()) }
        coVerify { saveSyncDao.upsert(match { it.id == 1L && it.syncStatus == SaveSyncEntity.STATUS_CONFLICT }) }
    }

    @Test
    fun `an unreadable save location with no sync record is left as a conflict`() = runTest {
        coEvery { saveSyncDao.getPendingDownloads(any()) } returns listOf(makeSyncEntity(id = 1L, gameId = 1L))
        coEvery {
            savePathResolver.discoverSavePathChecked(any(), any(), any(), any())
        } returns SaveLookup.Unreadable("/saves")

        assertEquals(0, orchestrator.downloadPendingServerSaves())
        coVerify(exactly = 0) { mockApiClient.downloadSave(any(), any(), any(), any(), any(), any()) }
    }

    @Test
    fun `a found save location holding nothing for this game is downloaded into`() = runTest {
        coEvery { saveSyncDao.getPendingDownloads(any()) } returns listOf(makeSyncEntity(id = 1L, gameId = 1L))
        coEvery {
            savePathResolver.discoverSavePathChecked(any(), any(), any(), any())
        } returns SaveLookup.Found("/saves/card.ps2")
        coEvery { saveCacheManager.probeLocalSave("/saves/card.ps2", 1L, "yuzu") } returns
            SaveCacheManager.LocalSaveProbe.Absent
        coEvery { mockApiClient.downloadSave(any(), any(), any(), any(), any(), any()) } returns SaveSyncResult.Success()

        assertEquals(1, orchestrator.downloadPendingServerSaves())
    }

    @Test
    fun `a save with a transferred hash is judged by its hash, not by presence on disk`() = runTest {
        val synced = makeSyncEntity(id = 1L, gameId = 1L).copy(localContentHash = "local-form")
        coEvery { saveSyncDao.getPendingDownloads(any()) } returns listOf(synced)
        coEvery {
            savePathResolver.discoverSavePathChecked(any(), any(), any(), any())
        } returns SaveLookup.Found("/saves/card.ps2")
        coEvery { saveCacheManager.probeLocalSave(any(), any(), any()) } returns
            SaveCacheManager.LocalSaveProbe.Present("local-form")
        coEvery { mockApiClient.downloadSave(any(), any(), any(), any(), any(), any()) } returns SaveSyncResult.Success()

        assertEquals(1, orchestrator.downloadPendingServerSaves())
    }

    private fun activeAutosave(cachedAt: String) =com.nendo.argosy.data.local.entity.SaveCacheEntity(
        id = 50L,
        gameId = 1L,
        emulatorId = "yuzu",
        cachedAt = java.time.Instant.parse(cachedAt),
        saveSize = 10,
        cachePath = "x/save.zip",
        channelName = "autosave"
    )

    @Test
    fun `an older save in the ROM-named slot is not placed over a newer active autosave`() = runTest {
        coEvery { activeSaveRepository.getActiveRow(1L) } returns activeAutosave("2026-10-27T07:39:57Z")
        val legacySlot = makeSyncEntity(id = 7L, channelName = "Pokemon Violet").copy(
            serverUpdatedAt = java.time.Instant.parse("2026-06-01T00:01:24Z")
        )
        coEvery { saveSyncDao.getPendingDownloads(any()) } returns listOf(legacySlot)

        val result = orchestrator.downloadPendingServerSaves()

        assertEquals(0, result)
        coVerify(exactly = 0) { mockApiClient.downloadSave(any(), any(), any(), any(), any(), any()) }
        coVerify { saveSyncDao.upsert(match { it.id == 7L && it.syncStatus == SaveSyncEntity.STATUS_SYNCED }) }
    }

    @Test
    fun `a pending save with no server time is downloaded, never settled from its local time`() = runTest {
        coEvery { activeSaveRepository.getActiveRow(1L) } returns activeAutosave("2026-10-27T07:39:57Z")
        val unknownTime = makeSyncEntity(id = 7L).copy(
            localUpdatedAt = java.time.Instant.parse("2026-06-01T00:01:24Z")
        )
        coEvery { saveSyncDao.getPendingDownloads(any()) } returns listOf(unknownTime)
        coEvery { mockApiClient.downloadSave(any(), any(), any(), any(), any(), any()) } returns SaveSyncResult.Success()

        assertEquals(1, orchestrator.downloadPendingServerSaves())
        coVerify(exactly = 0) { saveSyncDao.upsert(match { it.id == 7L && it.syncStatus == SaveSyncEntity.STATUS_SYNCED }) }
    }

    @Test
    fun `a superseded save still awaiting a conflict decision keeps its conflict`() = runTest {
        coEvery { activeSaveRepository.getActiveRow(1L) } returns activeAutosave("2026-10-27T07:39:57Z")
        val conflicted = makeSyncEntity(id = 7L).copy(
            serverUpdatedAt = java.time.Instant.parse("2026-06-01T00:01:24Z"),
            syncStatus = SaveSyncEntity.STATUS_CONFLICT
        )
        coEvery { saveSyncDao.getPendingDownloads(any()) } returns listOf(conflicted)

        assertEquals(0, orchestrator.downloadPendingServerSaves())
        coVerify(exactly = 0) { saveSyncDao.upsert(any()) }
    }

    @Test
    fun `a newer save in the ROM-named slot replaces the active autosave`() = runTest {
        coEvery { activeSaveRepository.getActiveRow(1L) } returns activeAutosave("2026-06-01T00:00:00Z")
        val legacySlot = makeSyncEntity(id = 7L, channelName = "Pokemon Violet").copy(
            serverUpdatedAt = java.time.Instant.parse("2026-10-27T07:39:57Z")
        )
        coEvery { saveSyncDao.getPendingDownloads(any()) } returns listOf(legacySlot)
        coEvery { mockApiClient.downloadSave(any(), any(), any(), any(), any(), any()) } returns SaveSyncResult.Success()

        val result = orchestrator.downloadPendingServerSaves()

        assertEquals(1, result)
    }

    @Test
    fun `a server save from the same moment as the active save is not placed again`() = runTest {
        coEvery { activeSaveRepository.getActiveRow(1L) } returns activeAutosave("2026-10-27T07:39:57Z")
        val autosave = makeSyncEntity(id = 7L).copy(
            serverUpdatedAt = java.time.Instant.parse("2026-10-27T07:39:57Z")
        )
        coEvery { saveSyncDao.getPendingDownloads(any()) } returns listOf(autosave)

        assertEquals(0, orchestrator.downloadPendingServerSaves())
        coVerify(exactly = 0) { mockApiClient.downloadSave(any(), any(), any(), any(), any(), any()) }
    }

    @Test
    fun `a pending save for a slot that is not active stays on the server`() = runTest {
        coEvery { activeSaveRepository.getActiveRow(1L) } returns activeAutosave("2026-06-01T00:00:00Z")
        val otherSlot = makeSyncEntity(id = 8L, channelName = "checkpoint").copy(
            serverUpdatedAt = java.time.Instant.parse("2026-10-27T07:39:57Z")
        )
        coEvery { saveSyncDao.getPendingDownloads(any()) } returns listOf(otherSlot)

        assertEquals(0, orchestrator.downloadPendingServerSaves())
        coVerify(exactly = 0) { mockApiClient.downloadSave(any(), any(), any(), any(), any(), any()) }
        coVerify(exactly = 0) { saveSyncDao.upsert(any()) }
    }

    @Test
    fun `downloadPendingServerSaves download failure does not count as success`() = runTest {
        val entity = makeSyncEntity(id = 1L, gameId = 1L)
        coEvery { saveSyncDao.getPendingDownloads(any()) } returns listOf(entity)
        coEvery { mockApiClient.downloadSave(any(), any(), any(), any(), any(), any()) } returns SaveSyncResult.Error("failed")

        val result = orchestrator.downloadPendingServerSaves()

        assertEquals(0, result)
    }

    @Test
    fun `downloadPendingServerSaves empty pending list is no-op`() = runTest {
        coEvery { saveSyncDao.getPendingDownloads(any()) } returns emptyList()

        val result = orchestrator.downloadPendingServerSaves()

        assertEquals(0, result)
        coVerify(exactly = 0) { mockApiClient.downloadSave(any(), any(), any(), any(), any(), any()) }
    }

    @Test
    fun `downloadPendingServerSaves NeedsHardcoreResolution parks row and drops from queue`() = runTest {
        val entity = makeSyncEntity(id = 1L, gameId = 1L)
        coEvery { saveSyncDao.getPendingDownloads(any()) } returns listOf(entity)
        coEvery { mockApiClient.downloadSave(any(), any(), any(), any(), any(), any()) } returns
            SaveSyncResult.NeedsHardcoreResolution(
                tempFilePath = "/tmp/save",
                unitName = null,
                gameId = 1L,
                gameName = testGame.title,
                emulatorId = "yuzu",
                targetPath = "/storage/saves/save.srm",
                isFolderBased = false,
                channelName = null
            )

        val result = orchestrator.downloadPendingServerSaves()

        assertEquals(0, result)
        assertEquals(emptyList<com.nendo.argosy.data.sync.SyncOperation>(),
            syncQueueManager.state.value.operations.filter { it.gameId == 1L })
        coVerify { saveSyncDao.upsert(match { it.id == 1L && it.syncStatus == SaveSyncEntity.STATUS_NEEDS_HARDCORE_RESOLUTION }) }
    }

    // --- helpers ---

    private fun makeServerSave(
        id: Long,
        fileName: String,
        updatedAt: String = "2025-01-15T12:00:00Z"
    ) = RomMSave(
        id = id,
        romId = 200L,
        userId = 1L,
        emulator = "yuzu",
        fileName = fileName,
        updatedAt = updatedAt
    )

    private fun makeSyncEntity(
        id: Long = 1L,
        gameId: Long = 1L,
        channelName: String? = null
    ) = SaveSyncEntity(
        id = id,
        gameId = gameId,
        rommId = 200L,
        emulatorId = "yuzu",
        channelName = channelName,
        rommSaveId = id,
        syncStatus = SaveSyncEntity.STATUS_SERVER_NEWER
    )

    private fun makePendingItem(
        id: Long,
        gameId: Long
    ) = PendingSyncQueueEntity(
        id = id,
        gameId = gameId,
        rommId = 200L,
        syncType = SyncType.SAVE_FILE,
        priority = SyncPriority.SAVE_FILE,
        payloadJson = """{"emulatorId":"yuzu"}"""
    )
}
