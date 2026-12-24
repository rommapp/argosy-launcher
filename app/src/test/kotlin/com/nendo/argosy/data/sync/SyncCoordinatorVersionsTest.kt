package com.nendo.argosy.data.sync

import com.nendo.argosy.data.emulator.VersionFileIds
import com.nendo.argosy.data.local.dao.GameDao
import com.nendo.argosy.data.local.dao.GameFileDao
import com.nendo.argosy.data.local.dao.PendingSyncQueueDao
import com.nendo.argosy.data.local.dao.SaveCacheDao
import com.nendo.argosy.data.local.entity.GameEntity
import com.nendo.argosy.data.local.entity.GameFileEntity
import com.nendo.argosy.data.local.entity.PendingSyncQueueEntity
import com.nendo.argosy.data.local.entity.SaveCacheEntity
import com.nendo.argosy.data.local.entity.SyncPriority
import com.nendo.argosy.data.local.entity.SyncType
import com.nendo.argosy.data.model.GameSource
import com.nendo.argosy.data.preferences.SyncPreferences
import com.nendo.argosy.data.remote.romm.ConnectionState
import com.nendo.argosy.data.remote.romm.RomMRepository
import com.nendo.argosy.data.repository.SaveCacheManager
import com.nendo.argosy.data.repository.SaveSyncRepository
import com.nendo.argosy.data.repository.SaveSyncResult
import com.nendo.argosy.data.sync.fixtures.cachedPathAsStored
import com.nendo.argosy.data.sync.fixtures.versionWorkOver
import com.nendo.argosy.data.sync.snapshot.SnapshotSyncRouter
import com.squareup.moshi.Moshi
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.time.Instant

class SyncCoordinatorVersionsTest {

    @get:Rule
    val temp = TemporaryFolder()

    private val queue = mockk<PendingSyncQueueDao>(relaxed = true)
    private val saveCacheDao = mockk<SaveCacheDao>(relaxed = true)
    private val gameDao = mockk<GameDao>(relaxed = true)
    private val gameFileDao = mockk<GameFileDao>()
    private val syncRepo = mockk<SaveSyncRepository>(relaxed = true)
    private val cacheManager = mockk<SaveCacheManager>(relaxed = true)
    private val router = mockk<SnapshotSyncRouter>(relaxed = true)
    private val codec = SyncPayloadCodec(Moshi.Builder().build())
    private lateinit var usRom: File
    private lateinit var frenchRom: File

    @Before
    fun setUp() {
        usRom = temp.newFile("Hyrule (USA).sfc")
        frenchRom = temp.newFile("Hyrule (France).sfc")
        givenGame(localPath = usRom.path)
        givenFrench(rommFileId = FRENCH_FILE)
        coEvery { gameFileDao.getByRommFileId(any()) } returns null
        givenFrench(rommFileId = FRENCH_FILE)
        coEvery { queue.getPendingByPriorityTier(any()) } returns emptyList()
        coEvery { saveCacheDao.getNeedingRemoteSync() } returns emptyList()
        givenSnapshots(true)
        coEvery { syncRepo.checkForConflict(any(), any(), any()) } returns null
        coEvery {
            syncRepo.uploadCacheEntry(any(), any(), any(), any(), any(), any(), any(), any(), any(), any())
        } returns SaveSyncResult.Success()
    }

    private fun givenGame(localPath: String?, mainFile: Long = US_FILE) {
        coEvery { gameDao.getById(GAME) } returns GameEntity(
            id = GAME, platformId = 1L, platformSlug = "snes", title = "Hyrule", sortTitle = "hyrule",
            localPath = localPath, rommId = ROM, igdbId = null, source = GameSource.ROMM_SYNCED
        ).copy(rommFileName = "Hyrule (USA).sfc", mainRomFileId = mainFile)
    }

    private fun givenFrench(rommFileId: Long?) {
        val row = GameFileEntity(
            id = FRENCH_ROW, gameId = GAME, rommFileId = rommFileId, fileName = frenchRom.name, filePath = "roms",
            category = "game", fileSize = 1L, localPath = frenchRom.path, isLaunchTarget = true
        )
        coEvery { gameFileDao.getById(FRENCH_ROW) } returns row
        coEvery { gameFileDao.getVariantsForGame(GAME) } returns listOf(row)
        rommFileId?.let { coEvery { gameFileDao.getByRommFileId(it) } returns row }
    }

    private fun givenSnapshots(isSupported: Boolean) {
        coEvery { router.handles(any()) } answers { isSupported && !firstArg<SaveVersion>().isUnknownToRomM }
    }

    private fun cache(id: Long, romFileId: Long, channel: String = "autosave"): SaveCacheEntity {
        val row = SaveCacheEntity(
            id = id, gameId = GAME, emulatorId = "snes9x", cachedAt = Instant.ofEpochSecond(id), saveSize = 1L,
            cachePath = "$id.srm", channelName = channel, needsRemoteSync = true, contentHash = "hash-$id", romFileId = romFileId
        )
        coEvery { saveCacheDao.getById(id) } returns row
        every { cacheManager.getCacheFile(row) } returns fileOf(id)
        return row
    }

    private fun fileOf(id: Long): File = File(temp.root, "$id.srm").apply { if (!exists()) writeText("save $id") }

    private fun queued(id: Long, cache: SaveCacheEntity) = PendingSyncQueueEntity(
        id = id, gameId = GAME, romFileId = cache.romFileId, rommId = ROM, syncType = SyncType.SAVE_FILE,
        priority = SyncPriority.SAVE_FILE, cacheId = cache.id,
        payloadJson = codec.encode(SaveFilePayload(emulatorId = "snes9x", channelName = cache.channelName))
    )

    private fun givenQueue(vararg rows: PendingSyncQueueEntity) =
        coEvery { queue.getPendingByPriorityTier(SyncPriority.SAVE_FILE) } returns rows.toList()

    private fun givenDirty(vararg rows: SaveCacheEntity) =
        coEvery { saveCacheDao.getNeedingRemoteSync() } returns rows.toList()

    private fun verifyUploaded(version: SaveVersion, cacheId: Long, channel: String = "autosave", times: Int = 1) =
        coVerify(exactly = times) {
            syncRepo.uploadCacheEntry(
                version, ROM, "snes9x", channel, fileOf(cacheId), "hash-$cacheId", any(), cacheId, any(), any()
            )
        }

    private suspend fun process(): SyncCoordinator.ProcessResult.Completed =
        coordinator().processQueue() as SyncCoordinator.ProcessResult.Completed

    @Test
    fun `two queued versions of one game each upload their own cached file`() = runTest {
        givenQueue(queued(1L, cache(11L, US_FILE)), queued(2L, cache(12L, FRENCH_FILE, "Speedrun")))

        process()

        verifyUploaded(SaveVersion(GAME, US_FILE), 11L)
        verifyUploaded(FRENCH, 12L, "Speedrun")
        coVerify { queue.deleteById(1L); queue.deleteById(2L) }
    }

    @Test
    fun `two unsent versions of one game each upload their own cached file`() = runTest {
        givenDirty(cache(11L, US_FILE), cache(12L, FRENCH_FILE))

        process()

        verifyUploaded(SaveVersion(GAME, US_FILE), 11L)
        verifyUploaded(FRENCH, 12L)
    }

    @Test
    fun `a version RomM doesn't have waits quietly behind the others and goes up once it is adopted`() = runTest {
        givenFrench(rommFileId = null)
        val local = cache(12L, -FRENCH_ROW)
        givenQueue(queued(2L, local), queued(1L, cache(11L, US_FILE)))
        givenDirty(local)

        val result = process()

        assertEquals(0, result.failed)
        verifyUploaded(SaveVersion(GAME, US_FILE), 11L)
        coVerify(exactly = 0) {
            queue.markInProgress(2L, any())
            queue.markFailed(any(), any(), any())
            queue.recordRetryableFailure(any(), any(), any())
            queue.deleteById(2L)
            saveCacheDao.markSyncError(any(), any())
            saveCacheDao.clearRemoteSyncFlag(any())
        }

        givenFrench(rommFileId = FRENCH_FILE)
        givenQueue()
        givenDirty(cache(12L, FRENCH_FILE))
        process()

        verifyUploaded(FRENCH, 12L)
    }

    @Test
    fun `on an older server only the main version goes up`() = runTest {
        givenSnapshots(false)
        givenDirty(cache(11L, US_FILE), cache(12L, FRENCH_FILE))

        assertEquals(0, process().failed)

        verifyUploaded(SaveVersion(GAME, US_FILE), 11L)
        verifyUploaded(FRENCH, 12L, times = 0)
        coVerify(exactly = 0) { saveCacheDao.markSyncError(any(), any()) }
    }

    @Test
    fun `both versions still go up when only the other one is on the device`() = runTest {
        givenGame(localPath = null)
        givenQueue(queued(1L, cache(11L, US_FILE)))
        givenDirty(cache(12L, FRENCH_FILE))

        process()

        verifyUploaded(SaveVersion(GAME, US_FILE), 11L)
        verifyUploaded(FRENCH, 12L)
    }

    @Test
    fun `the unsent save of a former main file goes up as that file's`() = runTest {
        givenGame(localPath = usRom.path, mainFile = NEW_MAIN_FILE)
        coEvery { gameFileDao.getByRommFileId(US_FILE) } returns GameFileEntity(
            id = 41L, gameId = GAME, rommFileId = US_FILE, fileName = "Hyrule (USA, old).sfc", filePath = "roms",
            category = "game", fileSize = 1L, isLaunchTarget = true
        )
        givenDirty(cache(11L, US_FILE))

        process()

        verifyUploaded(SaveVersion(GAME, US_FILE), 11L)
    }

    private fun coordinator() = SyncCoordinator(
        pendingSyncQueueDao = queue,
        saveCacheDao = saveCacheDao,
        saveSyncDao = mockk(relaxed = true),
        emulatorSaveConfigDao = mockk(relaxed = true),
        gameDao = gameDao,
        activeSaveRepository = mockk(relaxed = true),
        romMRepository = dagger.Lazy {
            mockk<RomMRepository>(relaxed = true) {
                every { connectionState } returns MutableStateFlow(ConnectionState.Connected("5.6.0"))
            }
        },
        saveSyncRepository = dagger.Lazy { syncRepo },
        saveCacheManager = dagger.Lazy { cacheManager },
        stateCacheManager = dagger.Lazy { mockk(relaxed = true) },
        syncQueueManager = SyncQueueManager(),
        syncPreferencesRepository = mockk(relaxed = true) {
            every { preferences } returns MutableStateFlow(SyncPreferences(saveSyncEnabled = true))
        },
        payloadCodec = codec,
        savePathResolver = mockk(relaxed = true),
        strategySelector = mockk(relaxed = true),
        pendingConflictDao = mockk(relaxed = true),
        reconcileEffectApplier = mockk(relaxed = true),
        saveRecoveryGate = mockk(relaxed = true),
        screenshotUploads = mockk(relaxed = true),
        rommApiProvider = mockk(relaxed = true),
        accountSwitchMarkerStore = mockk(relaxed = true),
        syncStatesOnSessionEndUseCase = mockk(relaxed = true),
        negotiateInventory = mockk(relaxed = true),
        gameArtDao = mockk(relaxed = true),
        snapshotRouter = dagger.Lazy { router },
        liveSavePath = cachedPathAsStored(),
        versionWork = versionWorkOver(
            VersionFileResolver(gameDao, gameFileDao, mockk { coEvery { of(any(), any()) } returns VersionFileIds.NONE }),
            router = dagger.Lazy { router }
        )
    )

    private companion object {
        const val GAME = 7L
        const val ROM = 8L
        const val US_FILE = 61L
        const val FRENCH_FILE = 62L
        const val NEW_MAIN_FILE = 63L
        const val FRENCH_ROW = 40L
        val FRENCH = SaveVersion(GAME, FRENCH_FILE)
    }
}
