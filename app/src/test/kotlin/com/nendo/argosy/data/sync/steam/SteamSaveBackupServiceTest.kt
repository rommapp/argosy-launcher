package com.nendo.argosy.data.sync.steam

import android.content.Context
import com.nendo.argosy.data.local.dao.GameDao
import com.nendo.argosy.data.local.dao.RommSteamGameDao
import com.nendo.argosy.data.local.entity.GameEntity
import com.nendo.argosy.data.local.entity.RommSteamGameEntity
import com.nendo.argosy.data.local.entity.SaveCacheEntity
import com.nendo.argosy.data.model.GameSource
import com.nendo.argosy.data.platform.LocalPlatformIds
import com.nendo.argosy.data.remote.romm.RomMSteamBinding
import com.nendo.argosy.data.repository.SaveCacheManager
import com.nendo.argosy.data.sync.fixtures.cacheArchive
import com.nendo.argosy.data.steam.SteamConnectionManager
import com.nendo.argosy.data.steam.cloud.SteamCloudArchiveResult
import com.nendo.argosy.data.steam.cloud.SteamCloudChangeNumberResult
import com.nendo.argosy.data.steam.cloud.SteamCloudFailure
import com.nendo.argosy.data.steam.cloud.SteamCloudReader
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.coVerifyOrder
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import java.io.File
import java.time.Instant
import kotlin.io.path.createTempDirectory

class SteamSaveBackupServiceTest {

    private lateinit var tempDir: File
    private val context = mockk<Context>()
    private val game = GameEntity(
        id = GAME_ID,
        platformId = LocalPlatformIds.STEAM,
        platformSlug = "steam",
        title = "Portal",
        sortTitle = "portal",
        localPath = null,
        rommId = null,
        igdbId = null,
        steamAppId = APP_ID.toLong(),
        source = GameSource.STEAM
    )
    private val record = RommSteamGameEntity(
        ownerUserId = OWNER,
        rommId = ROMM_ID,
        steamAppId = APP_ID.toLong(),
        name = "Portal",
        rommPlatformId = 12L,
        lastBackupChangeNumber = 10L
    )
    private val gameDao = mockk<GameDao>().also { coEvery { it.getById(GAME_ID) } returns game }
    private val binding = mockk<RomMSteamBinding>().also { coEvery { it.recordFor(game) } returns record }
    private val steamGameDao = mockk<RommSteamGameDao>(relaxed = true)
    private val cloudReader = mockk<SteamCloudReader>()
    private val connection = mockk<SteamConnectionManager>()
    private val saveCacheManager = mockk<SaveCacheManager>()
    private val uploader = mockk<SteamSaveBackupUploader>()
    private val cached = SaveCacheEntity(
        id = CACHE_ID,
        gameId = GAME_ID,
        emulatorId = SteamSaveBackupUploader.STEAM_CLOUD_EMULATOR,
        cachedAt = Instant.parse("2026-12-05T10:00:00Z"),
        saveSize = 3L,
        cachePath = "$GAME_ID/20261205_100000/steam-cloud-400.zip"
    )
    private lateinit var cacheFile: File

    private lateinit var service: SteamSaveBackupService

    @Before
    fun setUp() {
        tempDir = createTempDirectory("steam_backup").toFile()
        cacheFile = File(tempDir, "cached.zip").apply { writeBytes(byteArrayOf(1)) }
        every { context.cacheDir } returns File(tempDir, "cache").apply { mkdirs() }
        coEvery { connection.acquire(any()) } returns true
        coEvery { cloudReader.changeNumber(APP_ID) } returns SteamCloudChangeNumberResult.Current(11L)
        coEvery { cloudReader.archive(APP_ID, any()) } answers {
            secondArg<File>().writeBytes(byteArrayOf(1, 2, 3))
            SteamCloudArchiveResult.Archived(changeNumber = 12L, fileCount = 1, totalBytes = 3L)
        }
        coEvery { saveCacheManager.cacheArchive(GAME_ID, any(), any(), any()) } returns
            SaveCacheManager.CacheResult.Created(cached.cachedAt.toEpochMilli(), CACHE_ID)
        coEvery { saveCacheManager.getCacheById(CACHE_ID) } returns cached
        every { saveCacheManager.getCacheFile(cached) } returns cacheFile
        coEvery { uploader.upload(record, cacheFile, cached.cachedAt) } returns true
        service = SteamSaveBackupService(
            context, gameDao, binding, steamGameDao, cloudReader, connection, saveCacheManager, uploader
        )
    }

    @After
    fun tearDown() {
        tempDir.deleteRecursively()
    }

    @Test
    fun `an unchanged change number downloads nothing`() = runTest {
        coEvery { cloudReader.changeNumber(APP_ID) } returns SteamCloudChangeNumberResult.Current(10L)

        assertEquals(SteamBackupOutcome.UNCHANGED, service.backup(GAME_ID, SteamBackupTrigger.SESSION_END))

        coVerify(exactly = 0) { cloudReader.archive(any(), any()) }
        coVerify(exactly = 0) { saveCacheManager.cacheArchive(any(), any(), any(), any()) }
        coVerify(exactly = 0) { steamGameDao.setLastBackupChangeNumber(any(), any(), any()) }
    }

    @Test
    fun `an app with no cloud files stores the change number and caches nothing`() = runTest {
        coEvery { cloudReader.archive(APP_ID, any()) } returns SteamCloudArchiveResult.NothingToBackUp(11L)

        assertEquals(SteamBackupOutcome.NOTHING_TO_BACK_UP, service.backup(GAME_ID, SteamBackupTrigger.LAUNCH))

        coVerify(exactly = 1) { steamGameDao.setLastBackupChangeNumber(OWNER, ROMM_ID, 11L) }
        coVerify(exactly = 0) { saveCacheManager.cacheArchive(any(), any(), any(), any()) }
        coVerify(exactly = 0) { uploader.upload(any(), any(), any()) }
    }

    @Test
    fun `a backup is cached before it is uploaded and the change number is stored last`() = runTest {
        assertEquals(SteamBackupOutcome.BACKED_UP, service.backup(GAME_ID, SteamBackupTrigger.SESSION_END))

        coVerifyOrder {
            cloudReader.archive(APP_ID, any())
            saveCacheManager.cacheArchive(GAME_ID, SteamSaveBackupUploader.STEAM_CLOUD_EMULATOR, any(), "steam-cloud-400.zip")
            uploader.upload(record, cacheFile, cached.cachedAt)
            steamGameDao.setLastBackupChangeNumber(OWNER, ROMM_ID, 12L)
        }
    }

    @Test
    fun `a failed upload keeps the cached backup and leaves the change number for the next check`() = runTest {
        coEvery { uploader.upload(any(), any(), any()) } returns false

        assertEquals(SteamBackupOutcome.UPLOAD_FAILED, service.backup(GAME_ID, SteamBackupTrigger.MANUAL))

        coVerify(exactly = 1) { saveCacheManager.cacheArchive(any(), any(), any(), any()) }
        coVerify(exactly = 0) { saveCacheManager.deleteCachedSave(any()) }
        coVerify(exactly = 0) { steamGameDao.setLastBackupChangeNumber(any(), any(), any()) }
    }

    @Test
    fun `a backup the cache refuses is never uploaded`() = runTest {
        coEvery { saveCacheManager.cacheArchive(any(), any(), any(), any()) } returns SaveCacheManager.CacheResult.Failed

        assertEquals(SteamBackupOutcome.CACHE_FAILED,service.backup(GAME_ID, SteamBackupTrigger.SESSION_END))

        coVerify(exactly = 0) { uploader.upload(any(), any(), any()) }
        coVerify(exactly = 0) { steamGameDao.setLastBackupChangeNumber(any(), any(), any()) }
    }

    @Test
    fun `a failed steam cloud read stores nothing`() = runTest {
        coEvery { cloudReader.archive(APP_ID, any()) } returns SteamCloudFailure.NotConnected

        assertEquals(SteamBackupOutcome.CLOUD_READ_FAILED,service.backup(GAME_ID, SteamBackupTrigger.SESSION_END))

        coVerify(exactly = 0) { saveCacheManager.cacheArchive(any(), any(), any(), any()) }
        coVerify(exactly = 0) { steamGameDao.setLastBackupChangeNumber(any(), any(), any()) }
    }

    @Test
    fun `a game without a record asks nothing of steam`() = runTest {
        coEvery { binding.recordFor(game) } returns null

        assertEquals(SteamBackupOutcome.NOT_BOUND, service.backup(GAME_ID, SteamBackupTrigger.LAUNCH))

        coVerify(exactly = 0) { connection.acquire(any()) }
        coVerify(exactly = 0) { cloudReader.changeNumber(any()) }
    }

    @Test
    fun `no steam connection fails the read before asking steam cloud`() = runTest {
        coEvery { connection.acquire(any()) } returns false

        assertEquals(SteamBackupOutcome.CLOUD_READ_FAILED, service.backup(GAME_ID, SteamBackupTrigger.LAUNCH))

        coVerify(exactly = 1) { connection.acquire(any()) }
        coVerify(exactly = 0) { cloudReader.changeNumber(any()) }
        coVerify(exactly = 0) { cloudReader.archive(any(), any()) }
        coVerify(exactly = 0) { steamGameDao.setLastBackupChangeNumber(any(), any(), any()) }
    }

    @Test
    fun `a steam connection is acquired before steam cloud is read`() = runTest {
        coEvery { connection.acquire(any()) } returns true

        assertEquals(SteamBackupOutcome.BACKED_UP, service.backup(GAME_ID, SteamBackupTrigger.LAUNCH))

        coVerifyOrder {
            connection.acquire(any())
            cloudReader.changeNumber(APP_ID)
            cloudReader.archive(APP_ID, any())
        }
    }

    @Test
    fun `a backup requested while one runs for the game is dropped`() = runTest {
        val started = CompletableDeferred<Unit>()
        val release = CompletableDeferred<Unit>()
        coEvery { cloudReader.archive(APP_ID, any()) } coAnswers {
            started.complete(Unit)
            release.await()
            SteamCloudArchiveResult.NothingToBackUp(11L)
        }

        val first = async { service.backup(GAME_ID, SteamBackupTrigger.SESSION_END) }
        started.await()
        val second = service.backup(GAME_ID, SteamBackupTrigger.MANUAL)
        release.complete(Unit)

        assertEquals(SteamBackupOutcome.BUSY, second)
        assertEquals(SteamBackupOutcome.NOTHING_TO_BACK_UP, first.await())
        coVerify(exactly = 1) { cloudReader.archive(any(), any()) }
    }

    private companion object {
        const val GAME_ID = 1L
        const val ROMM_ID = 70L
        const val OWNER = 5L
        const val APP_ID = 400
        const val CACHE_ID = 5L
    }
}
