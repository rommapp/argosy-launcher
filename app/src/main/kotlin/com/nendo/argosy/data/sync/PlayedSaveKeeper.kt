package com.nendo.argosy.data.sync

import com.nendo.argosy.data.emulator.EmulatorRegistry
import com.nendo.argosy.data.local.dao.SnapshotChannelDao
import com.nendo.argosy.data.local.entity.GameEntity
import com.nendo.argosy.data.repository.ActiveSaveRepository
import com.nendo.argosy.data.repository.SaveCacheManager
import dagger.Lazy
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class PlayedSaveKeeper @Inject constructor(
    private val saveCacheManager: Lazy<SaveCacheManager>,
    private val activeSaveRepository: ActiveSaveRepository,
    private val snapshotChannelDao: SnapshotChannelDao,
    private val versionFiles: VersionFileResolver
) {
    /**
     * Caches the built-in save at [path] and makes it the active save of [game]'s main file. A
     * hardcore save in play stays the active one.
     */
    suspend fun activate(game: GameEntity, path: String) {
        val version = SaveVersionKeys.mainOf(game.id)
        if (activeSaveRepository.getActiveRow(version)?.isHardcore == true) return
        val cached = saveCacheManager.get().cacheCurrentSave(
            version = version,
            emulatorId = EmulatorRegistry.BUILTIN_ID,
            savePath = path,
            channelName = activeSaveRepository.getActiveChannel(version)
        )
        val cacheId = when (cached) {
            is SaveCacheManager.CacheResult.Created -> cached.cacheId
            is SaveCacheManager.CacheResult.Duplicate -> cached.cacheId
            else -> error("could not cache the save at $path")
        }
        activeSaveRepository.activateCache(version, cacheId)
    }

    /**
     * Forgets what [game]'s main file last synced. The next sync asks which save to keep when the
     * two differ.
     */
    suspend fun forgetSynced(game: GameEntity) {
        val others = versionFiles.otherRomFileIds(game)
        if (others.isEmpty()) snapshotChannelDao.deleteAllForGame(game.id)
        else snapshotChannelDao.deleteForGameExcept(game.id, others)
    }

    suspend fun protect(game: GameEntity, path: String): Boolean =
        saveCacheManager.get().protectBeforeOverwrite(SaveVersionKeys.mainOf(game.id), EmulatorRegistry.BUILTIN_ID, path)
}
