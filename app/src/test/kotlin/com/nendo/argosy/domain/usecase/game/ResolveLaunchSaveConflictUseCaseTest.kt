package com.nendo.argosy.domain.usecase.game

import com.nendo.argosy.data.repository.ActiveSaveRepository
import com.nendo.argosy.data.repository.HardcoreResolutionChoice
import com.nendo.argosy.data.repository.SaveCacheManager
import com.nendo.argosy.data.repository.SaveSyncRepository
import com.nendo.argosy.data.repository.SaveSyncResult
import com.nendo.argosy.data.sync.fixtures.activateCache
import com.nendo.argosy.data.sync.fixtures.cacheAsRollback
import com.nendo.argosy.data.sync.fixtures.cacheCurrentSave
import com.nendo.argosy.data.sync.fixtures.downloadSave
import com.nendo.argosy.data.sync.fixtures.invoke
import com.nendo.argosy.data.sync.fixtures.resolveHardcoreConflict
import com.nendo.argosy.data.sync.fixtures.setActiveSaveApplied
import com.nendo.argosy.data.sync.fixtures.uploadSave
import com.nendo.argosy.domain.model.SnapshotConflictChoice
import com.nendo.argosy.domain.model.SyncProgress
import com.nendo.argosy.domain.usecase.savechannel.ResolveSnapshotConflictUseCase
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.coVerifyOrder
import io.mockk.confirmVerified
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.Test

class ResolveLaunchSaveConflictUseCaseTest {

    private val saveSyncRepository = mockk<SaveSyncRepository>(relaxed = true)
    private val saveCacheManager = mockk<SaveCacheManager>(relaxed = true)
    private val activeSaveRepository = mockk<ActiveSaveRepository>(relaxed = true)
    private val resolveSnapshotConflict = mockk<ResolveSnapshotConflictUseCase>(relaxed = true)
    private val resolve = ResolveLaunchSaveConflictUseCase(
        saveSyncRepository,
        saveCacheManager,
        activeSaveRepository,
        resolveSnapshotConflict
    )

    private val localModified = SyncProgress.LocalModified(GAME, "/saves/game.srm", "Channel", serverSaveId = 77L)

    private fun confirmNothingElse() =
        confirmVerified(saveSyncRepository, saveCacheManager, activeSaveRepository, resolveSnapshotConflict)

    @Test
    fun `keeping the local save caches it, makes it active and uploads it over the server's`() = runTest {
        coEvery { saveCacheManager.cacheCurrentSave(GAME, EMULATOR, "/saves/game.srm", "Channel") } returns
            SaveCacheManager.CacheResult.Created(timestamp = 1L, cacheId = 5L)

        resolve(GAME, EMULATOR, LaunchSaveAnswer.LocalModified(localModified, LocalModifiedChoice.KEEP_LOCAL))

        coVerifyOrder {
            saveCacheManager.cacheCurrentSave(GAME, EMULATOR, "/saves/game.srm", "Channel")
            activeSaveRepository.activateCache(GAME, 5L)
            activeSaveRepository.setActiveSaveApplied(GAME, true)
            saveSyncRepository.uploadSave(GAME, EMULATOR, "Channel", forceOverwrite = true)
        }
        confirmNothingElse()
    }

    @Test
    fun `a local save that could not be cached still uploads and activates no cache row`() = runTest {
        coEvery { saveCacheManager.cacheCurrentSave(any(), any(), any(), any()) } returns SaveCacheManager.CacheResult.Failed

        resolve(GAME, EMULATOR, LaunchSaveAnswer.LocalModified(localModified, LocalModifiedChoice.KEEP_LOCAL))

        coVerify(exactly = 0) { activeSaveRepository.activateCache(any(), any()) }
        coVerify(exactly = 1) { saveSyncRepository.uploadSave(GAME, EMULATOR, "Channel", forceOverwrite = true) }
    }

    @Test
    fun `restoring the server save backs up the local one before the download`() = runTest {
        resolve(GAME, EMULATOR, LaunchSaveAnswer.LocalModified(localModified, LocalModifiedChoice.RESTORE_SELECTED))

        coVerifyOrder {
            saveCacheManager.cacheAsRollback(GAME, EMULATOR, "/saves/game.srm")
            saveSyncRepository.downloadSave(GAME, EMULATOR, "Channel", knownServerSaveId = 77L)
            activeSaveRepository.setActiveSaveApplied(GAME, true)
        }
        confirmNothingElse()
    }

    @Test
    fun `launching without sync touches no save`() = runTest {
        resolve(GAME, EMULATOR, LaunchSaveAnswer.LocalModified(localModified, LocalModifiedChoice.LAUNCH_WITHOUT_SYNC))

        confirmNothingElse()
    }

    @Test
    fun `without an emulator id no local or snapshot answer touches a save`() = runTest {
        LocalModifiedChoice.entries.forEach { resolve(GAME, null, LaunchSaveAnswer.LocalModified(localModified, it)) }
        SnapshotConflictChoice.entries.forEach { resolve(GAME, null, LaunchSaveAnswer.Snapshot(localModified, it)) }

        confirmNothingElse()
    }

    @Test
    fun `a snapshot answer goes to the snapshot use case with the conflict's channel`() = runTest {
        SnapshotConflictChoice.entries.forEach { choice ->
            resolve(GAME, EMULATOR, LaunchSaveAnswer.Snapshot(localModified, choice))

            coVerify(exactly = 1) { resolveSnapshotConflict(GAME, EMULATOR, "Channel", choice) }
        }
        confirmNothingElse()
    }

    @Test
    fun `a hardcore answer hands the downloaded file and the choice to the repository`() = runTest {
        val conflict = SyncProgress.HardcoreConflict(
            gameId = GAME,
            gameName = "Game",
            tempFilePath = "/tmp/save",
            unitName = "unit",
            emulatorId = EMULATOR,
            targetPath = "/saves/game.srm",
            isFolderBased = true,
            channelName = "Channel"
        )
        val resolution = SaveSyncResult.NeedsHardcoreResolution(
            tempFilePath = "/tmp/save",
            unitName = "unit",
            gameId = GAME,
            gameName = "Game",
            emulatorId = EMULATOR,
            targetPath = "/saves/game.srm",
            isFolderBased = true,
            channelName = "Channel"
        )

        HardcoreResolutionChoice.entries.forEach { choice ->
            resolve(GAME, EMULATOR, LaunchSaveAnswer.Hardcore(conflict, choice))

            coVerify(exactly = 1) { saveSyncRepository.resolveHardcoreConflict(resolution, choice) }
        }
        confirmNothingElse()
    }

    private companion object {
        const val GAME = 9L
        const val EMULATOR = "argosy"
    }
}
