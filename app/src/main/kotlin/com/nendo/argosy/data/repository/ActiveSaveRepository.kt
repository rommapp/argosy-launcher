package com.nendo.argosy.data.repository

import com.nendo.argosy.data.local.dao.SaveCacheDao
import com.nendo.argosy.data.local.dao.SaveChannelDao
import com.nendo.argosy.data.local.entity.SaveCacheEntity
import com.nendo.argosy.data.preferences.SyncPreferencesRepository
import com.nendo.argosy.data.sync.SaveVersion
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

/**
 * The save one version of a game resumes from, for the signed-in RomM account: a `save_cache` row
 * whose `channelName` is the channel and whose `cachedAt` is the restore point. The slot registry
 * answers for an empty slot.
 */
@Singleton
class ActiveSaveRepository @Inject constructor(
    private val saveCacheDao: SaveCacheDao,
    private val saveChannelDao: SaveChannelDao,
    private val syncPreferencesRepository: SyncPreferencesRepository
) {
    suspend fun activeOwnerId(): Long? = syncPreferencesRepository.getRommUserId()

    suspend fun getActiveRow(version: SaveVersion): SaveCacheEntity? =
        saveCacheDao.getActive(version.gameId, version.romFileId, activeOwnerId())

    suspend fun getActiveChannel(version: SaveVersion): String? =
        getActiveRow(version)?.channelName
            ?: saveChannelDao.getActiveChannel(version.gameId, version.romFileId, activeOwnerId())

    suspend fun getActiveTimestamp(version: SaveVersion): Long? =
        getActiveRow(version)?.cachedAt?.toEpochMilli()

    suspend fun isActiveSaveApplied(version: SaveVersion): Boolean =
        saveCacheDao.hasActiveSaveApplied(version.gameId, version.romFileId, activeOwnerId())

    suspend fun getPendingDeviceSyncSaveId(version: SaveVersion): Long? =
        getActiveRow(version)?.pendingDeviceSyncSaveId

    /**
     * Re-emits whenever the active row changes or its own contents change, which covers both a
     * different save becoming active and the active save's timestamp being rewritten by a sync.
     */
    fun observeActiveRow(version: SaveVersion): Flow<SaveCacheEntity?> = flow {
        val ownerUserId = activeOwnerId()
        emitAll(
            saveCacheDao.observeActive(version.gameId, version.romFileId, ownerUserId)
                .map { it.firstOrNull() }.distinctUntilChanged()
        )
    }

    /**
     * False when [cacheId] belongs to another owner, in which case nothing is activated.
     */
    suspend fun activateCache(version: SaveVersion, cacheId: Long): Boolean =
        saveCacheDao.setActiveRow(version.gameId, version.romFileId, activeOwnerId(), cacheId)

    /**
     * Where a version stands: its channel, and its active save's cache row when it has one.
     */
    data class Point(val channelName: String?, val cacheId: Long?)

    suspend fun pointOf(version: SaveVersion): Point = Point(getActiveChannel(version), getActiveRow(version)?.id)

    /**
     * Makes the save of [point] the active one again. The channel is left alone.
     */
    suspend fun returnToSaveOf(version: SaveVersion, point: Point) {
        if (point.cacheId == null) clearActive(version) else activateCache(version, point.cacheId)
    }

    suspend fun activateChannel(version: SaveVersion, channelName: String?): Boolean {
        val (gameId, romFileId) = version
        val ownerUserId = activeOwnerId()
        saveChannelDao.setActive(gameId, romFileId, channelName, ownerUserId)
        val cacheId = saveCacheDao.getNewestIdInChannelForOwner(gameId, romFileId, ownerUserId, channelName)
        if (cacheId == null) {
            SaveSyncApiClient.namedChannelOrNull(channelName)?.let {
                saveChannelDao.registerAndActivate(gameId, romFileId, it, ownerUserId)
            }
            saveCacheDao.clearActive(gameId, romFileId, ownerUserId)
            return false
        }
        saveCacheDao.setActiveRow(gameId, romFileId, ownerUserId, cacheId)
        return true
    }

    /**
     * Records a slot that holds nothing yet and points this version at it.
     */
    suspend fun createChannel(version: SaveVersion, channelName: String) {
        val ownerUserId = activeOwnerId()
        saveChannelDao.registerAndActivate(version.gameId, version.romFileId, channelName, ownerUserId)
        saveCacheDao.clearActive(version.gameId, version.romFileId, ownerUserId)
    }

    suspend fun registerChannel(version: SaveVersion, channelName: String) {
        saveChannelDao.registerAndActivate(version.gameId, version.romFileId, channelName, activeOwnerId())
    }

    /**
     * Every slot this device knows of for a version, including ones nothing has been saved into.
     */
    suspend fun registeredChannels(version: SaveVersion): List<String> =
        saveChannelDao.getForGame(version.gameId, version.romFileId, activeOwnerId()).map { it.channelName }

    suspend fun forgetChannel(version: SaveVersion, channelName: String) {
        saveChannelDao.delete(version.gameId, version.romFileId, channelName, activeOwnerId())
    }

    suspend fun clearActive(version: SaveVersion) {
        saveCacheDao.clearActive(version.gameId, version.romFileId, activeOwnerId())
    }

    suspend fun setActiveSaveApplied(version: SaveVersion, applied: Boolean) {
        saveCacheDao.setActiveSaveApplied(version.gameId, version.romFileId, activeOwnerId(), applied)
    }

    /**
     * Boot-time reset of the explicit-restore latch for every account: it says a save was placed
     * and not yet played, which cannot survive a process restart.
     */
    suspend fun resetAllActiveSaveApplied() = saveCacheDao.resetAllActiveSaveApplied()

    suspend fun setPendingDeviceSyncSaveId(version: SaveVersion, saveId: Long?) {
        saveCacheDao.setPendingDeviceSyncSaveId(version.gameId, version.romFileId, activeOwnerId(), saveId)
    }
}
