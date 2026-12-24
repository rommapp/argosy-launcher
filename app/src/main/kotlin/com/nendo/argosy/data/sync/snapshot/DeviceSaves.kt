package com.nendo.argosy.data.sync.snapshot

import com.nendo.argosy.data.emulator.EmulatorResolver
import com.nendo.argosy.data.emulator.SavePathRegistry
import com.nendo.argosy.data.local.dao.SaveSyncDao
import com.nendo.argosy.data.local.entity.SaveSyncEntity
import com.nendo.argosy.data.preferences.SyncPreferencesRepository
import com.nendo.argosy.data.repository.ActiveSaveRepository
import com.nendo.argosy.data.repository.SaveCacheManager
import com.nendo.argosy.data.repository.SaveSyncApiClient
import com.nendo.argosy.data.sync.SaveVersion
import com.nendo.argosy.data.sync.VersionFile
import com.nendo.argosy.data.sync.platform.SigilSaveHandler
import com.nendo.argosy.util.Logger
import dagger.Lazy
import javax.inject.Inject

/**
 * The save one emulator has for a version on this device, and its way back after a change that
 * could not be finished.
 */
class DeviceSaves @Inject constructor(
    private val sigilSaveHandler: SigilSaveHandler,
    private val saveCacheManager: Lazy<SaveCacheManager>,
    private val apiClient: Lazy<SaveSyncApiClient>,
    private val saveSyncDao: SaveSyncDao,
    private val activeSaveRepository: ActiveSaveRepository,
    private val emulatorResolver: EmulatorResolver,
    private val syncPreferencesRepository: SyncPreferencesRepository
) {
    class Checkpoint internal constructor(
        internal val version: SaveVersion,
        internal val file: VersionFile,
        internal val emulatorId: String,
        internal val syncKey: String,
        internal val save: KeptSave?,
        internal val record: SaveSyncEntity?,
        val active: ActiveSaveRepository.Point
    )

    internal class KeptSave(val cacheId: Long, val path: String, val hash: String?)

    /**
     * Keeps the save on this device in its history and notes what is active. Null when that save
     * exists and could not be kept.
     */
    suspend fun checkpoint(version: SaveVersion, file: VersionFile, emulatorId: String, channelName: String?): Checkpoint? {
        val cache = saveCacheManager.get()
        val path = savePathOf(version, file, emulatorId)
        val cacheId = when (val kept = path?.let { cache.keepBeforeOverwrite(version, emulatorId, it) }) {
            null, SaveCacheManager.CacheResult.Absent -> null
            SaveCacheManager.CacheResult.Failed -> return null
            is SaveCacheManager.CacheResult.Created -> kept.cacheId
            is SaveCacheManager.CacheResult.Duplicate -> kept.cacheId
        }
        val save = if (path != null && cacheId != null) {
            KeptSave(cacheId, path, cache.calculateLocalSaveHash(path, version, emulatorId))
        } else {
            null
        }
        val syncKey = SaveSyncApiClient.syncKeyOf(channelName)
        return Checkpoint(
            version = version,
            file = file,
            emulatorId = emulatorId,
            syncKey = syncKey,
            save = save,
            record = recordOf(version, emulatorId, syncKey),
            active = activeSaveRepository.pointOf(version)
        )
    }

    /**
     * Puts the save of [checkpoint] back, on disk and as the active one. True when it is on disk.
     */
    suspend fun goBack(checkpoint: Checkpoint): Boolean {
        val isBack = checkpoint.save?.let { putBack(checkpoint, it) } ?: takeAway(checkpoint)
        if (!isBack) {
            Logger.error(TAG, "[SaveSync] SNAPSHOT gameId=${checkpoint.version.gameId} | the save before could not be put back, it is in the history as cache id=${checkpoint.save?.cacheId}")
        }
        val written = recordOf(checkpoint.version, checkpoint.emulatorId, checkpoint.syncKey)
        when {
            written == checkpoint.record -> Unit
            checkpoint.record != null -> saveSyncDao.upsert(checkpoint.record)
            written != null -> saveSyncDao.deleteById(written.id)
        }
        activeSaveRepository.returnToSaveOf(checkpoint.version, checkpoint.active)
        return isBack
    }

    suspend fun discoverSavePath(file: VersionFile, emulatorId: String): String? {
        val game = file.game
        val client = apiClient.get()
        return client.discoverSavePath(
            file = file,
            emulatorId = emulatorId,
            coreName = client.resolveCoreForGame(game, emulatorId),
            emulatorPackage = emulatorResolver.getEmulatorPackageForGame(game.id, game.platformId, game.platformSlug)
        )
    }

    private suspend fun savePathOf(version: SaveVersion, file: VersionFile, emulatorId: String): String? {
        val slug = file.game.platformSlug
        val config = SavePathRegistry.getConfigForPlatform(emulatorId, slug)
        return if (apiClient.get().isSigilRoutedFor(version, config, slug, emulatorId)) {
            sigilSaveHandler.route(version, emulatorId)?.root
        } else {
            discoverSavePath(file, emulatorId)
        }
    }

    private suspend fun putBack(checkpoint: Checkpoint, save: KeptSave): Boolean {
        val cache = saveCacheManager.get()
        suspend fun isAsBefore() = save.hash != null &&
            cache.calculateLocalSaveHash(save.path, checkpoint.version, checkpoint.emulatorId) == save.hash
        if (isAsBefore()) return true
        val isRestored = cache.restoreSave(save.cacheId, save.path, checkpoint.emulatorId)
        if (isRestored && (save.hash == null || isAsBefore())) return true
        val game = checkpoint.file.game
        apiClient.get().clearSavesBeforeRestore(
            save.path, game.platformSlug, checkpoint.file.lookupId, cache.archiveRootNames(save.cacheId), checkpoint.version, checkpoint.emulatorId
        )
        return cache.restoreSave(save.cacheId, save.path, checkpoint.emulatorId)
    }

    private suspend fun takeAway(checkpoint: Checkpoint): Boolean {
        val path = savePathOf(checkpoint.version, checkpoint.file, checkpoint.emulatorId) ?: return true
        val kept = saveCacheManager.get().keepBeforeOverwrite(checkpoint.version, checkpoint.emulatorId, path)
        if (kept == SaveCacheManager.CacheResult.Absent) return true
        if (!kept.success) return false
        return apiClient.get().clearSavesForTitle(
            path, checkpoint.file.game.platformSlug, checkpoint.file.lookupId, checkpoint.version, checkpoint.emulatorId
        )
    }

    private suspend fun recordOf(version: SaveVersion, emulatorId: String, syncKey: String): SaveSyncEntity? =
        saveSyncDao.getByGameEmulatorAndChannel(
            version.gameId, version.romFileId, emulatorId, syncKey, syncPreferencesRepository.getRommUserId()
        )

    private companion object {
        const val TAG = "DeviceSaves"
    }
}
