package com.nendo.argosy.data.sync.steam

import android.content.Context
import com.nendo.argosy.data.local.dao.GameDao
import com.nendo.argosy.data.local.dao.RommSteamGameDao
import com.nendo.argosy.data.remote.romm.RomMSteamBinding
import com.nendo.argosy.data.repository.SaveCacheManager
import com.nendo.argosy.data.steam.cloud.SteamCloudArchiveResult
import com.nendo.argosy.data.steam.cloud.SteamCloudChangeNumberResult
import com.nendo.argosy.data.steam.cloud.SteamCloudFailure
import com.nendo.argosy.data.steam.cloud.SteamCloudReader
import com.nendo.argosy.util.Logger
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

enum class SteamBackupTrigger { PRELAUNCH, MID_SESSION, SESSION_END, AFTER_SESSION, MANUAL }

enum class SteamBackupOutcome { NOT_BOUND, BUSY, UNCHANGED, NOTHING_TO_BACK_UP, BACKED_UP, FAILED }

/**
 * Backs up a Steam game's Steam Cloud files when its change number moved since the last backup:
 * the zip goes into the local save cache first, then to RomM, and the change number is stored
 * only once the upload succeeds. One backup runs per game at a time; a call made while one runs
 * returns [SteamBackupOutcome.BUSY] without doing anything.
 */
@Singleton
class SteamSaveBackupService @Inject constructor(
    @ApplicationContext private val context: Context,
    private val gameDao: GameDao,
    private val binding: RomMSteamBinding,
    private val steamGameDao: RommSteamGameDao,
    private val cloudReader: SteamCloudReader,
    private val saveCacheManager: SaveCacheManager,
    private val uploader: SteamSaveBackupUploader
) {
    private val locks = ConcurrentHashMap<Long, Mutex>()

    suspend fun backup(gameId: Long, trigger: SteamBackupTrigger): SteamBackupOutcome = withContext(Dispatchers.IO) {
        val lock = locks.computeIfAbsent(gameId) { Mutex() }
        if (!lock.tryLock()) {
            Logger.debug(TAG, "backup: game $gameId already backing up; $trigger dropped")
            return@withContext SteamBackupOutcome.BUSY
        }
        try {
            backUp(gameId, trigger).also { Logger.info(TAG, "backup: game $gameId $trigger -> $it") }
        } finally {
            lock.unlock()
        }
    }

    private suspend fun backUp(gameId: Long, trigger: SteamBackupTrigger): SteamBackupOutcome {
        val game = gameDao.getById(gameId) ?: return SteamBackupOutcome.NOT_BOUND
        val record = binding.recordFor(game) ?: return SteamBackupOutcome.NOT_BOUND
        val appId = record.steamAppId.toInt()
        val current = when (val probed = cloudReader.changeNumber(appId)) {
            is SteamCloudChangeNumberResult.Current -> probed.changeNumber
            is SteamCloudFailure -> {
                Logger.warn(TAG, "backup: ${record.name} change number unavailable ($trigger): $probed")
                return SteamBackupOutcome.FAILED
            }
        }
        if (current == record.lastBackupChangeNumber) return SteamBackupOutcome.UNCHANGED
        val workDir = File(context.cacheDir, "$WORK_DIR_PREFIX${appId}_${System.nanoTime()}")
        try {
            workDir.mkdirs()
            val archive = File(workDir, archiveName(appId))
            val archived = when (val result = cloudReader.archive(appId, archive)) {
                is SteamCloudArchiveResult.Archived -> result
                is SteamCloudArchiveResult.NothingToBackUp -> {
                    steamGameDao.setLastBackupChangeNumber(record.rommId, result.changeNumber)
                    return SteamBackupOutcome.NOTHING_TO_BACK_UP
                }
                is SteamCloudFailure -> {
                    Logger.warn(TAG, "backup: ${record.name} archive failed ($trigger): $result")
                    return SteamBackupOutcome.FAILED
                }
            }
            val cacheId = when (val cached = saveCacheManager.cacheArchive(
                gameId, SteamSaveBackupUploader.STEAM_CLOUD_EMULATOR, archive, archiveName(appId)
            )) {
                is SaveCacheManager.CacheResult.Created -> cached.cacheId
                is SaveCacheManager.CacheResult.Duplicate -> cached.cacheId
                SaveCacheManager.CacheResult.Absent, SaveCacheManager.CacheResult.Failed -> {
                    Logger.warn(TAG, "backup: ${record.name} could not be cached; nothing uploaded")
                    return SteamBackupOutcome.FAILED
                }
            }
            val entity = saveCacheManager.getCacheById(cacheId) ?: return SteamBackupOutcome.FAILED
            if (!uploader.upload(record, saveCacheManager.getCacheFile(entity), entity.cachedAt)) {
                return SteamBackupOutcome.FAILED
            }
            steamGameDao.setLastBackupChangeNumber(record.rommId, archived.changeNumber)
            return SteamBackupOutcome.BACKED_UP
        } finally {
            workDir.deleteRecursively()
        }
    }

    private fun archiveName(appId: Int): String = "${SteamSaveBackupUploader.STEAM_CLOUD_EMULATOR}-$appId.zip"

    private companion object {
        const val TAG = "SteamSaveBackupService"
        const val WORK_DIR_PREFIX = "steam_backup_"
    }
}
