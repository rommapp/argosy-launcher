package com.nendo.argosy.domain.usecase.savechannel

import com.nendo.argosy.data.local.entity.SaveCacheEntity
import com.nendo.argosy.data.repository.ActiveSaveRepository
import com.nendo.argosy.data.repository.SaveCacheManager
import com.nendo.argosy.data.repository.SaveSyncApiClient
import com.nendo.argosy.data.sync.SaveVersion
import com.nendo.argosy.data.sync.snapshot.SnapshotActionResult
import com.nendo.argosy.data.sync.snapshot.SnapshotFailure
import com.nendo.argosy.data.sync.VersionFileResolver
import com.nendo.argosy.data.sync.version
import com.nendo.argosy.domain.model.UnifiedSaveEntry
import com.nendo.argosy.domain.usecase.save.RestoreCachedSaveUseCase
import com.nendo.argosy.util.Logger
import javax.inject.Inject

/**
 * Puts a save from this device's history back into play, on the game's active channel or on the
 * save's own. The save it replaces is kept in the history first, and the next sync sends the
 * restored one on top.
 */
class UseLocalSaveCopyUseCase @Inject constructor(
    private val saveCacheManager: SaveCacheManager,
    private val activeSaveRepository: ActiveSaveRepository,
    private val restoreCachedSave: RestoreCachedSaveUseCase,
    private val versionFiles: VersionFileResolver,
    private val activateSaveChannel: ActivateSaveChannelUseCase
) {
    suspend operator fun invoke(
        version: SaveVersion,
        emulatorId: String,
        cacheId: Long,
        keepsItsChannel: Boolean = false
    ): SnapshotActionResult {
        val gameId = version.gameId
        val row = saveCacheManager.getCacheById(cacheId)?.takeIf { versionFiles.areSame(it.version, version) }
            ?: return SnapshotActionResult.Failed(SnapshotFailure.NOT_FOUND)
        val inPlay = activeSaveRepository.getActiveChannel(version)
        val channel = if (keepsItsChannel && !row.isRollback) row.channelName else inPlay
        val played = if (row.belongsTo(channel)) {
            row
        } else {
            saveCacheManager.copyToChannel(row.id, channel ?: SaveSyncApiClient.AUTOSAVE_SLOT_NAME)
                ?.let { saveCacheManager.getCacheById(it) }
                ?: return SnapshotActionResult.Failed(SnapshotFailure.UNKNOWN)
        }
        val entry = UnifiedSaveEntry(
            localCacheId = played.id,
            timestamp = played.cachedAt,
            size = played.saveSize,
            channelName = channel,
            source = UnifiedSaveEntry.Source.LOCAL,
            serverFileName = saveCacheManager.getCacheFile(played).name,
            isHardcore = played.isHardcore
        )
        val result = restoreCachedSave(entry, version, emulatorId, syncToServer = false)
        if (result is RestoreCachedSaveUseCase.Result.Error) {
            Logger.warn(TAG, "[SaveSync] RESTORE gameId=$gameId | local save ${row.id} not restored: ${result.reason}")
            if (played.id != row.id) saveCacheManager.deleteCachedSave(played.id)
            return SnapshotActionResult.Failed(SnapshotFailure.UNKNOWN)
        }
        if (SaveSyncApiClient.syncKeyOf(channel) != SaveSyncApiClient.syncKeyOf(inPlay)) {
            activateSaveChannel(version, channel)
            activeSaveRepository.activateCache(version, played.id)
        }
        activeSaveRepository.setActiveSaveApplied(version, true)
        Logger.info(TAG, "[SaveSync] RESTORE gameId=$gameId | local save ${row.id} restored to ${channel ?: "the default channel"} as ${played.id}")
        return SnapshotActionResult.Done
    }

    private fun SaveCacheEntity.belongsTo(channel: String?): Boolean =
        isHardcore || (!isRollback && SaveSyncApiClient.syncKeyOf(channelName) == SaveSyncApiClient.syncKeyOf(channel))

    private companion object {
        const val TAG = "UseLocalSaveCopy"
    }
}
