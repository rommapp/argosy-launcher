package com.nendo.argosy.data.repository

import com.nendo.argosy.data.emulator.definitions.BundledDefinitionsRule
import com.nendo.argosy.data.local.dao.GameDao
import com.nendo.argosy.data.local.dao.SaveSyncDao
import com.nendo.argosy.data.local.entity.GameEntity
import com.nendo.argosy.data.local.entity.SaveCacheEntity
import com.nendo.argosy.data.local.entity.SaveSyncEntity
import com.nendo.argosy.data.model.GameSource
import com.nendo.argosy.data.remote.romm.RomMApi
import com.nendo.argosy.data.remote.romm.RomMSave
import com.nendo.argosy.data.storage.FileAccessLayer
import com.nendo.argosy.data.sync.SavePathResolver
import com.nendo.argosy.data.sync.fixtures.downloadSave
import com.nendo.argosy.data.sync.fixtures.findCachedByHash
import com.nendo.argosy.data.sync.fixtures.mainVersionFiles
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import retrofit2.Response
import java.time.Instant

class SaveDownloaderUnsyncedCoreTest {
    @get:Rule
    val definitions = BundledDefinitionsRule()

    private val gameId = 7L
    private val serverSaveId = 42L
    private val cachedId = 900L
    private val cachedPath = "/RetroArch/saves/melonDS DS/test.srm"
    private val serverHash = "server-hash"
    private val emulatorId = "retroarch_64"

    private val api: RomMApi = mockk(relaxed = true)
    private val apiClient: SaveSyncApiClient = mockk(relaxed = true)
    private val gameDao: GameDao = mockk(relaxed = true)
    private val saveSyncDao: SaveSyncDao = mockk(relaxed = true)
    private val saveCacheManager: SaveCacheManager = mockk(relaxed = true)
    private val fal: FileAccessLayer = mockk(relaxed = true) { every { prepareSaveAccess(*anyVararg()) } returns true }
    private val savePathResolver: SavePathResolver = mockk(relaxed = true)

    private val downloader = SaveDownloader(
        context = mockk(relaxed = true),
        saveSyncDao = saveSyncDao,
        saveCacheDao = mockk(relaxed = true),
        emulatorResolver = mockk(relaxed = true),
        gameDao = gameDao,
        versionFiles = mainVersionFiles(gameDao),
        activeSaveRepository = mockk(relaxed = true),
        titleDbRepository = mockk(relaxed = true),
        titleIdExtractor = mockk(relaxed = true),
        saveArchiver = mockk(relaxed = true),
        savePathResolver = savePathResolver,
        syncPreferencesRepository = mockk(relaxed = true),
        saveCacheManager = dagger.Lazy { saveCacheManager },
        fal = fal,
        switchSaveHandler = mockk(relaxed = true),
        gciSaveHandler = mockk(relaxed = true),
        apiClient = dagger.Lazy { apiClient },
        saveUploader = dagger.Lazy { mockk(relaxed = true) },
        emulatorSaveConfigRepository = mockk(relaxed = true),
        unitSaveHandler = mockk(relaxed = true),
        saveUnitResolver = mockk(relaxed = true),
        sigilSaveHandler = com.nendo.argosy.data.sync.fixtures.notRoutedSigil()
    )

    @Before
    fun setup() {
        every { apiClient.getApi() } returns api
        every { apiClient.getDeviceId() } returns "device-abc"
        val game = GameEntity(
            id = gameId,
            platformId = 1L,
            title = "Test Game",
            sortTitle = "test game",
            localPath = "/roms/nds/test.nds",
            rommId = 100L,
            igdbId = null,
            source = GameSource.ROMM_SYNCED,
            platformSlug = "nds"
        )
        coEvery { gameDao.getById(gameId) } returns game
        coEvery { saveSyncDao.getByGameEmulatorAndChannel(gameId, 0L, emulatorId, any(), any()) } returns SaveSyncEntity(
            gameId = gameId,
            rommId = 100L,
            emulatorId = emulatorId,
            channelName = SaveSyncApiClient.AUTOSAVE_SLOT_NAME,
            rommSaveId = serverSaveId,
            localSavePath = cachedPath,
            syncStatus = SaveSyncEntity.STATUS_SERVER_NEWER
        )
        every { fal.exists(any()) } returns true
        coEvery { api.getSaveWithDevice(serverSaveId, "device-abc") } returns Response.success(
            RomMSave(
                id = serverSaveId, romId = 100L, userId = 1L, emulator = "melondsds",
                fileName = "test.srm", updatedAt = "2026-10-01T00:00:00Z", contentHash = serverHash
            )
        )
        coEvery { saveCacheManager.findCachedByHash(gameId, serverHash) } returns SaveCacheEntity(
            id = cachedId, gameId = gameId, emulatorId = emulatorId, cachedAt = Instant.EPOCH,
            saveSize = 1, cachePath = "x/test.srm", contentHash = serverHash
        )
        coEvery { saveCacheManager.protectBeforeOverwrite(any(), any(), any()) } returns true
        coEvery { saveCacheManager.restoreSave(any(), any(), any()) } returns true
    }

    @Test
    fun `a core without save sync writes nothing even where an earlier core's path is cached`() = runTest {
        coEvery { apiClient.resolveCoreForGame(any(), emulatorId) } returns "noods"

        val result = downloader.downloadSave(gameId, emulatorId)

        assertTrue(result is SaveSyncResult.NoSaveFound)
        coVerify(exactly = 0) { saveCacheManager.restoreSave(any(), any(), any()) }
        coVerify(exactly = 0) { api.getSaveWithDevice(any(), any()) }
    }

    @Test
    fun `a synced core still restores to its cached path`() = runTest {
        coEvery { apiClient.resolveCoreForGame(any(), emulatorId) } returns "melondsds"

        val result = downloader.downloadSave(gameId, emulatorId)

        assertTrue(result is SaveSyncResult.Success)
        coVerify { saveCacheManager.restoreSave(cachedId, cachedPath, emulatorId) }
    }
}
