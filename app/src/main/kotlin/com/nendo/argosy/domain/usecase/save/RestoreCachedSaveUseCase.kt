package com.nendo.argosy.domain.usecase.save

import android.util.Log
import com.nendo.argosy.data.emulator.EmulatorResolver
import com.nendo.argosy.data.repository.SaveCacheManager
import com.nendo.argosy.data.repository.SaveSyncRepository
import com.nendo.argosy.data.repository.SaveSyncResult
import com.nendo.argosy.data.sync.SaveVersion
import com.nendo.argosy.data.sync.VersionFileResolver
import com.nendo.argosy.domain.model.UnifiedSaveEntry
import javax.inject.Inject

/**
 * Why [RestoreCachedSaveUseCase] could not put a cached or server save back into play.
 */
sealed class RestoreCachedSaveFailureReason {
    data object GameNotFound : RestoreCachedSaveFailureReason()
    data object NoLocalCopy : RestoreCachedSaveFailureReason()
    data object SaveLocationUnresolved : RestoreCachedSaveFailureReason()
    data object ClearExistingSaveFailed : RestoreCachedSaveFailureReason()
    data object NoLocalCacheId : RestoreCachedSaveFailureReason()
    data object NoServerSaveId : RestoreCachedSaveFailureReason()
    data object RestoreFailed : RestoreCachedSaveFailureReason()
}

class RestoreCachedSaveUseCase @Inject constructor(
    private val saveCacheManager: SaveCacheManager,
    private val saveSyncRepository: SaveSyncRepository,
    private val versionFiles: VersionFileResolver,
    private val activeSaveRepository: com.nendo.argosy.data.repository.ActiveSaveRepository,
    private val emulatorResolver: EmulatorResolver
) {
    private val TAG = "RestoreCachedSaveUseCase"

    sealed class Result {
        data object Restored : Result()
        data object RestoredAndSynced : Result()
        data class Error(val reason: RestoreCachedSaveFailureReason) : Result()
    }

    suspend operator fun invoke(
        entry: UnifiedSaveEntry,
        version: SaveVersion,
        emulatorId: String,
        syncToServer: Boolean
    ): Result {
        val gameId = version.gameId
        val file = versionFiles.resolve(version)
            ?: return Result.Error(RestoreCachedSaveFailureReason.GameNotFound)
        val game = file.game
        if (!game.runsOnThisDevice) {
            Log.d(TAG, "Skipping restore: game $gameId has no local ROM")
            return Result.Error(RestoreCachedSaveFailureReason.NoLocalCopy)
        }

        val emulatorPackage = emulatorResolver.getEmulatorPackageForGame(gameId, game.platformId, game.platformSlug)
        val coreName = saveSyncRepository.resolveCoreForGame(gameId)

        val targetPath = saveSyncRepository.discoverSavePath(
            file, emulatorId, coreName, emulatorPackage
        ) ?: saveSyncRepository.constructSavePath(
            file, emulatorId, coreName,
            folderShaped = entry.serverFileName?.endsWith(".zip", ignoreCase = true),
            emulatorPackage = emulatorPackage
        ) ?: return Result.Error(RestoreCachedSaveFailureReason.SaveLocationUnresolved)

        val restoredCacheId = when (entry.source) {
            UnifiedSaveEntry.Source.LOCAL,
            UnifiedSaveEntry.Source.BOTH -> entry.localCacheId
                ?: return Result.Error(RestoreCachedSaveFailureReason.NoLocalCacheId)
            UnifiedSaveEntry.Source.SERVER -> {
                val serverSaveId = entry.serverSaveId
                    ?: return Result.Error(RestoreCachedSaveFailureReason.NoServerSaveId)
                saveSyncRepository.downloadToCache(serverSaveId, version, entry.channelName)
                    ?: return Result.Error(RestoreCachedSaveFailureReason.RestoreFailed)
            }
        }

        if (!saveCacheManager.protectBeforeOverwrite(version, emulatorId, targetPath)) {
            return Result.Error(RestoreCachedSaveFailureReason.ClearExistingSaveFailed)
        }

        val archiveRoots = saveCacheManager.archiveRootNames(restoredCacheId)
        if (!saveSyncRepository.clearSavesBeforeRestore(targetPath, game.platformSlug, file.lookupId, archiveRoots, version, emulatorId)) {
            return Result.Error(RestoreCachedSaveFailureReason.ClearExistingSaveFailed)
        }

        if (!saveCacheManager.restoreSave(restoredCacheId, targetPath, emulatorId)) {
            return Result.Error(RestoreCachedSaveFailureReason.RestoreFailed)
        }

        val restoredContentHash = saveCacheManager.getCacheById(restoredCacheId)?.contentHash
            ?: saveCacheManager.calculateLocalSaveHash(targetPath, version, emulatorId)

        val targetChannel = entry.channelName
            ?: com.nendo.argosy.data.repository.SaveSyncApiClient.AUTOSAVE_SLOT_NAME
        activeSaveRepository.activateCache(version, restoredCacheId)

        if (game.rommId != null) {
            saveSyncRepository.markRestored(
                version = version,
                rommId = game.rommId,
                emulatorId = emulatorId,
                channelName = targetChannel,
                localPath = targetPath,
                rommSaveId = entry.serverSaveId,
                serverTimestamp = entry.timestamp,
                contentHash = restoredContentHash
            )
        }

        if (entry.serverSaveId != null) {
            saveSyncRepository.confirmOrQueueDeviceSync(version, entry.serverSaveId)
        }

        if (syncToServer && game.rommId != null) {
            return when (val uploadResult = saveSyncRepository.uploadSave(version, emulatorId, targetChannel)) {
                is SaveSyncResult.Success -> Result.RestoredAndSynced
                is SaveSyncResult.Error -> {
                    Log.w(TAG, "Restored but failed to sync: ${uploadResult.message}")
                    Result.Restored
                }
                else -> Result.Restored
            }
        }

        return Result.Restored
    }

    suspend fun clearActiveSave(version: SaveVersion, emulatorId: String): Boolean {
        val file = versionFiles.resolve(version) ?: return true
        val game = file.game
        if (!game.runsOnThisDevice) return true
        val emulatorPackage = emulatorResolver.getEmulatorPackageForGame(
            game.id, game.platformId, game.platformSlug
        )
        val coreName = saveSyncRepository.resolveCoreForGame(game.id)
        val targetPath = saveSyncRepository.discoverSavePath(
            file, emulatorId, coreName, emulatorPackage
        ) ?: return true
        return saveSyncRepository.clearSavesForTitle(targetPath, game.platformSlug, file.lookupId, version, emulatorId)
    }
}
