package com.nendo.argosy.ui.screens.gamedetail.delegates

import com.nendo.argosy.data.local.dao.SaveSyncDao
import com.nendo.argosy.data.local.entity.SaveCacheEntity
import com.nendo.argosy.data.local.entity.SaveSyncEntity
import com.nendo.argosy.data.repository.ActiveSaveRepository
import com.nendo.argosy.data.repository.SaveCacheManager
import com.nendo.argosy.data.repository.SaveSyncRepository
import com.nendo.argosy.data.sync.SaveVersionKeys
import com.nendo.argosy.data.sync.fixtures.activateCache
import com.nendo.argosy.data.sync.fixtures.getActiveChannel
import com.nendo.argosy.data.sync.fixtures.getActiveRow
import com.nendo.argosy.data.sync.fixtures.getMostRecentInChannel
import com.nendo.argosy.data.sync.fixtures.getMostRecentSave
import com.nendo.argosy.data.sync.fixtures.observeSaveRowsForGame
import com.nendo.argosy.ui.screens.gamedetail.components.SaveSyncStatus
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.Instant

class SaveManagementDelegateStatusTest {

    private val activeSaveRepository = mockk<ActiveSaveRepository>(relaxed = true)
    private val saveCacheManager = mockk<SaveCacheManager>(relaxed = true)
    private val saveSyncDao = mockk<SaveSyncDao>(relaxed = true)
    private val saveSyncRepository = mockk<SaveSyncRepository>(relaxed = true)

    private val delegate = SaveManagementDelegate(
        context = mockk(relaxed = true),
        gameRepository = mockk(relaxed = true),
        activeSaveRepository = activeSaveRepository,
        saveSyncDao = saveSyncDao,
        savePathAuthority = mockk(relaxed = true),
        emulatorResolver = mockk(relaxed = true),
        builtinSaveBase = mockk(relaxed = true),
        saveCacheManager = saveCacheManager,
        saveSyncRepository = saveSyncRepository,
        syncPreferencesRepository = mockk(relaxed = true),
        getUnifiedSavesUseCase = mockk(relaxed = true),
        notificationManager = mockk(relaxed = true),
        retroArchPathResolver = mockk(relaxed = true),
        coreVersionExtractor = mockk(relaxed = true),
        activeVersions = mockk {
            coEvery { of(3) } returns SaveVersionKeys.mainOf(3)
            every { observe(3) } returns flowOf(SaveVersionKeys.mainOf(3))
        },
        versionNames = mockk { coEvery { nameOf(any()) } returns null },
        saveChannelDelegate = mockk(relaxed = true)
    )

    @Test
    fun `a channel switch activates that channel's own newest row even when another channel shares its time`() = runBlocking {
        val sharedTime = Instant.parse("2026-10-05T20:45:55Z")
        val mainGame = SaveCacheEntity(
            id = 41, gameId = 3, emulatorId = "argosy", cachedAt = sharedTime,
            saveSize = 1, cachePath = "x", channelName = "Main Game"
        )
        coEvery { saveCacheManager.getMostRecentInChannel(3, "Main Game") } returns mainGame
        coEvery { activeSaveRepository.getActiveRow(3) } returns mainGame.copy(id = 40, channelName = "Other")

        delegate.loadSaveStatusInfo(3, "argosy", "Main Game", activeSaveTimestamp = null, includeServer = false)

        coVerify { activeSaveRepository.activateCache(3, 41) }
    }

    @Test
    fun `a status load with no chosen time leaves the channel's active save in place`() = runBlocking {
        listOf(null, "Main Game").forEach { channel ->
            val picked = SaveCacheEntity(
                id = 382, gameId = 3, emulatorId = "argosy", cachedAt = Instant.parse("2026-12-10T00:00:00Z"),
                saveSize = 1, cachePath = "x", channelName = channel
            )
            val newer = picked.copy(id = 386, cachedAt = picked.cachedAt.plusSeconds(60))
            coEvery { saveCacheManager.getMostRecentSave(3) } returns newer
            coEvery { saveCacheManager.getMostRecentInChannel(3, any()) } returns newer
            coEvery { activeSaveRepository.getActiveRow(3) } returns picked

            val info = delegate.loadSaveStatusInfo(3, "argosy", channel, activeSaveTimestamp = null, includeServer = false)

            assertEquals(picked.cachedAt.toEpochMilli(), info?.activeSaveTimestamp)
        }
        coVerify(exactly = 0) { activeSaveRepository.activateCache(any(), any()) }
    }

    @Test
    fun `an open page follows the upload from pending to synced`() = runBlocking {
        val pending = SaveSyncEntity(
            id = 1, gameId = 3, rommId = 30, emulatorId = "argosy", channelName = "autosave",
            syncStatus = SaveSyncEntity.STATUS_PENDING_UPLOAD
        )
        val synced = pending.copy(syncStatus = SaveSyncEntity.STATUS_SYNCED)
        coEvery { activeSaveRepository.getActiveChannel(3) } returns null
        coEvery { activeSaveRepository.getActiveRow(3) } returns null
        coEvery { saveCacheManager.getMostRecentSave(3) } returns null
        coEvery { saveSyncDao.getByGameEmulatorAndChannel(3, 0L, "argosy", "autosave", any()) } returnsMany listOf(pending, synced)
        coEvery { saveSyncRepository.observeSaveRowsForGame(3) } returns
            flowOf(emptyList(), listOf(pending), listOf(synced))

        val shown = delegate.observeSaveStatusInfo(3, "argosy").toList().map { it?.status }

        assertEquals(listOf(SaveSyncStatus.PENDING_UPLOAD, SaveSyncStatus.SYNCED), shown)
    }

    @Test
    fun `a game with no active save gets its newest one`() = runBlocking {
        val newest = SaveCacheEntity(
            id = 41, gameId = 3, emulatorId = "argosy", cachedAt = Instant.parse("2026-12-10T00:00:00Z"),
            saveSize = 1, cachePath = "x", channelName = null
        )
        coEvery { saveCacheManager.getMostRecentSave(3) } returns newest
        coEvery { activeSaveRepository.getActiveRow(3) } returns null

        delegate.loadSaveStatusInfo(3, "argosy", null, activeSaveTimestamp = null, includeServer = false)

        coVerify { activeSaveRepository.activateCache(3, 41) }
    }
}
