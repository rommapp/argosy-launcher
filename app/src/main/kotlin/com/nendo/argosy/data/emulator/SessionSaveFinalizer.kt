package com.nendo.argosy.data.emulator

import com.nendo.argosy.data.local.dao.PendingConflictDao
import com.nendo.argosy.data.local.dao.PendingSyncQueueDao
import com.nendo.argosy.data.local.dao.SaveCacheDao
import com.nendo.argosy.data.local.dao.SaveSyncDao
import com.nendo.argosy.data.local.entity.PendingConflictEntity
import com.nendo.argosy.data.local.entity.SyncType
import com.nendo.argosy.data.repository.ActiveSaveRepository
import com.nendo.argosy.data.repository.SaveCacheManager
import com.nendo.argosy.data.repository.SaveSyncRepository
import com.nendo.argosy.data.sync.SaveAccessNotices
import com.nendo.argosy.data.sync.SaveLookup
import com.nendo.argosy.data.sync.SaveVersion
import com.nendo.argosy.data.sync.VersionFile
import com.nendo.argosy.data.sync.VersionSaveHandover
import com.nendo.argosy.data.sync.record
import com.nendo.argosy.data.sync.toPendingConflict
import com.nendo.argosy.domain.usecase.save.SyncSaveOnSessionEndUseCase
import com.nendo.argosy.util.Logger
import com.nendo.argosy.util.runCatchingCancellable
import kotlinx.coroutines.CancellationException
import java.time.Instant
import javax.inject.Inject
import javax.inject.Singleton

data class SessionSaveInput(
    val gameId: Long,
    val emulatorPackage: String,
    val coreName: String?,
    val isHardcore: Boolean,
    val channelName: String?,
    val startTime: Instant,
    val variantFileId: Long?,
    val isNetplayGuest: Boolean
)

/**
 * The save on the device that a session of [version] plays with.
 */
data class SessionSave(
    val version: SaveVersion,
    val emulatorId: String,
    val savePath: String,
    val channelName: String?,
    val isHardcore: Boolean,
    val coreName: String? = null
)

sealed interface SessionSaveOutcome {
    data object Exempt : SessionSaveOutcome
    data object NothingToSave : SessionSaveOutcome
    /**
     * The save could not be read. [atRisk] is true when this device or the server holds a version
     * of the game's save; the session then stays unsettled for recovery to read it later.
     */
    data class Unreadable(
        val lookup: SaveLookup.Unreadable,
        val emulatorId: String,
        val atRisk: Boolean = true
    ) : SessionSaveOutcome
    data object CacheFailed : SessionSaveOutcome
    data class Synced(
        val cache: SaveCacheManager.CacheResult,
        val sync: SyncSaveOnSessionEndUseCase.Result,
        val conflictId: Long?
    ) : SessionSaveOutcome

    val isSettled: Boolean get() = this !is CacheFailed && !(this is Unreadable && atRisk)
}

@Singleton
class SessionSaveFinalizer @Inject constructor(
    private val sessionVersions: SessionVersions,
    private val saveCacheDao: SaveCacheDao,
    private val saveSyncDao: SaveSyncDao,
    private val pendingSyncQueueDao: PendingSyncQueueDao,
    private val pendingConflictDao: PendingConflictDao,
    private val activeSaveRepository: ActiveSaveRepository,
    private val emulatorResolver: EmulatorResolver,
    private val saveAccessNotices: SaveAccessNotices,
    private val versionSaveHandover: dagger.Lazy<VersionSaveHandover>,
    private val saveCacheManager: dagger.Lazy<SaveCacheManager>,
    private val saveSyncRepository: dagger.Lazy<SaveSyncRepository>,
    private val syncSaveOnSessionEnd: dagger.Lazy<SyncSaveOnSessionEndUseCase>,
    private val snapshotRouter: dagger.Lazy<com.nendo.argosy.data.sync.snapshot.SnapshotSyncRouter>
) {
    suspend fun finalize(input: SessionSaveInput): SessionSaveOutcome {
        if (input.isNetplayGuest) return SessionSaveOutcome.Exempt
        val file = fileOf(input) ?: return SessionSaveOutcome.NothingToSave
        val emulatorId = emulatorIdOf(file, input) ?: run {
            Logger.warn(TAG, "[SaveSync] SESSION gameId=${input.gameId} | Cannot resolve emulator | package=${input.emulatorPackage}")
            return SessionSaveOutcome.NothingToSave
        }

        val version = file.version
        val lookup = saveSyncRepository.get().discoverSavePathChecked(
            file = file,
            emulatorId = emulatorId,
            coreName = input.coreName,
            emulatorPackage = input.emulatorPackage
        )
        val savePath = when (lookup) {
            is SaveLookup.Unreadable -> {
                Logger.warn(TAG, "[SaveSync] SESSION gameId=${input.gameId} | Save cannot be read | dir=${lookup.dirPath}, emulator=$emulatorId, damaged=${lookup.damagedFile}, missingSaveId=${lookup.missingSaveId}")
                if (lookup.isAccessProblem) saveAccessNotices.record(lookup.dirPath, emulatorId)
                sendStatesBesideUnsentSave(input, file)
                return SessionSaveOutcome.Unreadable(lookup, emulatorId, atRisk = hasSaveOf(version))
            }
            SaveLookup.Absent -> return finalizeStatesOnly(input, file)
            is SaveLookup.Found -> lookup.path
        }

        awaitSettledSave(version, emulatorId, savePath)
        val activeChannel = snapshotRouter.get().sessionChannel(version, input.isHardcore, input.channelName)
        val cache = cacheOwn(SessionSave(version, emulatorId, savePath, activeChannel, input.isHardcore, input.coreName))
            ?: return finalizeStatesOnly(input, file)
        val cacheId = when (cache) {
            is SaveCacheManager.CacheResult.Created -> cache.cacheId
            is SaveCacheManager.CacheResult.Duplicate -> cache.cacheId
            SaveCacheManager.CacheResult.Absent -> {
                Logger.debug(TAG, "[SaveSync] SESSION gameId=${input.gameId} | No save for this game, nothing to back up | path=$savePath")
                return finalizeStatesOnly(input, file)
            }
            SaveCacheManager.CacheResult.Failed -> {
                Logger.warn(TAG, "[SaveSync] SESSION gameId=${input.gameId} | Failed to cache save, keeping the session for recovery | path=$savePath")
                sendStatesBesideUnsentSave(input, file)
                return SessionSaveOutcome.CacheFailed
            }
        }
        activeSaveRepository.activateCache(version, cacheId)
        activeSaveRepository.setActiveSaveApplied(version, false)

        val sync = syncSaveOnSessionEnd.get()(
            version = version,
            emulatorPackage = input.emulatorPackage,
            sessionStartTime = input.startTime.toEpochMilli(),
            coreName = input.coreName,
            isHardcore = input.isHardcore,
            channelName = input.channelName
        )
        val ownerUserId = activeSaveRepository.activeOwnerId()
        val (gameId, romFileId) = version
        var conflictId: Long? = null
        when (sync) {
            is SyncSaveOnSessionEndUseCase.Result.Uploaded -> {
                linkCacheToServer(version, activeChannel, sync, cacheId, ownerUserId)
                pendingSyncQueueDao.deleteActiveByGameAndType(gameId, romFileId, SyncType.SAVE_FILE, ownerUserId)
            }
            is SyncSaveOnSessionEndUseCase.Result.Conflict -> {
                conflictId = recordConflict(sync, file, ownerUserId)
                saveCacheDao.clearAllDirtyFlags(gameId, romFileId, ownerUserId)
            }
            SyncSaveOnSessionEndUseCase.Result.NoChange,
            SyncSaveOnSessionEndUseCase.Result.Queued -> saveCacheDao.clearAllDirtyFlags(gameId, romFileId, ownerUserId)
            SyncSaveOnSessionEndUseCase.Result.NoSaveFound,
            SyncSaveOnSessionEndUseCase.Result.NotConfigured,
            is SyncSaveOnSessionEndUseCase.Result.Error -> Unit
        }
        return SessionSaveOutcome.Synced(cache, sync, conflictId)
    }

    /**
     * Syncs the states of a session too short to back up its save. The save itself is not touched.
     */
    suspend fun finalizeStates(input: SessionSaveInput): SessionSaveOutcome {
        if (input.isNetplayGuest) return SessionSaveOutcome.Exempt
        val file = fileOf(input) ?: return SessionSaveOutcome.NothingToSave
        return finalizeStatesOnly(input, file)
    }

    /**
     * Caches the save of a session whose game is about to close, waiting to upload. Null when the
     * session has no save of its own.
     */
    suspend fun cacheForQuit(input: SessionSaveInput): SaveCacheManager.CacheResult? {
        val file = fileOf(input) ?: return null
        val emulatorId = emulatorIdOf(file, input) ?: return null
        val savePath = saveSyncRepository.get().discoverSavePath(
            file = file,
            emulatorId = emulatorId,
            coreName = input.coreName,
            emulatorPackage = input.emulatorPackage
        ) ?: return null
        val channel = snapshotRouter.get().sessionChannel(file.version, input.isHardcore, input.channelName)
        return try {
            cacheOwn(SessionSave(file.version, emulatorId, savePath, channel, input.isHardcore, input.coreName))?.also { result ->
                val label = if (result == SaveCacheManager.CacheResult.Absent) "NothingToCache" else result::class.simpleName
                Logger.debug(TAG, "[SaveSync] QUIT gameId=${input.gameId} | Pre-quit cache result=$label")
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Logger.error(TAG, "[SaveSync] QUIT gameId=${input.gameId} | Pre-quit cache failed", e)
            SaveCacheManager.CacheResult.Failed
        }
    }

    private suspend fun fileOf(input: SessionSaveInput): VersionFile? = sessionVersions.fileOf(input.gameId, input.variantFileId)

    private suspend fun emulatorIdOf(file: VersionFile, input: SessionSaveInput): String? = emulatorResolver.resolveSessionEmulator(
        file.game.id, file.game.platformId, file.game.platformSlug, input.emulatorPackage
    )?.emulatorId

    /**
     * Caches a session's save, waiting to upload. Null when the save there is still another
     * version's, which is left alone.
     */
    suspend fun cacheOwn(save: SessionSave): SaveCacheManager.CacheResult? {
        if (versionSaveHandover.get().isStillAnothers(save.version, save.emulatorId, save.savePath)) {
            Logger.info(TAG, "[SaveSync] SESSION gameId=${save.version.gameId} | the save there is still another version's, leaving it | path=${save.savePath}")
            return null
        }
        return saveCacheManager.get().cacheCurrentSave(
            version = save.version,
            emulatorId = save.emulatorId,
            savePath = save.savePath,
            channelName = save.channelName,
            isLocked = false,
            isHardcore = save.isHardcore,
            skipDuplicateCheck = false,
            coreName = save.coreName,
            needsRemoteSync = true,
            claimNewSaves = true
        )
    }

    private suspend fun finalizeStatesOnly(input: SessionSaveInput, file: VersionFile): SessionSaveOutcome {
        val version = file.version
        val channel = snapshotRouter.get().sessionChannel(version, input.isHardcore, input.channelName)
        val sync = syncSaveOnSessionEnd.get().syncStatesOnly(
            version = version,
            emulatorPackage = input.emulatorPackage,
            isHardcore = input.isHardcore,
            channelName = channel
        ) as? SyncSaveOnSessionEndUseCase.Result.Conflict ?: return SessionSaveOutcome.NothingToSave
        val conflictId = recordConflict(sync, file, activeSaveRepository.activeOwnerId())
        return SessionSaveOutcome.Synced(SaveCacheManager.CacheResult.Absent, sync, conflictId)
    }

    private suspend fun sendStatesBesideUnsentSave(input: SessionSaveInput, file: VersionFile) {
        runCatchingCancellable { finalizeStatesOnly(input, file) }.onFailure {
            Logger.warn(TAG, "[SaveSync] SESSION gameId=${input.gameId} | States not sent beside the unsent save | ${it.message}")
        }
    }

    private suspend fun awaitSettledSave(version: SaveVersion, emulatorId: String, savePath: String) {
        val gameId = version.gameId
        var previous = saveCacheManager.get().probeLocalSave(savePath, version, emulatorId)
        repeat(SETTLE_MAX_READS) {
            kotlinx.coroutines.delay(SETTLE_INTERVAL_MS)
            val current = saveCacheManager.get().probeLocalSave(savePath, version, emulatorId)
            if (current == previous) return
            Logger.info(TAG, "[SaveSync] SESSION gameId=$gameId | save still changing, waiting for the emulator to finish writing")
            previous = current
        }
        Logger.warn(TAG, "[SaveSync] SESSION gameId=$gameId | save still changing after ${SETTLE_MAX_READS * SETTLE_INTERVAL_MS} ms, caching it as it is")
    }

    private suspend fun hasSaveOf(version: SaveVersion): Boolean {
        val ownerUserId = activeSaveRepository.activeOwnerId()
        return saveCacheDao.countByVersion(version.gameId, version.romFileId, ownerUserId) > 0 ||
            saveSyncDao.getByGame(version.gameId, version.romFileId, ownerUserId).any { it.rommSaveId != null }
    }

    private suspend fun recordConflict(
        sync: SyncSaveOnSessionEndUseCase.Result.Conflict,
        file: VersionFile,
        ownerUserId: Long?
    ): Long? = pendingConflictDao.record(
        sync.upload.toPendingConflict(
            fileName = sync.channelName ?: file.game.title,
            slot = sync.channelName,
            emulatorId = sync.emulatorId,
            localUpdatedAt = sync.upload.localTimestamp,
            ownerUserId = ownerUserId ?: PendingConflictEntity.UNATTRIBUTED,
            romFileId = file.version.romFileId
        )
    )

    private suspend fun linkCacheToServer(
        version: SaveVersion,
        channelName: String?,
        upload: SyncSaveOnSessionEndUseCase.Result.Uploaded,
        cacheId: Long,
        ownerUserId: Long?
    ) {
        val (gameId, romFileId) = version
        saveCacheDao.markSynced(cacheId, Instant.now())
        upload.rommSaveId?.let { rommSaveId ->
            saveCacheDao.updateRommSaveId(cacheId, rommSaveId)
            upload.serverTimestamp?.let { saveCacheDao.updateCachedAt(cacheId, it) }
            com.nendo.argosy.util.SaveDebugLogger.logLinkCache(
                gameId = gameId,
                channel = channelName,
                cacheId = cacheId,
                rommSaveId = rommSaveId,
                serverTimestamp = upload.serverTimestamp,
                method = "byUploadedCacheId"
            )
        }
        if (channelName != null) {
            saveCacheDao.clearDirtyFlagForChannel(gameId, romFileId, ownerUserId, channelName, excludeId = -1)
        } else {
            saveCacheDao.clearAllDirtyFlags(gameId, romFileId, ownerUserId)
        }
    }

    private companion object {
        const val TAG = "SessionSaveFinalizer"
        const val SETTLE_INTERVAL_MS = 2_000L
        const val SETTLE_MAX_READS = 5
    }
}
