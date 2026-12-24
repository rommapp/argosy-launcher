package com.nendo.argosy.data.repository

import android.content.Context
import com.nendo.argosy.data.emulator.CustomEmulatorOverlays
import com.nendo.argosy.data.emulator.definitions.BundledEmulatorDefinitions
import com.nendo.argosy.data.local.dao.GameDao
import com.nendo.argosy.data.local.dao.SaveSyncDao
import com.nendo.argosy.data.local.entity.GameEntity
import com.nendo.argosy.data.local.entity.SaveSyncEntity
import com.nendo.argosy.data.model.GameSource
import com.nendo.argosy.data.remote.romm.RomMApi
import com.nendo.argosy.data.remote.romm.RomMSave
import com.nendo.argosy.data.sync.fixtures.calculateLocalSaveHash
import com.nendo.argosy.data.sync.fixtures.downloadSave
import com.nendo.argosy.data.sync.fixtures.hasHardcoreSave
import com.nendo.argosy.data.sync.fixtures.mainVersionFiles
import com.nendo.argosy.data.sync.fixtures.uploadSave
import com.nendo.argosy.data.sync.platform.ExtractResult
import com.nendo.argosy.data.sync.platform.PlatformSaveHandler
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import retrofit2.Response
import java.io.File
import kotlin.io.path.createTempDirectory

class SaveDownloaderCorruptZipTest {
    private val gameId = 4L
    private val serverSaveId = 61L
    private val savePath = "/storage/emulated/0/PSP/SAVEDATA/ULUS10064DATA00"

    private lateinit var tempDir: File
    private val context: Context = mockk(relaxed = true)
    private val api: RomMApi = mockk(relaxed = true)
    private val apiClient: SaveSyncApiClient = mockk(relaxed = true)
    private val gameDao: GameDao = mockk(relaxed = true)
    private val saveSyncDao: SaveSyncDao = mockk(relaxed = true)
    private val saveCacheManager: SaveCacheManager = mockk(relaxed = true)
    private val uploader: SaveUploader = mockk(relaxed = true)
    private val folderHandler: PlatformSaveHandler = mockk(relaxed = true)
    private val savePathResolver: com.nendo.argosy.data.sync.SavePathResolver = mockk(relaxed = true)
    private val fal: com.nendo.argosy.data.storage.FileAccessLayer =
        mockk(relaxed = true) { every { prepareSaveAccess(*anyVararg()) } returns true }

    private val downloader by lazy {
        SaveDownloader(
            context = context,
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
            saveUploader = dagger.Lazy { uploader },
            emulatorSaveConfigRepository = mockk(relaxed = true),
            unitSaveHandler = mockk(relaxed = true),
            saveUnitResolver = mockk(relaxed = true),
            sigilSaveHandler = com.nendo.argosy.data.sync.fixtures.notRoutedSigil()
        )
    }

    @Before
    fun setup() {
        BundledEmulatorDefinitions.publish()
        tempDir = createTempDirectory("corrupt_zip").toFile()
        every { context.cacheDir } returns tempDir
        every { apiClient.getApi() } returns api
        every { apiClient.getDeviceId() } returns null
        every { apiClient.hasEnoughDiskSpace(any(), any()) } returns true
        every { apiClient.getHandler(any(), any(), any()) } returns folderHandler
        coEvery { apiClient.withRetry<Any?>(any(), any(), any(), any()) } coAnswers {
            arg<suspend () -> Any?>(3).invoke()
        }
        coEvery { gameDao.getById(gameId) } returns GameEntity(
            id = gameId, platformId = 1L, title = "Daxter", sortTitle = "daxter", localPath = "/roms/daxter.iso",
            rommId = 300L, igdbId = null, source = GameSource.ROMM_SYNCED, platformSlug = "psp", saveId = "ULUS10064"
        )
        coEvery { saveSyncDao.getByGameEmulatorAndChannel(gameId, 0L, "ppsspp", any(), any()) } returns SaveSyncEntity(
            gameId = gameId, rommId = 300L, emulatorId = "ppsspp", channelName = SaveSyncApiClient.AUTOSAVE_SLOT_NAME,
            rommSaveId = serverSaveId, syncStatus = SaveSyncEntity.STATUS_SERVER_NEWER
        )
        coEvery { saveSyncDao.getCorruptZipTimestamp(any(), any(), any(), any(), any()) } returns null
        coEvery { api.getSave(serverSaveId) } returns Response.success(
            RomMSave(
                id = serverSaveId, romId = 300L, userId = 1L, emulator = "ppsspp", fileName = "ULUS10064.zip",
                downloadPath = "/saves/ULUS10064.zip?timestamp=2026-10-01", updatedAt = "2026-10-01T00:00:00Z",
                contentHash = "server-recorded"
            )
        )
        coEvery { api.downloadRaw(any()) } returns Response.success(ByteArray(64) { 1 }.toResponseBody())
        coEvery { saveCacheManager.findCachedByHash(any(), any()) } returns null
        coEvery { saveCacheManager.protectBeforeOverwrite(any(), any(), any()) } returns true
        coEvery { savePathResolver.discoverSavePath(any(), any(), any(), any()) } returns savePath
        coEvery { folderHandler.extractDownload(any(), any()) } returns
            ExtractResult(false, null, "Corrupt server zip: bad header", corruptZip = true)
        coEvery { uploader.uploadSave(any(), any(), any(), any(), any(), any()) } returns SaveSyncResult.Success()
    }

    @After
    fun tearDown() {
        CustomEmulatorOverlays.clear()
        tempDir.deleteRecursively()
    }

    @Test
    fun `a corrupt server copy of the very save on this device is re-uploaded`() = runTest {
        coEvery { saveCacheManager.calculateLocalSaveHash(any(), gameId, "ppsspp") } returns "server-recorded"
        coEvery { saveCacheManager.hasHardcoreSave(gameId) } returns false

        downloader.downloadSave(gameId, "ppsspp")

        coVerify(exactly = 1) { uploader.uploadSave(gameId, "ppsspp", any(), true, false, any()) }
    }

    @Test
    fun `a downloaded folder save is not backed up, extracted or re-uploaded when its folder cannot be opened`() = runTest {
        every { fal.prepareSaveAccess(*anyVararg()) } returnsMany listOf(true, false)

        val result = downloader.downloadSave(gameId, "ppsspp")

        assertEquals(SaveSyncResult.Error(com.nendo.argosy.data.storage.SAVE_ACCESS_NOT_PREPARED), result)
        io.mockk.verify(exactly = 2) { fal.prepareSaveAccess(*anyVararg()) }
        coVerify(exactly = 0) { saveCacheManager.protectBeforeOverwrite(any(), any(), any()) }
        coVerify(exactly = 0) { folderHandler.extractDownload(any(), any()) }
        coVerify(exactly = 0) { uploader.uploadSave(any(), any(), any(), any(), any(), any()) }
    }

    @Test
    fun `a corrupt server copy of a different save is never overwritten by this device's save`() = runTest {
        coEvery { saveCacheManager.calculateLocalSaveHash(any(), gameId, "ppsspp") } returns "local-only"

        val result = downloader.downloadSave(gameId, "ppsspp")

        assertTrue(result is SaveSyncResult.Error)
        coVerify(exactly = 0) { uploader.uploadSave(any(), any(), any(), any(), any(), any()) }
    }
}
