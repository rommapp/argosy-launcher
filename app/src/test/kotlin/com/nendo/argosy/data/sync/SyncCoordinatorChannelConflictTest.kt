package com.nendo.argosy.data.sync

import com.nendo.argosy.data.local.dao.GameDao
import com.nendo.argosy.data.local.dao.PendingSyncQueueDao
import com.nendo.argosy.data.local.dao.SaveCacheDao
import com.nendo.argosy.data.local.entity.GameEntity
import com.nendo.argosy.data.local.entity.SaveCacheEntity
import com.nendo.argosy.data.model.GameSource
import com.nendo.argosy.data.remote.romm.ConnectionState
import com.nendo.argosy.data.remote.romm.RomMRepository
import com.nendo.argosy.data.repository.SaveCacheManager
import com.nendo.argosy.data.repository.SaveSyncRepository
import com.nendo.argosy.data.repository.SaveSyncResult
import com.nendo.argosy.data.preferences.SyncPreferences
import com.nendo.argosy.data.preferences.SyncPreferencesRepository
import com.nendo.argosy.data.repository.StateCacheManager
import com.nendo.argosy.data.sync.fixtures.checkForConflict
import com.nendo.argosy.data.sync.fixtures.handles
import com.nendo.argosy.data.sync.fixtures.uploadCacheEntry
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.coVerifyOrder
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import org.junit.Before
import org.junit.Test
import java.io.File
import java.time.Instant

class SyncCoordinatorChannelConflictTest {

    private lateinit var pendingSyncQueueDao: PendingSyncQueueDao
    private lateinit var saveCacheDao: SaveCacheDao
    private lateinit var gameDao: GameDao
    private lateinit var romMRepository: dagger.Lazy<RomMRepository>
    private lateinit var saveSyncRepository: dagger.Lazy<SaveSyncRepository>
    private lateinit var saveCacheManager: dagger.Lazy<SaveCacheManager>
    private lateinit var stateCacheManager: dagger.Lazy<StateCacheManager>
    private lateinit var syncQueueManager: SyncQueueManager
    private lateinit var pendingConflictDao: com.nendo.argosy.data.local.dao.PendingConflictDao

    private lateinit var mockRomM: RomMRepository
    private lateinit var mockSyncRepo: SaveSyncRepository
    private lateinit var mockCacheManager: SaveCacheManager

    private lateinit var coordinator: SyncCoordinator

    private val testGame = GameEntity(
        id = 1L,
        title = "Test Game",
        sortTitle = "test game",
        platformId = 1L,
        platformSlug = "gba",
        rommId = 100L,
        igdbId = null,
        localPath = "/storage/roms/test.gba",
        source = GameSource.ROMM_SYNCED
    )

    @Before
    fun setup() {
        pendingSyncQueueDao = mockk(relaxed = true)
        saveCacheDao = mockk(relaxed = true)
        gameDao = mockk(relaxed = true)
        syncQueueManager = SyncQueueManager()
        pendingConflictDao = mockk(relaxed = true)
        coEvery { pendingConflictDao.findByGameSaveAndOwner(any(), any(), any(), any(), any()) } returns null
        coEvery { pendingConflictDao.upsert(any()) } returns STORED_CONFLICT_ID

        mockRomM = mockk(relaxed = true)
        mockSyncRepo = mockk(relaxed = true)
        mockCacheManager = mockk(relaxed = true)

        romMRepository = dagger.Lazy { mockRomM }
        saveSyncRepository = dagger.Lazy { mockSyncRepo }
        saveCacheManager = dagger.Lazy { mockCacheManager }
        stateCacheManager = dagger.Lazy { mockk(relaxed = true) }

        every { mockRomM.connectionState } returns MutableStateFlow(
            ConnectionState.Connected("3.7.0")
        )

        coEvery { pendingSyncQueueDao.getPendingByPriorityTier(any()) } returns emptyList()
        coEvery { gameDao.getById(1L) } returns testGame
    }

    @Test
    fun `channel dirty cache with conflict prompts user and skips upload`() = runTest {
        val cacheFile = File.createTempFile("test_cache", ".zip").apply {
            writeBytes(byteArrayOf(1, 2, 3))
            deleteOnExit()
        }

        val dirtyCache = makeDirtyChannelCache("slot1")
        coEvery { saveCacheDao.getNeedingRemoteSync() } returns listOf(dirtyCache)
        every { mockCacheManager.getCacheFile(dirtyCache) } returns cacheFile

        val conflictInfo = ConflictInfo(
            version = SaveVersionKeys.mainOf(1L),
            gameName = "Test Game",
            channelName = "slot1",
            localTimestamp = Instant.parse("2025-01-14T12:00:00Z"),
            serverTimestamp = Instant.parse("2025-01-15T12:00:00Z"),
            isHashConflict = true
        )
        coEvery {
            mockSyncRepo.checkForConflict(1L, "retroarch", "slot1")
        } returns conflictInfo

        coordinator = SyncCoordinator(
            pendingSyncQueueDao = pendingSyncQueueDao,
            saveCacheDao = saveCacheDao,
            saveSyncDao = mockk(relaxed = true),
            emulatorSaveConfigDao = mockk(relaxed = true),
            gameDao = gameDao,
            activeSaveRepository = mockk<com.nendo.argosy.data.repository.ActiveSaveRepository>(relaxed = true),
            romMRepository = romMRepository,
            saveSyncRepository = saveSyncRepository,
            saveCacheManager = saveCacheManager,
            stateCacheManager = stateCacheManager,
            syncQueueManager = syncQueueManager,
            syncPreferencesRepository = mockk(relaxed = true) {
                every { preferences } returns kotlinx.coroutines.flow.MutableStateFlow(SyncPreferences(saveSyncEnabled = true))
            },
            payloadCodec = SyncPayloadCodec(com.squareup.moshi.Moshi.Builder().build()),
            savePathResolver = mockk(relaxed = true),
            strategySelector = mockk(relaxed = true),
            pendingConflictDao = pendingConflictDao,
            reconcileEffectApplier = mockk(relaxed = true),
            saveRecoveryGate = mockk(relaxed = true),
            screenshotUploads = mockk(relaxed = true),
            rommApiProvider = mockk(relaxed = true),
            accountSwitchMarkerStore = mockk(relaxed = true),
            syncStatesOnSessionEndUseCase = mockk(relaxed = true),
            negotiateInventory = mockk(relaxed = true),
            gameArtDao = mockk(relaxed = true),
            snapshotRouter = com.nendo.argosy.data.sync.fixtures.legacySnapshotRouter(),
            liveSavePath = com.nendo.argosy.data.sync.fixtures.cachedPathAsStored(), versionWork = com.nendo.argosy.data.sync.fixtures.mainVersionWork(gameDao)
        )

        coordinator.processQueue()

        coVerify {
            saveCacheDao.clearDirtyFlagForChannel(1L, 0L, any(), "slot1", excludeId = -1)
        }
        coVerify(exactly = 0) {
            mockSyncRepo.uploadCacheEntry(any(), any(), any(), any(), any(), any(), any(), any())
        }
        coVerify { pendingConflictDao.upsert(match { it.gameId == 1L && it.slot == "slot1" }) }
        org.junit.Assert.assertEquals(STORED_CONFLICT_ID, syncQueueManager.pendingConflicts.value.single().conflictId)

        cacheFile.delete()
    }

    @Test
    fun `channel dirty cache without conflict uploads normally`() = runTest {
        val cacheFile = File.createTempFile("test_cache", ".zip").apply {
            writeBytes(byteArrayOf(1, 2, 3))
            deleteOnExit()
        }

        val dirtyCache = makeDirtyChannelCache("slot1")
        coEvery { saveCacheDao.getNeedingRemoteSync() } returns listOf(dirtyCache)
        every { mockCacheManager.getCacheFile(dirtyCache) } returns cacheFile
        coEvery {
            mockSyncRepo.checkForConflict(1L, "retroarch", "slot1")
        } returns null
        coEvery {
            mockSyncRepo.uploadCacheEntry(any(), any(), any(), any(), any(), any(), any(), any())
        } returns SaveSyncResult.Success(rommSaveId = 42L)

        coordinator = SyncCoordinator(
            pendingSyncQueueDao = pendingSyncQueueDao,
            saveCacheDao = saveCacheDao,
            saveSyncDao = mockk(relaxed = true),
            emulatorSaveConfigDao = mockk(relaxed = true),
            gameDao = gameDao,
            activeSaveRepository = mockk<com.nendo.argosy.data.repository.ActiveSaveRepository>(relaxed = true),
            romMRepository = romMRepository,
            saveSyncRepository = saveSyncRepository,
            saveCacheManager = saveCacheManager,
            stateCacheManager = stateCacheManager,
            syncQueueManager = syncQueueManager,
            syncPreferencesRepository = mockk(relaxed = true) {
                every { preferences } returns kotlinx.coroutines.flow.MutableStateFlow(SyncPreferences(saveSyncEnabled = true))
            },
            payloadCodec = SyncPayloadCodec(com.squareup.moshi.Moshi.Builder().build()),
            savePathResolver = mockk(relaxed = true),
            strategySelector = mockk(relaxed = true),
            pendingConflictDao = pendingConflictDao,
            reconcileEffectApplier = mockk(relaxed = true),
            saveRecoveryGate = mockk(relaxed = true),
            screenshotUploads = mockk(relaxed = true),
            rommApiProvider = mockk(relaxed = true),
            accountSwitchMarkerStore = mockk(relaxed = true),
            syncStatesOnSessionEndUseCase = mockk(relaxed = true),
            negotiateInventory = mockk(relaxed = true),
            gameArtDao = mockk(relaxed = true),
            snapshotRouter = com.nendo.argosy.data.sync.fixtures.legacySnapshotRouter(),
            liveSavePath = com.nendo.argosy.data.sync.fixtures.cachedPathAsStored(), versionWork = com.nendo.argosy.data.sync.fixtures.mainVersionWork(gameDao)
        )

        coordinator.processQueue()

        coVerify {
            mockSyncRepo.uploadCacheEntry(
                gameId = 1L,
                rommId = 100L,
                emulatorId = "retroarch",
                channelName = "slot1",
                cacheFile = cacheFile,
                contentHash = "hash123",
                overwrite = false,
                uploadedCacheId = 10L
            )
        }

        cacheFile.delete()
    }

    @Test
    fun `channel dirty cache upload returns 409 conflict handled`() = runTest {
        val cacheFile = File.createTempFile("test_cache", ".zip").apply {
            writeBytes(byteArrayOf(1, 2, 3))
            deleteOnExit()
        }

        val dirtyCache = makeDirtyChannelCache("slot1")
        coEvery { saveCacheDao.getNeedingRemoteSync() } returns listOf(dirtyCache)
        every { mockCacheManager.getCacheFile(dirtyCache) } returns cacheFile
        coEvery {
            mockSyncRepo.checkForConflict(1L, "retroarch", "slot1")
        } returns null
        coEvery {
            mockSyncRepo.uploadCacheEntry(any(), any(), any(), any(), any(), any(), any(), any())
        } returns SaveSyncResult.Conflict(
            gameId = 1L,
            localTimestamp = Instant.now(),
            serverTimestamp = Instant.now()
        )

        coordinator = SyncCoordinator(
            pendingSyncQueueDao = pendingSyncQueueDao,
            saveCacheDao = saveCacheDao,
            saveSyncDao = mockk(relaxed = true),
            emulatorSaveConfigDao = mockk(relaxed = true),
            gameDao = gameDao,
            activeSaveRepository = mockk<com.nendo.argosy.data.repository.ActiveSaveRepository>(relaxed = true),
            romMRepository = romMRepository,
            saveSyncRepository = saveSyncRepository,
            saveCacheManager = saveCacheManager,
            stateCacheManager = stateCacheManager,
            syncQueueManager = syncQueueManager,
            syncPreferencesRepository = mockk(relaxed = true) {
                every { preferences } returns kotlinx.coroutines.flow.MutableStateFlow(SyncPreferences(saveSyncEnabled = true))
            },
            payloadCodec = SyncPayloadCodec(com.squareup.moshi.Moshi.Builder().build()),
            savePathResolver = mockk(relaxed = true),
            strategySelector = mockk(relaxed = true),
            pendingConflictDao = pendingConflictDao,
            reconcileEffectApplier = mockk(relaxed = true),
            saveRecoveryGate = mockk(relaxed = true),
            screenshotUploads = mockk(relaxed = true),
            rommApiProvider = mockk(relaxed = true),
            accountSwitchMarkerStore = mockk(relaxed = true),
            syncStatesOnSessionEndUseCase = mockk(relaxed = true),
            negotiateInventory = mockk(relaxed = true),
            gameArtDao = mockk(relaxed = true),
            snapshotRouter = com.nendo.argosy.data.sync.fixtures.legacySnapshotRouter(),
            liveSavePath = com.nendo.argosy.data.sync.fixtures.cachedPathAsStored(), versionWork = com.nendo.argosy.data.sync.fixtures.mainVersionWork(gameDao)
        )

        coordinator.processQueue()

        coVerify {
            saveCacheDao.clearDirtyFlagForChannel(1L, 0L, any(), "slot1", excludeId = -1)
        }
        coVerify { pendingConflictDao.upsert(match { it.gameId == 1L && it.slot == "slot1" }) }
        org.junit.Assert.assertEquals(STORED_CONFLICT_ID, syncQueueManager.pendingConflicts.value.single().conflictId)

        cacheFile.delete()
    }

    @Test
    fun `processQueue skips save work when saveSyncEnabled is false`() = runTest {
        val cacheFile = File.createTempFile("test_cache", ".zip").apply {
            writeBytes(byteArrayOf(1, 2, 3))
            deleteOnExit()
        }

        val dirtyCache = makeDirtyChannelCache("slot1")
        coEvery { saveCacheDao.getNeedingRemoteSync() } returns listOf(dirtyCache)
        every { mockCacheManager.getCacheFile(dirtyCache) } returns cacheFile

        coordinator = SyncCoordinator(
            pendingSyncQueueDao = pendingSyncQueueDao,
            saveCacheDao = saveCacheDao,
            saveSyncDao = mockk(relaxed = true),
            emulatorSaveConfigDao = mockk(relaxed = true),
            gameDao = gameDao,
            activeSaveRepository = mockk<com.nendo.argosy.data.repository.ActiveSaveRepository>(relaxed = true),
            romMRepository = romMRepository,
            saveSyncRepository = saveSyncRepository,
            saveCacheManager = saveCacheManager,
            stateCacheManager = stateCacheManager,
            syncQueueManager = syncQueueManager,
            syncPreferencesRepository = mockk(relaxed = true) {
                every { preferences } returns kotlinx.coroutines.flow.MutableStateFlow(SyncPreferences(saveSyncEnabled = false))
            },
            payloadCodec = SyncPayloadCodec(com.squareup.moshi.Moshi.Builder().build()),
            savePathResolver = mockk(relaxed = true),
            strategySelector = mockk(relaxed = true),
            pendingConflictDao = pendingConflictDao,
            reconcileEffectApplier = mockk(relaxed = true),
            saveRecoveryGate = mockk(relaxed = true),
            screenshotUploads = mockk(relaxed = true),
            rommApiProvider = mockk(relaxed = true),
            accountSwitchMarkerStore = mockk(relaxed = true),
            syncStatesOnSessionEndUseCase = mockk(relaxed = true),
            negotiateInventory = mockk(relaxed = true),
            gameArtDao = mockk(relaxed = true),
            snapshotRouter = com.nendo.argosy.data.sync.fixtures.legacySnapshotRouter(),
            liveSavePath = com.nendo.argosy.data.sync.fixtures.cachedPathAsStored(), versionWork = com.nendo.argosy.data.sync.fixtures.mainVersionWork(gameDao)
        )

        coordinator.processQueue()

        coVerify(exactly = 0) { saveCacheDao.getNeedingRemoteSync() }
        coVerify(exactly = 0) { mockSyncRepo.uploadCacheEntry(any(), any(), any(), any(), any(), any(), any(), any()) }
        coVerify(exactly = 0) { mockSyncRepo.downloadPendingServerSaves() }
        coVerify(exactly = 0) { mockSyncRepo.rekeySaveSyncToLocalEmulators() }

        cacheFile.delete()
    }

    @Test
    fun `dirty rows in one slot upload oldest first so the newest save wins the slot`() = runTest {
        val olderFile = File.createTempFile("older_cache", ".zip").apply {
            writeBytes(byteArrayOf(1))
            deleteOnExit()
        }
        val newerFile = File.createTempFile("newer_cache", ".zip").apply {
            writeBytes(byteArrayOf(2))
            deleteOnExit()
        }

        val older = SaveCacheEntity(
            id = 10L,
            gameId = 1L,
            emulatorId = "retroarch",
            cachedAt = Instant.parse("2025-01-14T12:00:00Z"),
            saveSize = 1024L,
            cachePath = "1/20250114_120000/save.zip",
            channelName = "slot1",
            needsRemoteSync = true,
            contentHash = "hash-older"
        )
        val newer = older.copy(
            id = 11L,
            cachedAt = Instant.parse("2025-01-15T12:00:00Z"),
            cachePath = "1/20250115_120000/save.zip",
            contentHash = "hash-newer"
        )

        coEvery { saveCacheDao.getNeedingRemoteSync() } returns listOf(newer, older)
        every { mockCacheManager.getCacheFile(older) } returns olderFile
        every { mockCacheManager.getCacheFile(newer) } returns newerFile
        coEvery { mockSyncRepo.checkForConflict(1L, "retroarch", "slot1") } returns null
        coEvery {
            mockSyncRepo.uploadCacheEntry(any(), any(), any(), any(), any(), any(), any(), any())
        } returns SaveSyncResult.Success(rommSaveId = 42L)

        coordinator = SyncCoordinator(
            pendingSyncQueueDao = pendingSyncQueueDao,
            saveCacheDao = saveCacheDao,
            saveSyncDao = mockk(relaxed = true),
            emulatorSaveConfigDao = mockk(relaxed = true),
            gameDao = gameDao,
            activeSaveRepository = mockk<com.nendo.argosy.data.repository.ActiveSaveRepository>(relaxed = true),
            romMRepository = romMRepository,
            saveSyncRepository = saveSyncRepository,
            saveCacheManager = saveCacheManager,
            stateCacheManager = stateCacheManager,
            syncQueueManager = syncQueueManager,
            syncPreferencesRepository = mockk(relaxed = true) {
                every { preferences } returns kotlinx.coroutines.flow.MutableStateFlow(SyncPreferences(saveSyncEnabled = true))
            },
            payloadCodec = SyncPayloadCodec(com.squareup.moshi.Moshi.Builder().build()),
            savePathResolver = mockk(relaxed = true),
            strategySelector = mockk(relaxed = true),
            pendingConflictDao = pendingConflictDao,
            reconcileEffectApplier = mockk(relaxed = true),
            saveRecoveryGate = mockk(relaxed = true),
            screenshotUploads = mockk(relaxed = true),
            rommApiProvider = mockk(relaxed = true),
            accountSwitchMarkerStore = mockk(relaxed = true),
            syncStatesOnSessionEndUseCase = mockk(relaxed = true),
            negotiateInventory = mockk(relaxed = true),
            gameArtDao = mockk(relaxed = true),
            snapshotRouter = com.nendo.argosy.data.sync.fixtures.legacySnapshotRouter(),
            liveSavePath = com.nendo.argosy.data.sync.fixtures.cachedPathAsStored(), versionWork = com.nendo.argosy.data.sync.fixtures.mainVersionWork(gameDao)
        )

        coordinator.processQueue()

        coVerifyOrder {
            mockSyncRepo.uploadCacheEntry(
                gameId = 1L,
                rommId = 100L,
                emulatorId = "retroarch",
                channelName = "slot1",
                cacheFile = olderFile,
                contentHash = "hash-older",
                overwrite = false,
                uploadedCacheId = 10L
            )
            mockSyncRepo.uploadCacheEntry(
                gameId = 1L,
                rommId = 100L,
                emulatorId = "retroarch",
                channelName = "slot1",
                cacheFile = newerFile,
                contentHash = "hash-newer",
                overwrite = false,
                uploadedCacheId = 11L
            )
        }

        olderFile.delete()
        newerFile.delete()
    }

    @Test
    fun `offline versions of one slot raise one conflict for the whole chain`() = runTest {
        val first = makeDirtyChannelCache("slot1")
        val second = first.copy(id = 11L, cachedAt = Instant.parse("2025-01-14T13:00:00Z"), contentHash = "hash456")
        coEvery { saveCacheDao.getNeedingRemoteSync() } returns listOf(second, first)
        every { mockCacheManager.getCacheFile(any()) } returns File.createTempFile("chain", ".zip").apply {
            writeBytes(byteArrayOf(1, 2, 3))
            deleteOnExit()
        }
        coEvery { mockSyncRepo.checkForConflict(1L, "retroarch", "slot1") } returns ConflictInfo(
            version = SaveVersionKeys.mainOf(1L),
            gameName = "Test Game",
            channelName = "slot1",
            localTimestamp = first.cachedAt,
            serverTimestamp = Instant.parse("2025-01-15T12:00:00Z"),
            isHashConflict = true
        )
        coordinator = SyncCoordinator(
            pendingSyncQueueDao = pendingSyncQueueDao,
            saveCacheDao = saveCacheDao,
            saveSyncDao = mockk(relaxed = true),
            emulatorSaveConfigDao = mockk(relaxed = true),
            gameDao = gameDao,
            activeSaveRepository = mockk<com.nendo.argosy.data.repository.ActiveSaveRepository>(relaxed = true),
            romMRepository = romMRepository,
            saveSyncRepository = saveSyncRepository,
            saveCacheManager = saveCacheManager,
            stateCacheManager = stateCacheManager,
            syncQueueManager = syncQueueManager,
            syncPreferencesRepository = mockk(relaxed = true) {
                every { preferences } returns kotlinx.coroutines.flow.MutableStateFlow(SyncPreferences(saveSyncEnabled = true))
            },
            payloadCodec = SyncPayloadCodec(com.squareup.moshi.Moshi.Builder().build()),
            savePathResolver = mockk(relaxed = true),
            strategySelector = mockk(relaxed = true),
            pendingConflictDao = pendingConflictDao,
            reconcileEffectApplier = mockk(relaxed = true),
            saveRecoveryGate = mockk(relaxed = true),
            screenshotUploads = mockk(relaxed = true),
            rommApiProvider = mockk(relaxed = true),
            accountSwitchMarkerStore = mockk(relaxed = true),
            syncStatesOnSessionEndUseCase = mockk(relaxed = true),
            negotiateInventory = mockk(relaxed = true),
            gameArtDao = mockk(relaxed = true),
            snapshotRouter = com.nendo.argosy.data.sync.fixtures.legacySnapshotRouter(),
            liveSavePath = com.nendo.argosy.data.sync.fixtures.cachedPathAsStored(), versionWork = com.nendo.argosy.data.sync.fixtures.mainVersionWork(gameDao)
        )

        coordinator.processQueue()

        coVerify(exactly = 1) { mockSyncRepo.checkForConflict(1L, "retroarch", "slot1") }
        org.junit.Assert.assertEquals(1, syncQueueManager.pendingConflicts.value.size)
        coVerify(exactly = 0) { mockSyncRepo.uploadCacheEntry(any(), any(), any(), any(), any(), any(), any(), any(), any()) }
    }

    @Test
    fun `a snapshot game's dirty cache skips the legacy conflict check and goes to the snapshot push`() = runTest {
        val cacheFile = File.createTempFile("test_cache", ".zip").apply {
            writeBytes(byteArrayOf(1, 2, 3))
            deleteOnExit()
        }
        val dirtyCache = makeDirtyChannelCache("autosave")
        coEvery { saveCacheDao.getNeedingRemoteSync() } returns listOf(dirtyCache)
        every { mockCacheManager.getCacheFile(dirtyCache) } returns cacheFile
        coEvery { mockSyncRepo.checkForConflict(any(), any(), any()) } returns ConflictInfo(
            version = SaveVersionKeys.mainOf(1L),
            gameName = "Test Game",
            channelName = "autosave",
            localTimestamp = Instant.parse("2025-01-14T12:00:00Z"),
            serverTimestamp = Instant.parse("2025-01-15T12:00:00Z"),
            isHashConflict = false
        )
        coEvery {
            mockSyncRepo.uploadCacheEntry(any(), any(), any(), any(), any(), any(), any(), any())
        } returns SaveSyncResult.Success(rommSaveId = null, noOp = true)
        val snapshotRouter = mockk<com.nendo.argosy.data.sync.snapshot.SnapshotSyncRouter>(relaxed = true) {
            coEvery { handles(1L) } returns true
        }

        coordinatorWith(dagger.Lazy { snapshotRouter }).processQueue()

        coVerify(exactly = 0) { mockSyncRepo.checkForConflict(any(), any(), any()) }
        coVerify(exactly = 1) {
            mockSyncRepo.uploadCacheEntry(1L, 100L, "retroarch", "autosave", cacheFile, "hash123", false, 10L)
        }
        coVerify(exactly = 0) { pendingConflictDao.upsert(any()) }
        org.junit.Assert.assertTrue(syncQueueManager.pendingConflicts.value.isEmpty())

        cacheFile.delete()
    }

    @Test
    fun `an empty dirty cache stops asking to upload and is never sent`() = runTest {
        val cacheFile = File.createTempFile("test_cache", ".sav").apply { deleteOnExit() }
        val dirtyCache = makeDirtyChannelCache("autosave")
        coEvery { saveCacheDao.getNeedingRemoteSync() } returns listOf(dirtyCache)
        every { mockCacheManager.getCacheFile(dirtyCache) } returns cacheFile

        coordinatorWith(legacyRouter()).processQueue()

        coVerify(exactly = 1) { saveCacheDao.clearRemoteSyncFlag(dirtyCache.id) }
        coVerify(exactly = 0) { saveCacheDao.markSyncError(any(), any()) }
        coVerify(exactly = 0) { mockSyncRepo.uploadCacheEntry(any(), any(), any(), any(), any(), any(), any(), any(), any()) }

        cacheFile.delete()
    }

    @Test
    fun `the dirty-cache drain waits for a running session end before reading its rows`() = kotlinx.coroutines.runBlocking {
        val read = kotlinx.coroutines.CompletableDeferred<Unit>()
        coEvery { saveCacheDao.getNeedingRemoteSync() } answers { read.complete(Unit); emptyList() }
        val gate = SaveRecoveryGate().apply { markComplete() }
        org.junit.Assert.assertTrue(gate.tryClaimSessionEnd())

        val drain = launch(kotlinx.coroutines.Dispatchers.Default) { coordinatorWith(legacyRouter(), gate).processQueue() }
        org.junit.Assert.assertNull(kotlinx.coroutines.withTimeoutOrNull(SESSION_END_HOLD_MS) { read.await() })

        gate.releaseSessionEnd()
        kotlinx.coroutines.withTimeout(SESSION_END_HOLD_MS * 10) { read.await() }
        drain.join()
    }

    private fun legacyRouter() = com.nendo.argosy.data.sync.fixtures.legacySnapshotRouter()

    private fun coordinatorWith(
        snapshotRouter: dagger.Lazy<com.nendo.argosy.data.sync.snapshot.SnapshotSyncRouter>,
        gate: SaveRecoveryGate = mockk(relaxed = true)
    ) =
        SyncCoordinator(
            pendingSyncQueueDao = pendingSyncQueueDao,
            saveCacheDao = saveCacheDao,
            saveSyncDao = mockk(relaxed = true),
            emulatorSaveConfigDao = mockk(relaxed = true),
            gameDao = gameDao,
            activeSaveRepository = mockk<com.nendo.argosy.data.repository.ActiveSaveRepository>(relaxed = true),
            romMRepository = romMRepository,
            saveSyncRepository = saveSyncRepository,
            saveCacheManager = saveCacheManager,
            stateCacheManager = stateCacheManager,
            syncQueueManager = syncQueueManager,
            syncPreferencesRepository = mockk(relaxed = true) {
                every { preferences } returns kotlinx.coroutines.flow.MutableStateFlow(SyncPreferences(saveSyncEnabled = true))
            },
            payloadCodec = SyncPayloadCodec(com.squareup.moshi.Moshi.Builder().build()),
            savePathResolver = mockk(relaxed = true),
            strategySelector = mockk(relaxed = true),
            pendingConflictDao = pendingConflictDao,
            reconcileEffectApplier = mockk(relaxed = true),
            saveRecoveryGate = gate,
            screenshotUploads = mockk(relaxed = true),
            rommApiProvider = mockk(relaxed = true),
            accountSwitchMarkerStore = mockk(relaxed = true),
            syncStatesOnSessionEndUseCase = mockk(relaxed = true),
            negotiateInventory = mockk(relaxed = true),
            gameArtDao = mockk(relaxed = true),
            snapshotRouter = snapshotRouter,
            liveSavePath = com.nendo.argosy.data.sync.fixtures.cachedPathAsStored(), versionWork = com.nendo.argosy.data.sync.fixtures.mainVersionWork(gameDao)
        )

    private fun makeDirtyChannelCache(channelName: String) = SaveCacheEntity(
        id = 10L,
        gameId = 1L,
        emulatorId = "retroarch",
        cachedAt = Instant.parse("2025-01-14T12:00:00Z"),
        saveSize = 1024L,
        cachePath = "1/20250114_120000/save.zip",
        channelName = channelName,
        needsRemoteSync = true,
        contentHash = "hash123"
    )

    private companion object {
        const val STORED_CONFLICT_ID = 77L
        const val SESSION_END_HOLD_MS = 500L
    }
}
