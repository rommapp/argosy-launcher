package com.nendo.argosy.data.repository

import com.nendo.argosy.data.local.dao.SaveCacheDao
import com.nendo.argosy.data.local.dao.SaveChannelDao
import com.nendo.argosy.data.local.entity.SaveCacheEntity
import com.nendo.argosy.data.preferences.SyncPreferencesRepository
import com.nendo.argosy.data.sync.SaveVersionKeys.Companion.MAIN_FILE
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

/**
 * The save a game's main file resumes from, for the signed-in RomM account: a `save_cache` row whose
 * `channelName` is the channel and whose `cachedAt` is the restore point. The slot registry answers
 * for an empty slot.
 */
@Singleton
class ActiveSaveRepository @Inject constructor(
    private val saveCacheDao: SaveCacheDao,
    private val saveChannelDao: SaveChannelDao,
    private val syncPreferencesRepository: SyncPreferencesRepository
) {
    suspend fun activeOwnerId(): Long? = syncPreferencesRepository.getRommUserId()

    suspend fun getActiveRow(gameId: Long): SaveCacheEntity? =
        saveCacheDao.getActive(gameId, MAIN_FILE, activeOwnerId())

    suspend fun getActiveChannel(gameId: Long): String? =
        getActiveRow(gameId)?.channelName
            ?: saveChannelDao.getActiveChannel(gameId, MAIN_FILE, activeOwnerId())

    suspend fun getActiveTimestamp(gameId: Long): Long? =
        getActiveRow(gameId)?.cachedAt?.toEpochMilli()

    suspend fun isActiveSaveApplied(gameId: Long): Boolean =
        saveCacheDao.hasActiveSaveApplied(gameId, MAIN_FILE, activeOwnerId())

    suspend fun getPendingDeviceSyncSaveId(gameId: Long): Long? =
        getActiveRow(gameId)?.pendingDeviceSyncSaveId

    /**
     * Re-emits whenever the active row changes or its own contents change, which covers both a
     * different save becoming active and the active save's timestamp being rewritten by a sync.
     */
    fun observeActiveRow(gameId: Long): Flow<SaveCacheEntity?> = flow {
        val ownerUserId = activeOwnerId()
        emitAll(saveCacheDao.observeActive(gameId, MAIN_FILE, ownerUserId).map { it.firstOrNull() }.distinctUntilChanged())
    }

    /**
     * False when [cacheId] belongs to another owner, in which case nothing is activated.
     */
    suspend fun activateCache(gameId: Long, cacheId: Long): Boolean =
        saveCacheDao.setActiveRow(gameId, MAIN_FILE, activeOwnerId(), cacheId)

    suspend fun activateChannel(gameId: Long, channelName: String?): Boolean {
        val ownerUserId = activeOwnerId()
        saveChannelDao.setActive(gameId, MAIN_FILE, channelName, ownerUserId)
        val cacheId = saveCacheDao.getNewestIdInChannelForOwner(gameId, MAIN_FILE, ownerUserId, channelName)
        if (cacheId == null) {
            SaveSyncApiClient.namedChannelOrNull(channelName)?.let {
                saveChannelDao.registerAndActivate(gameId, MAIN_FILE, it, ownerUserId)
            }
            saveCacheDao.clearActive(gameId, MAIN_FILE, ownerUserId)
            return false
        }
        saveCacheDao.setActiveRow(gameId, MAIN_FILE, ownerUserId, cacheId)
        return true
    }

    /**
     * Records a slot that holds nothing yet and points this game at it.
     */
    suspend fun createChannel(gameId: Long, channelName: String) {
        val ownerUserId = activeOwnerId()
        saveChannelDao.registerAndActivate(gameId, MAIN_FILE, channelName, ownerUserId)
        saveCacheDao.clearActive(gameId, MAIN_FILE, ownerUserId)
    }

    suspend fun registerChannel(gameId: Long, channelName: String) {
        saveChannelDao.registerAndActivate(gameId, MAIN_FILE, channelName, activeOwnerId())
    }

    /**
     * Every slot this device knows of for a game, including ones nothing has been saved into.
     */
    suspend fun registeredChannels(gameId: Long): List<String> =
        saveChannelDao.getForGame(gameId, MAIN_FILE, activeOwnerId()).map { it.channelName }

    suspend fun forgetChannel(gameId: Long, channelName: String) {
        saveChannelDao.delete(gameId, MAIN_FILE, channelName, activeOwnerId())
    }

    suspend fun clearActive(gameId: Long) {
        saveCacheDao.clearActive(gameId, MAIN_FILE, activeOwnerId())
    }

    suspend fun setActiveSaveApplied(gameId: Long, applied: Boolean) {
        saveCacheDao.setActiveSaveApplied(gameId, MAIN_FILE, activeOwnerId(), applied)
    }

    /**
     * Boot-time reset of the explicit-restore latch for every account: it says a save was placed
     * and not yet played, which cannot survive a process restart.
     */
    suspend fun resetAllActiveSaveApplied() = saveCacheDao.resetAllActiveSaveApplied()

    suspend fun setPendingDeviceSyncSaveId(gameId: Long, saveId: Long?) {
        saveCacheDao.setPendingDeviceSyncSaveId(gameId, MAIN_FILE, activeOwnerId(), saveId)
    }
}
