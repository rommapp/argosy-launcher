package com.nendo.argosy.domain.usecase.game

import com.nendo.argosy.data.repository.ActiveSaveRepository
import com.nendo.argosy.data.repository.HardcoreResolutionChoice
import com.nendo.argosy.data.repository.SaveCacheManager
import com.nendo.argosy.data.repository.SaveSyncRepository
import com.nendo.argosy.data.repository.SaveSyncResult
import com.nendo.argosy.data.sync.SaveVersion
import com.nendo.argosy.domain.model.SnapshotConflictChoice
import com.nendo.argosy.domain.model.SyncProgress
import com.nendo.argosy.domain.usecase.savechannel.ResolveSnapshotConflictUseCase
import com.nendo.argosy.util.Logger
import javax.inject.Inject

enum class LocalModifiedChoice { KEEP_LOCAL, RESTORE_SELECTED, LAUNCH_WITHOUT_SYNC }

/**
 * A save question [LaunchWithSyncUseCase] raised before a launch, with the player's answer.
 */
sealed interface LaunchSaveAnswer {
    data class Hardcore(
        val conflict: SyncProgress.HardcoreConflict,
        val choice: HardcoreResolutionChoice
    ) : LaunchSaveAnswer

    data class Snapshot(
        val conflict: SyncProgress.LocalModified,
        val choice: SnapshotConflictChoice
    ) : LaunchSaveAnswer

    data class LocalModified(
        val conflict: SyncProgress.LocalModified,
        val choice: LocalModifiedChoice
    ) : LaunchSaveAnswer
}

/**
 * Puts the save the player chose in place before the game starts. Keeping the local save caches it
 * and uploads it over the server's; restoring the server's keeps a rollback copy of the local one.
 */
class ResolveLaunchSaveConflictUseCase @Inject constructor(
    private val saveSyncRepository: SaveSyncRepository,
    private val saveCacheManager: SaveCacheManager,
    private val activeSaveRepository: ActiveSaveRepository,
    private val resolveSnapshotConflict: ResolveSnapshotConflictUseCase
) {
    suspend operator fun invoke(version: SaveVersion, emulatorId: String?, answer: LaunchSaveAnswer) {
        when (answer) {
            is LaunchSaveAnswer.Hardcore -> resolveHardcore(version, answer)
            is LaunchSaveAnswer.Snapshot -> if (emulatorId != null) {
                resolveSnapshotConflict(version, emulatorId, answer.conflict.channelName, answer.choice)
            }
            is LaunchSaveAnswer.LocalModified -> when (answer.choice) {
                LocalModifiedChoice.KEEP_LOCAL ->
                    if (emulatorId != null) keepLocal(version, emulatorId, answer.conflict)
                LocalModifiedChoice.RESTORE_SELECTED ->
                    if (emulatorId != null) restoreServer(version, emulatorId, answer.conflict)
                LocalModifiedChoice.LAUNCH_WITHOUT_SYNC ->
                    Logger.debug(TAG, "gameId=${version.gameId} launches with the save on disk; nothing uploaded")
            }
        }
    }

    private suspend fun resolveHardcore(version: SaveVersion, answer: LaunchSaveAnswer.Hardcore) {
        val conflict = answer.conflict
        val result = saveSyncRepository.resolveHardcoreConflict(
            version,
            SaveSyncResult.NeedsHardcoreResolution(
                tempFilePath = conflict.tempFilePath,
                unitName = conflict.unitName,
                gameId = conflict.gameId,
                gameName = conflict.gameName,
                emulatorId = conflict.emulatorId,
                targetPath = conflict.targetPath,
                isFolderBased = conflict.isFolderBased,
                channelName = conflict.channelName
            ),
            answer.choice
        )
        Logger.debug(TAG, "gameId=${conflict.gameId} hardcore conflict ${answer.choice} -> $result")
    }

    private suspend fun keepLocal(version: SaveVersion, emulatorId: String, conflict: SyncProgress.LocalModified) {
        val cached = saveCacheManager.cacheCurrentSave(
            version = version,
            emulatorId = emulatorId,
            savePath = conflict.localSavePath,
            channelName = conflict.channelName
        )
        if (cached is SaveCacheManager.CacheResult.Created) {
            activeSaveRepository.activateCache(version, cached.cacheId)
        }
        activeSaveRepository.setActiveSaveApplied(version, true)
        val uploaded = saveSyncRepository.uploadSave(
            version = version,
            emulatorId = emulatorId,
            channelName = conflict.channelName,
            forceOverwrite = true
        )
        Logger.debug(TAG, "gameId=${version.gameId} kept the local save | cache=$cached upload=$uploaded")
    }

    private suspend fun restoreServer(version: SaveVersion, emulatorId: String, conflict: SyncProgress.LocalModified) {
        saveCacheManager.cacheAsRollback(version, emulatorId, conflict.localSavePath)
        val downloaded = saveSyncRepository.downloadSave(
            version, emulatorId, conflict.channelName,
            knownServerSaveId = conflict.serverSaveId
        )
        activeSaveRepository.setActiveSaveApplied(version, true)
        Logger.debug(TAG, "gameId=${version.gameId} restored the selected save | download=$downloaded")
    }

    private companion object {
        const val TAG = "ResolveLaunchSaveConflict"
    }
}
