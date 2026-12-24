package com.nendo.argosy.data.sync

import com.nendo.argosy.data.local.dao.EmulatorSaveConfigDao
import com.nendo.argosy.data.local.dao.GameDao
import com.nendo.argosy.data.local.dao.PendingConflictDao
import com.nendo.argosy.data.local.dao.PendingSyncQueueDao
import com.nendo.argosy.data.local.dao.SaveCacheDao
import com.nendo.argosy.data.local.dao.SaveSyncDao
import com.nendo.argosy.data.local.entity.GameEntity
import com.nendo.argosy.data.local.entity.SaveCacheEntity
import com.nendo.argosy.data.model.GameSource
import com.nendo.argosy.data.preferences.SyncPreferences
import com.nendo.argosy.data.preferences.SyncPreferencesRepository
import com.nendo.argosy.data.remote.romm.ConnectionState
import com.nendo.argosy.data.remote.romm.RomMRepository
import com.nendo.argosy.data.repository.SaveCacheManager
import com.nendo.argosy.data.repository.SaveSyncRepository
import com.nendo.argosy.data.repository.SaveSyncResult
import com.nendo.argosy.data.repository.StateCacheManager
import com.nendo.argosy.data.sync.fixtures.handles
import com.nendo.argosy.data.sync.fixtures.uploadCacheEntry
import com.nendo.argosy.data.sync.fixtures.uploadSave
import com.nendo.argosy.data.sync.strategy.ConflictAutoResolver
import com.nendo.argosy.data.sync.strategy.SaveSyncStrategySelector
import com.squareup.moshi.Moshi
import dagger.Lazy
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import org.junit.Before
import org.junit.Test
import java.time.Instant

class SyncCoordinatorUploadCacheIdTest {

    private val pendingSyncQueueDao = mockk<PendingSyncQueueDao>(relaxed = true)
    private val saveCacheDao = mockk<SaveCacheDao>(relaxed = true)
    private val saveSyncDao = mockk<SaveSyncDao>(relaxed = true)
    private val emulatorSaveConfigDao = mockk<EmulatorSaveConfigDao>(relaxed = true)
    private val gameDao = mockk<GameDao>(relaxed = true)
    private val romMRepository = mockk<RomMRepository>(relaxed = true)
    private val saveSyncRepository = mockk<SaveSyncRepository>(relaxed = true)
    private val saveCacheManager = mockk<SaveCacheManager>(relaxed = true)
    private val stateCacheManager = mockk<StateCacheManager>(relaxed = true)
    private val syncPreferencesRepository = mockk<SyncPreferencesRepository>(relaxed = true)
    private val strategySelector = mockk<SaveSyncStrategySelector>(relaxed = true)
    private val conflictAutoResolver = mockk<ConflictAutoResolver>(relaxed = true)
    private val pendingConflictDao = mockk<PendingConflictDao>(relaxed = true)
    private val snapshotRouter = com.nendo.argosy.data.sync.fixtures.legacySnapshotRouter()

    private val payloadCodec = SyncPayloadCodec(Moshi.Builder().build())
    private val syncQueueManager = SyncQueueManager()
    private val connectionState = MutableStateFlow<ConnectionState>(
        ConnectionState.Connected(version = "4.9.0", capabilities = mockk(relaxed = true))
    )

    private lateinit var coordinator: SyncCoordinator

    private val game = GameEntity(
        id = 1L, platformId = 10L, platformSlug = "snes",
        title = "Game", sortTitle = "game",
        localPath = "/roms/g.smc", rommId = 100L,
        igdbId = null, source = GameSource.ROMM_SYNCED,
    )

    @Before
    fun setUp() {
        every { romMRepository.connectionState } returns connectionState
        every { syncPreferencesRepository.preferences } returns flowOf(SyncPreferences(saveSyncEnabled = true))
        coEvery { syncPreferencesRepository.isSavePathCachePurged() } returns true
        coEvery { gameDao.getById(any()) } returns game
        coEvery { pendingSyncQueueDao.promoteEligibleFailedToPending() } returns 0
        coEvery { pendingSyncQueueDao.getPendingByPriorityTier(any()) } returns emptyList()
        coEvery { saveSyncRepository.rekeySaveSyncToLocalEmulators() } returns 0
        coEvery { saveSyncDao.deleteDuplicateRows() } returns 0
        coEvery { saveSyncRepository.downloadPendingServerSaves() } returns 0
        coEvery { pendingSyncQueueDao.distinctSessions() } returns emptyList()
        coEvery { saveSyncRepository.checkForConflict(any(), any(), any()) } returns null
        coEvery { saveSyncRepository.flushPendingDeviceSync(any()) } returns Unit
        coEvery { saveSyncRepository.uploadSave(any(), any(), any(), any(), any(), any()) } returns SaveSyncResult.Success()

        val effectApplier = ReconcileEffectApplier(
            pendingSyncQueueDao = pendingSyncQueueDao,
            saveSyncDao = saveSyncDao,
            gameDao = gameDao,
            pendingConflictDao = pendingConflictDao,
            conflictAutoResolver = conflictAutoResolver,
            saveSyncRepository = Lazy { saveSyncRepository },
            saveCacheManager = Lazy { saveCacheManager },
            payloadCodec = payloadCodec,
            syncPreferencesRepository = syncPreferencesRepository,
            serverSaveGate = noHoldGate(),
            liveSavePath = com.nendo.argosy.data.sync.fixtures.cachedPathAsStored()
        )
        coordinator = SyncCoordinator(
            pendingSyncQueueDao = pendingSyncQueueDao,
            saveCacheDao = saveCacheDao,
            saveSyncDao = saveSyncDao,
            emulatorSaveConfigDao = emulatorSaveConfigDao,
            gameDao = gameDao,
            activeSaveRepository = mockk<com.nendo.argosy.data.repository.ActiveSaveRepository>(relaxed = true),
            romMRepository = Lazy { romMRepository },
            saveSyncRepository = Lazy { saveSyncRepository },
            saveCacheManager = Lazy { saveCacheManager },
            stateCacheManager = Lazy { stateCacheManager },
            syncQueueManager = syncQueueManager,
            syncPreferencesRepository = syncPreferencesRepository,
            payloadCodec = payloadCodec,
            savePathResolver = mockk(relaxed = true),
            strategySelector = strategySelector,
            pendingConflictDao = pendingConflictDao,
            reconcileEffectApplier = effectApplier,
            saveRecoveryGate = mockk(relaxed = true),
            screenshotUploads = mockk(relaxed = true),
            rommApiProvider = mockk(relaxed = true),
            accountSwitchMarkerStore = mockk(relaxed = true),
            syncStatesOnSessionEndUseCase = mockk(relaxed = true),
            negotiateInventory = mockk(relaxed = true),
            gameArtDao = mockk(relaxed = true),
            snapshotRouter = snapshotRouter,
            liveSavePath = com.nendo.argosy.data.sync.fixtures.cachedPathAsStored(), versionWork = com.nendo.argosy.data.sync.fixtures.mainVersionWork(gameDao),
        )
    }

    @Test
    fun `non-channel dirty cache forwards uploadedCacheId equal to cache id (audit Bug A2)`() = runTest {
        val nonChannelCache = SaveCacheEntity(
            id = 7777L,
            gameId = 1L,
            emulatorId = "snes9x",
            cachedAt = Instant.parse("2026-05-20T12:00:00Z"),
            saveSize = 1024L,
            cachePath = "1/2026/save.srm",
            channelName = null,
            needsRemoteSync = true,
            contentHash = "hash-non-channel",
        )
        coEvery { saveCacheDao.getNeedingRemoteSync() } returns listOf(nonChannelCache)

        coordinator.processQueue()

        coVerify(exactly = 1) {
            saveSyncRepository.uploadSave(
                gameId = 1L,
                emulatorId = "snes9x",
                channelName = null,
                forceOverwrite = any(),
                isHardcore = any(),
                uploadedCacheId = 7777L,
            )
        }
    }

    @Test
    fun `a flagged cache of a local or vanished game has its flag cleared and is never uploaded`() = runTest {
        val local = SaveCacheEntity(
            id = 8001L, gameId = 2L, emulatorId = "snes9x", cachedAt = Instant.parse("2026-05-20T12:00:00Z"),
            saveSize = 1L, cachePath = "2/2026/save.srm", channelName = "autosave", needsRemoteSync = true
        )
        val gone = local.copy(id = 8002L, gameId = 3L, channelName = null)
        coEvery { gameDao.getById(2L) } returns game.copy(id = 2L, rommId = null, source = GameSource.LOCAL_ONLY)
        coEvery { gameDao.getById(3L) } returns null
        coEvery { saveCacheDao.getNeedingRemoteSync() } returns listOf(local, gone)

        coordinator.processQueue()

        coVerify(atLeast = 1) { saveCacheDao.clearRemoteSyncFlag(8001L) }
        coVerify(atLeast = 1) { saveCacheDao.clearRemoteSyncFlag(8002L) }
        coVerify(exactly = 0) { saveSyncRepository.uploadSave(any(), any(), any(), any(), any(), any()) }
        coVerify(exactly = 0) { saveSyncRepository.uploadCacheEntry(any(), any(), any(), any(), any(), any(), any(), any(), any()) }
    }

    @Test
    fun `a flagged cache of a server-backed game keeps its flag until it uploads`() = runTest {
        val cache = SaveCacheEntity(
            id = 8003L, gameId = 1L, emulatorId = "snes9x", cachedAt = Instant.parse("2026-05-20T12:00:00Z"),
            saveSize = 1L, cachePath = "1/2026/save.srm", channelName = null, needsRemoteSync = true
        )
        coEvery { saveCacheDao.getNeedingRemoteSync() } returns listOf(cache)

        coordinator.processQueue()

        coVerify(exactly = 0) { saveCacheDao.clearRemoteSyncFlag(8003L) }
        coVerify(exactly = 1) { saveSyncRepository.uploadSave(1L, "snes9x", null, any(), any(), 8003L) }
    }

    @Test
    fun `a flagged cache of a game with no ROM file uploads only when Peanuts can run the game`() = runTest {
        val cache = SaveCacheEntity(
            id = 8004L, gameId = 1L, emulatorId = "peanuts", cachedAt = Instant.parse("2026-05-20T12:00:00Z"),
            saveSize = 1L, cachePath = "1/2026/save.zip", channelName = null, needsRemoteSync = true
        )
        coEvery { saveCacheDao.getNeedingRemoteSync() } returns listOf(cache)

        coEvery { gameDao.getById(any()) } returns game.copy(localPath = null)
        coordinator.processQueue()
        coVerify(exactly = 0) { saveSyncRepository.uploadSave(any(), any(), any(), any(), any(), any()) }

        coEvery { gameDao.getById(any()) } returns game.copy(localPath = null, playableInPeanuts = true)
        coordinator.processQueue()
        coVerify(exactly = 1) { saveSyncRepository.uploadSave(1L, "peanuts", null, any(), any(), 8004L) }
    }

    @Test
    fun `on a snapshot server a cache with no channel uploads its own bytes to the default channel, never the live disk`() = runTest {
        val cacheFile = java.io.File.createTempFile("save", ".srm").apply { writeBytes(byteArrayOf(4)); deleteOnExit() }
        val nonChannelCache = SaveCacheEntity(
            id = 7778L,
            gameId = 1L,
            emulatorId = "snes9x",
            cachedAt = Instant.parse("2026-05-20T12:00:00Z"),
            saveSize = 1L,
            cachePath = "1/2026/save.srm",
            channelName = null,
            needsRemoteSync = true,
            contentHash = "hash-hardcore",
        )
        coEvery { snapshotRouter.get().handles(1L) } returns true
        coEvery { saveCacheDao.getNeedingRemoteSync() } returns listOf(nonChannelCache)
        every { saveCacheManager.getCacheFile(nonChannelCache) } returns cacheFile
        coEvery {
            saveSyncRepository.uploadCacheEntry(any(), any(), any(), any(), any(), any(), any(), any(), any())
        } returns SaveSyncResult.Success()

        coordinator.processQueue()

        coVerify(exactly = 1) {
            saveSyncRepository.uploadCacheEntry(1L, 100L, "snes9x", "autosave", cacheFile, "hash-hardcore", any(), 7778L, null)
        }
        coVerify(exactly = 0) { saveSyncRepository.uploadSave(any(), any(), any(), any(), any(), any()) }
    }
}
