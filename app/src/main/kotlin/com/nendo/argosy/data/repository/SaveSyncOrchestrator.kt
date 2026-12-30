package com.nendo.argosy.data.repository

import com.nendo.argosy.data.emulator.EmulatorResolver
import com.nendo.argosy.data.local.dao.GameDao
import com.nendo.argosy.data.local.dao.getByIdsChunked
import com.nendo.argosy.data.local.dao.resolved
import com.nendo.argosy.data.local.dao.PendingSyncQueueDao
import com.nendo.argosy.data.local.dao.SaveCacheDao
import com.nendo.argosy.data.local.dao.SaveSyncDao
import com.nendo.argosy.data.local.entity.SaveCacheEntity
import com.nendo.argosy.data.local.entity.GameEntity
import com.nendo.argosy.data.local.entity.PendingSyncQueueEntity
import com.nendo.argosy.data.local.entity.SaveSyncEntity
import com.nendo.argosy.data.local.entity.SyncPriority
import com.nendo.argosy.data.local.entity.SyncType
import com.nendo.argosy.data.preferences.SyncPreferencesRepository
import com.nendo.argosy.data.sync.LiveSavePath
import com.nendo.argosy.data.sync.MissedSessionSaves
import com.nendo.argosy.data.sync.SaveAccessNotices
import com.nendo.argosy.data.sync.SaveClaim
import com.nendo.argosy.data.sync.SaveFilePayload
import com.nendo.argosy.data.sync.SaveLookup
import com.nendo.argosy.data.sync.SaveOwnershipTracker
import com.nendo.argosy.data.sync.SaveVersion
import com.nendo.argosy.data.sync.SaveVersionKeys
import com.nendo.argosy.data.sync.SaveVersionKeys.Companion.MAIN_FILE
import com.nendo.argosy.data.sync.SyncPayloadCodec
import com.nendo.argosy.data.sync.SavePathResolver
import com.nendo.argosy.data.sync.SharedVersionSaves
import com.nendo.argosy.data.sync.SyncDirection
import com.nendo.argosy.data.sync.platform.PlatformSaveHandlerRegistry
import com.nendo.argosy.data.sync.platform.SigilCollect
import com.nendo.argosy.data.sync.SyncOperation
import com.nendo.argosy.data.sync.SyncQueueManager
import com.nendo.argosy.data.sync.SyncStatus
import com.nendo.argosy.data.sync.VersionFile
import com.nendo.argosy.data.sync.VersionFileResolver
import com.nendo.argosy.data.sync.version
import com.nendo.argosy.util.Logger
import com.nendo.argosy.data.remote.romm.RomMSave
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.io.File
import java.time.Instant
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class SaveSyncOrchestrator @Inject constructor(
    private val saveSyncDao: SaveSyncDao,
    private val saveCacheDao: SaveCacheDao,
    private val saveCacheManager: dagger.Lazy<SaveCacheManager>,
    private val activeSaveRepository: ActiveSaveRepository,
    private val serverSaveGate: ServerSaveGate,
    private val pendingSyncQueueDao: PendingSyncQueueDao,
    private val gameDao: GameDao,
    private val emulatorResolver: EmulatorResolver,
    private val savePathResolver: SavePathResolver,
    private val syncPreferencesRepository: SyncPreferencesRepository,
    private val syncQueueManager: SyncQueueManager,
    private val apiClient: dagger.Lazy<SaveSyncApiClient>,
    private val payloadCodec: SyncPayloadCodec,
    private val saveHandlerRegistry: PlatformSaveHandlerRegistry,
    private val saveAccessNotices: SaveAccessNotices,
    private val saveOwnershipTracker: SaveOwnershipTracker,
    private val accountSwitchMarkerStore: com.nendo.argosy.data.preferences.AccountSwitchMarkerStore,
    private val fileAccessLayer: com.nendo.argosy.data.storage.FileAccessLayer,
    private val gameArtDao: com.nendo.argosy.data.local.dao.GameArtDao,
    private val diskJudge: ActiveSaveDiskJudge,
    private val liveSavePath: LiveSavePath,
    private val versionFiles: VersionFileResolver,
    private val sharedSaves: SharedVersionSaves,
    private val missedSaves: MissedSessionSaves
) {
    sealed interface RefreshOutcome {
        data object Dirtied : RefreshOutcome
        data object Unchanged : RefreshOutcome
        data class Unreadable(val lookup: SaveLookup.Unreadable) : RefreshOutcome
    }

    private data class SystemSaveScan(val newestMillis: Long?, val wholePath: Boolean)

    /**
     * Defers a save upload under the signed-in account.
     *
     * When a channel is known the bytes are captured into the save cache now and the queue row is
     * pinned to that cache id, so the drain uploads what was on disk at enqueue time rather than
     * re-reading a live path that may by then hold another account's progress. A null channel (a
     * game with no active channel, or hardcore on a server without snapshots) is left unpinned and
     * drains through the live path, because the cache-pinned upload addresses a named server slot.
     */
    suspend fun queueUpload(
        version: SaveVersion,
        emulatorId: String,
        localPath: String,
        channelName: String? = null
    ) {
        val (gameId, romFileId) = version
        val game = gameDao.getById(gameId) ?: return
        val rommId = game.rommId ?: return
        val ownerUserId = syncPreferencesRepository.getRommUserId()
        val cacheId = channelName?.let { pinCacheForQueuedUpload(version, emulatorId, localPath, it) }

        val payload = SaveFilePayload(emulatorId = emulatorId, channelName = channelName)
        pendingSyncQueueDao.deleteByGameAndType(gameId, romFileId, SyncType.SAVE_FILE, ownerUserId)
        pendingSyncQueueDao.insert(
            PendingSyncQueueEntity(
                gameId = gameId, romFileId = romFileId,
                rommId = rommId,
                syncType = SyncType.SAVE_FILE,
                priority = SyncPriority.SAVE_FILE,
                payloadJson = payloadCodec.encode(payload),
                ownerUserId = ownerUserId,
                cacheId = cacheId
            )
        )
    }

    /**
     * Records that the channel's save changed and has yet to upload. Applies while saves travel as
     * snapshots; older servers keep the recorded status until the upload writes it.
     */
    suspend fun markUploadPending(version: SaveVersion, emulatorId: String, channelName: String?) {
        if (!saveHandlerRegistry.sigil.unitsEnabled()) return
        val ownerUserId = syncPreferencesRepository.getRommUserId()
        saveSyncDao.markUploadPending(
            version.gameId, version.romFileId, emulatorId, SaveSyncApiClient.syncKeyOf(channelName), ownerUserId
        )
    }

    private suspend fun pinCacheForQueuedUpload(
        version: SaveVersion,
        emulatorId: String,
        localPath: String,
        channel: String
    ): Long? {
        val result = saveCacheManager.get().cacheCurrentSave(
            version = version,
            emulatorId = emulatorId,
            savePath = localPath,
            channelName = channel
        )
        return when (result) {
            is SaveCacheManager.CacheResult.Created -> result.cacheId.takeIf { it > 0L }
            is SaveCacheManager.CacheResult.Duplicate -> result.cacheId
            SaveCacheManager.CacheResult.Absent, SaveCacheManager.CacheResult.Failed -> null
        }
    }

    /**
     * Looks for saves that changed outside Argosy, for the main file of every downloaded game.
     */
    suspend fun scanAndQueueLocalChanges(secureSaves: Boolean): Int = withContext(Dispatchers.IO) {
        if (accountSwitchMarkerStore.isSwitching()) {
            Logger.info(TAG, "[SaveSync] SCAN | account switch in progress, not adopting on-disk saves")
            return@withContext 0
        }
        val ownerUserId = syncPreferencesRepository.getRommUserId()
        val downloadedGames = gameDao.getByIdsChunked(gameDao.getDownloadedRommGameIds())
        var queued = 0
        val client = apiClient.get()
        val processedWholePaths = mutableSetOf<String>()
        val unreadableLocations = mutableListOf<SaveAccessNotices.InaccessibleLocation>()

        for (game in downloadedGames) {
            val emulatorId = client.resolveEmulatorForGame(game) ?: continue
            val file = VersionFile.ofMain(game)
            val version = file.version
            val activeChannel = activeSaveRepository.getActiveChannel(version)

            if (!secureSaves) {
                when (val outcome = refreshCacheFromSystem(file, emulatorId, activeChannel, ownerUserId, processedWholePaths)) {
                    RefreshOutcome.Dirtied -> queued++
                    is RefreshOutcome.Unreadable -> if (outcome.lookup.isAccessProblem) {
                        unreadableLocations.add(
                            SaveAccessNotices.InaccessibleLocation(outcome.lookup.dirPath, emulatorId)
                        )
                    }
                    RefreshOutcome.Unchanged -> Unit
                }
                continue
            }

            val emulatorPackage = emulatorResolver.getEmulatorPackageForGame(game.id, game.platformId, game.platformSlug)
            val coreName = client.resolveCoreForGame(game, emulatorId)

            val savePath = savePathResolver.discoverSavePath(file, emulatorId, coreName, emulatorPackage)
                ?: continue

            val localFile = File(savePath)
            if (!localFile.exists()) continue
            if (isLastOfAnother(savePath, emulatorId, version)) continue

            val within = saveHandlerRegistry.sigil.saveWithin(version, emulatorId, savePath)
            val localModified = when {
                within != null -> savePathResolver.newestWriteTime(within)
                localFile.isDirectory -> savePathResolver.findNewestFileTime(savePath)
                else -> localFile.lastModified()
            }?.let(Instant::ofEpochMilli)

            val syncEntity = saveSyncDao.getByGameEmulatorAndChannel(
                version.gameId, version.romFileId, emulatorId, SaveSyncApiClient.syncKeyOf(activeChannel), ownerUserId
            )
            val lastSynced = syncEntity?.lastSyncedAt
            val needsUpload = when {
                lastSynced == null -> true
                localModified != null -> localModified.isAfter(lastSynced)
                else -> !isKnownSave(version, emulatorId, activeChannel ?: SaveSyncApiClient.AUTOSAVE_SLOT_NAME, ownerUserId, syncEntity)
            }

            if (needsUpload) {
                Logger.debug(TAG, "[SaveSync] SCAN gameId=${game.id} | Local newer than sync | local=$localModified, lastSync=$lastSynced")
                queueUpload(version, emulatorId, savePath, activeChannel)
                queued++
            }
        }

        if (secureSaves) {
            Logger.info(TAG, "[SaveSync] SCAN | Queued $queued local saves for upload")
        } else {
            saveAccessNotices.publishPass(unreadableLocations)
            Logger.info(TAG, "[SaveSync] SCAN | Refreshed $queued save caches from system | unreadableLocations=${unreadableLocations.size}")
        }
        queued
    }

    suspend fun refreshCacheFromSystem(
        version: SaveVersion,
        emulatorId: String,
        channelName: String?,
        ownerUserId: Long?
    ): RefreshOutcome {
        val file = versionFiles.resolve(version) ?: return RefreshOutcome.Unchanged
        return refreshCacheFromSystem(file, emulatorId, channelName, ownerUserId)
    }

    /**
     * Secure-saves-OFF preamble: reconciles the save cache with the on-system save so
     * existing dirty-flag logic sees off-Argosy changes. Never call in secure-saves-ON flows.
     *
     * [ownerUserId] is resolved once by the caller and passed down: a scan walks every downloaded
     * game and the account must not be re-read part way through one pass.
     */
    suspend fun refreshCacheFromSystem(
        file: VersionFile,
        emulatorId: String,
        channelName: String?,
        ownerUserId: Long?,
        processedWholePaths: MutableSet<String>? = null
    ): RefreshOutcome = withContext(Dispatchers.IO) {
        val game = file.game
        val version = file.version
        val channel = channelName ?: SaveSyncApiClient.AUTOSAVE_SLOT_NAME
        if (isStateChannel(channel)) return@withContext RefreshOutcome.Unchanged
        if (!game.runsOnThisDevice) return@withContext RefreshOutcome.Unchanged
        val newest = saveCacheDao.getMostRecent(version.gameId, version.romFileId, syncPreferencesRepository.getRommUserId())
        if (newest?.isHardcore == true) {
            Logger.debug(TAG, "[SaveSync] REFRESH gameId=${game.id} | latest cache is hardcore, skipping on-system derivation")
            return@withContext RefreshOutcome.Unchanged
        }

        val savePath = when (val lookup = lookupSystemSave(file, emulatorId)) {
            is SaveLookup.Found -> lookup.path
            SaveLookup.Absent -> return@withContext RefreshOutcome.Unchanged
            is SaveLookup.Unreadable -> {
                Logger.debug(TAG, "[SaveSync] REFRESH gameId=${game.id} | save location unreadable, leaving cache untouched | dir=${lookup.dirPath}")
                if (lookup.isAccessProblem) saveAccessNotices.record(lookup.dirPath, emulatorId)
                return@withContext RefreshOutcome.Unreadable(lookup)
            }
        }

        val localFile = File(savePath)
        if (!localFile.exists()) return@withContext RefreshOutcome.Unchanged

        val within = saveHandlerRegistry.sigil.saveWithin(version, emulatorId, savePath)
        val scan = when {
            within != null -> SystemSaveScan(newestMillis = savePathResolver.newestWriteTime(within), wholePath = true)
            localFile.isDirectory -> scanFolderSave(file, savePath) ?: return@withContext RefreshOutcome.Unchanged
            else -> SystemSaveScan(newestMillis = localFile.lastModified(), wholePath = true)
        }

        if (scan.wholePath && processedWholePaths != null) {
            val pathKey = runCatching { localFile.canonicalPath }.getOrDefault(savePath)
            if (!processedWholePaths.add(listOfNotNull(pathKey, within?.key).joinToString("\n"))) {
                Logger.debug(TAG, "[SaveSync] REFRESH gameId=${game.id} | resolved path already processed this pass | path=$pathKey, within=${within?.key?.replace('\n', ',')}")
                return@withContext RefreshOutcome.Unchanged
            }
        }

        val claim = saveOwnershipTracker.claim(savePath, emulatorId)
        if (claim is SaveClaim.Foreign) {
            Logger.info(
                TAG,
                "[SaveSync] REFRESH gameId=${game.id} channel=$channel | on-system save belongs to user ${claim.ownerUserId}, not adopting | path=$savePath"
            )
            return@withContext RefreshOutcome.Unchanged
        }
        saveOwnershipTracker.otherGameAt(savePath, emulatorId, version)?.let { owner ->
            Logger.info(TAG, "[SaveSync] REFRESH gameId=${game.id} channel=$channel | on-system save was last written by game $owner, not adopting | path=$savePath")
            return@withContext RefreshOutcome.Unchanged
        }
        sharedSaves.otherVersionAt(savePath, emulatorId, version)?.let { owner ->
            Logger.info(TAG, "[SaveSync] REFRESH gameId=${game.id} channel=$channel | on-system save was last $owner's, not adopting | path=$savePath")
            return@withContext RefreshOutcome.Unchanged
        }

        val latest = saveCacheDao.getMostRecentInChannel(
            version.gameId, version.romFileId, syncPreferencesRepository.getRommUserId(), channel
        )
        if (latest == null) {
            Logger.debug(TAG, "[SaveSync] REFRESH gameId=${game.id} channel=$channel | no cache entry, adopting on-system save")
            return@withContext if (cacheSystemSave(version, emulatorId, savePath, channelName)) RefreshOutcome.Dirtied else RefreshOutcome.Unchanged
        }

        val syncRow = saveSyncDao.getByGameEmulatorAndChannel(
            version.gameId, version.romFileId, emulatorId, SaveSyncApiClient.syncKeyOf(channel), ownerUserId
        )
        val anchor = syncRow?.localUpdatedAt ?: latest.cachedAt
        val mayBeNewer = scan.newestMillis == null || scan.newestMillis > anchor.toEpochMilli()
        val dirty = mayBeNewer && when {
            within != null -> !isKnownSave(version, emulatorId, channel, ownerUserId, syncRow)
            localFile.isDirectory -> true
            else -> systemDiffersFromCache(savePath, latest)
        }
        if (!dirty) {
            Logger.debug(TAG, "[SaveSync] REFRESH gameId=${game.id} channel=$channel | unchanged | written=${scan.newestMillis?.let(Instant::ofEpochMilli)}, anchor=$anchor, compared=$mayBeNewer")
            return@withContext RefreshOutcome.Unchanged
        }

        Logger.debug(TAG, "[SaveSync] REFRESH gameId=${game.id} channel=$channel | on-system save newer than anchor=$anchor, caching as dirty")
        if (cacheSystemSave(version, emulatorId, savePath, channelName)) RefreshOutcome.Dirtied else RefreshOutcome.Unchanged
    }

    /**
     * Where [emulatorId] keeps the save of [file] on this device, found, absent or unreadable. A null
     * [coreName] is resolved the way the launch resolves it.
     */
    suspend fun lookupSystemSave(file: VersionFile, emulatorId: String, coreName: String? = null): SaveLookup =
        savePathResolver.discoverSavePathChecked(
            file = file,
            emulatorId = emulatorId,
            coreName = coreName ?: apiClient.get().resolveCoreForGame(file.game, emulatorId),
            emulatorPackage = emulatorPackageFor(file.game)
        )

    private suspend fun emulatorPackageFor(game: GameEntity): String? =
        emulatorResolver.getEmulatorPackageForGame(game.id, game.platformId, game.platformSlug)

    private suspend fun isKnownSave(
        version: SaveVersion,
        emulatorId: String,
        channel: String,
        ownerUserId: Long?,
        syncRow: SaveSyncEntity?
    ): Boolean {
        val (gameId, romFileId) = version
        val disk = saveHandlerRegistry.sigil.collectHashes(version, emulatorId) as? SigilCollect.Found ?: return true
        return syncRow?.localContentHash == disk.contentHash ||
            saveCacheDao.getAllByGameChannelAndHash(gameId, romFileId, ownerUserId, channel, disk.contentHash).isNotEmpty() ||
            saveCacheDao.getLatestByGameChannelAndIdentity(gameId, romFileId, ownerUserId, channel, disk.identityHash) != null
    }

    private suspend fun scanFolderSave(file: VersionFile, savePath: String): SystemSaveScan? {
        val game = file.game
        val handler = saveHandlerRegistry.getFolderHandler(game.platformSlug)
            ?: return SystemSaveScan(savePathResolver.findNewestFileTime(savePath), wholePath = true)
        val saveId = file.lookupId ?: versionFiles.resolve(file.version)?.lookupId
        if (saveId == null) {
            Logger.debug(TAG, "[SaveSync] REFRESH gameId=${game.id} | folder save without saveId, skipping to avoid whole-card scan | path=$savePath")
            return null
        }
        if (handler.isEntryForSaveId(File(savePath).name, saveId)) {
            return SystemSaveScan(savePathResolver.findNewestFileTime(savePath), wholePath = true)
        }
        val matched = handler.findAllSaveFoldersBySaveId(savePath, saveId)
        if (matched.isNotEmpty()) {
            return SystemSaveScan(matched.maxOf { savePathResolver.findNewestFileTime(it) }, wholePath = false)
        }
        if (handler.constructSavePath(savePath, saveId) == savePath) {
            Logger.debug(TAG, "[SaveSync] REFRESH gameId=${game.id} | shared card has no entries for saveId=$saveId | path=$savePath")
            return null
        }
        return SystemSaveScan(savePathResolver.findNewestFileTime(savePath), wholePath = true)
    }

    private suspend fun systemDiffersFromCache(savePath: String, latest: SaveCacheEntity): Boolean {
        val systemHash = saveCacheManager.get().calculateLocalSaveHash(savePath, latest.version, latest.emulatorId)
            ?: return false
        return systemHash != latest.contentHash &&
            !hasIdentity(latest.identityHash, savePath, latest.version, latest.emulatorId)
    }

    private suspend fun hasIdentity(known: String?, savePath: String, version: SaveVersion, emulatorId: String): Boolean =
        known != null && saveCacheManager.get().calculateLocalSaveIdentity(savePath, version, emulatorId) == known

    sealed interface DiskCheck {
        data object Matches : DiskCheck
        data object Adopted : DiskCheck
        data object Restored : DiskCheck
        data object Untouched : DiskCheck
        data object Failed : DiskCheck
        data object NoEmulatorUser : DiskCheck

        /**
         * The save on disk differs from the active one and is on another memory card than the one
         * last in step, so neither can be taken for the newer. Nothing was written.
         */
        data object OnAnotherCard : DiskCheck
        data class Unreadable(val dirPath: String) : DiskCheck
    }

    suspend fun checkDiskAgainstActive(
        version: SaveVersion,
        emulatorId: String,
        channelName: String?,
        secureSaves: Boolean,
        ownerUserId: Long?
    ): DiskCheck {
        val file = versionFiles.resolve(version) ?: return DiskCheck.Untouched
        return checkDiskAgainstActive(file, emulatorId, channelName, secureSaves, ownerUserId)
    }

    suspend fun checkDiskAgainstActive(
        file: VersionFile,
        emulatorId: String,
        channelName: String?,
        secureSaves: Boolean,
        ownerUserId: Long?
    ): DiskCheck = withContext(Dispatchers.IO) {
        val game = file.game
        val version = file.version
        val channel = channelName ?: SaveSyncApiClient.AUTOSAVE_SLOT_NAME
        if (isStateChannel(channel) || !game.runsOnThisDevice) {
            return@withContext DiskCheck.Untouched
        }
        val active = activeSaveRepository.getActiveRow(version)
        if (active?.isHardcore == true ||
            saveCacheDao.getMostRecent(version.gameId, version.romFileId, ownerUserId)?.isHardcore == true
        ) {
            Logger.debug(TAG, "[SaveSync] DISK gameId=${game.id} | hardcore save in play, leaving the disk to the hardcore gate")
            return@withContext DiskCheck.Untouched
        }
        if (active != null && active.emulatorId != emulatorId) {
            Logger.debug(TAG, "[SaveSync] DISK gameId=${game.id} | active cache id=${active.id} belongs to emulator=${active.emulatorId}, not $emulatorId; the cross-emulator migrator owns it")
            return@withContext DiskCheck.Untouched
        }
        reconcileDisk(file, emulatorId, channelName, active, secureSaves, ownerUserId, expectedExtension = null)
    }

    /**
     * The disk check against [active] for [emulatorId], whichever emulator wrote [active]. A
     * non-null [expectedExtension] writes nothing to a save path with another extension.
     */
    suspend fun reconcileDisk(
        file: VersionFile,
        emulatorId: String,
        channelName: String?,
        active: SaveCacheEntity?,
        secureSaves: Boolean,
        ownerUserId: Long?,
        expectedExtension: String?
    ): DiskCheck = withContext(Dispatchers.IO) {
        val game = file.game
        val version = file.version
        val channel = channelName ?: SaveSyncApiClient.AUTOSAVE_SLOT_NAME
        val client = apiClient.get()
        val coreName = client.resolveCoreForGame(game, emulatorId)
        val cacheManager = saveCacheManager.get()
        val savePath = when (val lookup = lookupSystemSave(file, emulatorId, coreName)) {
            is SaveLookup.Found -> lookup.path
            SaveLookup.Absent -> {
                if (active == null) return@withContext DiskCheck.Untouched
                val target = savePathResolver.constructSavePath(
                    file = file,
                    emulatorId = emulatorId,
                    coreName = coreName,
                    emulatorPackage = emulatorPackageFor(game)
                ) ?: return@withContext DiskCheck.Untouched
                return@withContext placeOnEmptyDisk(version, emulatorId, active, target, expectedExtension)
            }
            is SaveLookup.Unreadable -> {
                if (lookup.isAccessProblem) saveAccessNotices.record(lookup.dirPath, emulatorId)
                return@withContext DiskCheck.Unreadable(lookup.dirPath)
            }
        }

        val disk = when (val probe = cacheManager.probeLocalSave(savePath, version, emulatorId)) {
            is SaveCacheManager.LocalSaveProbe.Present -> probe
            SaveCacheManager.LocalSaveProbe.Unreadable -> return@withContext DiskCheck.Untouched
            SaveCacheManager.LocalSaveProbe.Absent -> {
                if (active == null) return@withContext DiskCheck.Untouched
                if (!saveHandlerRegistry.sigil.isRootWithoutUnclaimedSaves(version, emulatorId, savePath)) {
                    Logger.info(TAG, "[SaveSync] DISK gameId=${game.id} | no save found for this game, but other saves there may be its own, writing nothing | path=$savePath")
                    return@withContext DiskCheck.Untouched
                }
                return@withContext placeOnEmptyDisk(version, emulatorId, active, savePath, expectedExtension)
            }
        }

        if (active == null) {
            if (saveOwnershipTracker.claim(savePath, emulatorId) is SaveClaim.Foreign) return@withContext DiskCheck.Untouched
            if (isLastOfAnother(savePath, emulatorId, version)) return@withContext DiskCheck.Untouched
            Logger.info(TAG, "[SaveSync] DISK gameId=${game.id} | no active version, adopting the disk save | path=$savePath")
            return@withContext if (cacheSystemSave(version, emulatorId, savePath, channelName)) DiskCheck.Adopted else DiskCheck.Untouched
        }

        val judgement = diskJudge.judge(game.id, emulatorId, channel, savePath, disk, active, secureSaves, ownerUserId)
        val syncRow = judgement.syncRow
        val sigil = saveHandlerRegistry.sigil
        if (judgement.verdict != DiskVerdict.Matches && sigil.isOnAnotherCard(version, emulatorId)) {
            Logger.info(TAG, "[SaveSync] DISK gameId=${game.id} | the save on disk is on another memory card than the one last in step, leaving it | path=$savePath")
            return@withContext DiskCheck.OnAnotherCard
        }
        when (val verdict = judgement.verdict) {
            DiskVerdict.Matches -> {
                sigil.rememberCard(version, emulatorId)
                return@withContext DiskCheck.Matches
            }
            is DiskVerdict.Progress -> {
                Logger.info(TAG, "[SaveSync] DISK gameId=${game.id} | disk matches unsynced cache id=${verdict.cacheId}, keeping it as the active version")
                activeSaveRepository.activateCache(version, verdict.cacheId)
                return@withContext DiskCheck.Adopted
            }
            DiskVerdict.Foreign -> return@withContext DiskCheck.Untouched
            DiskVerdict.Adopt -> {
                Logger.info(TAG, "[SaveSync] DISK gameId=${game.id} | disk differs from active cache id=${active.id}, adopting it (Secure Saves off) | path=$savePath")
                cacheSystemSave(version, emulatorId, savePath, channelName)
                return@withContext DiskCheck.Adopted
            }
            DiskVerdict.ProtectThenRestore -> if (
                !isLastOfAnother(savePath, emulatorId, version) &&
                missedSaves.isMissed(savePath, emulatorId, disk, active, ownerUserId)
            ) {
                Logger.info(TAG, "[SaveSync] DISK gameId=${game.id} | disk holds a newer save from a session here that was never kept, adopting it over cache id=${active.id} | path=$savePath")
                return@withContext if (cacheSystemSave(version, emulatorId, savePath, channelName)) DiskCheck.Adopted else DiskCheck.Failed
            }
        }

        if (!hasExtension(savePath, expectedExtension)) return@withContext DiskCheck.Failed
        Logger.info(TAG, "[SaveSync] DISK gameId=${game.id} | disk differs from active cache id=${active.id}, restoring it (Secure Saves on) | path=$savePath")
        withContext(NonCancellable) {
            val rollbackId = when (val rollback = cacheManager.cacheAsRollback(version, emulatorId, savePath)) {
                is SaveCacheManager.CacheResult.Created -> rollback.cacheId
                is SaveCacheManager.CacheResult.Duplicate -> rollback.cacheId
                SaveCacheManager.CacheResult.Absent, SaveCacheManager.CacheResult.Failed -> return@withContext DiskCheck.Failed
            }
            val roots = cacheManager.archiveRootNames(active.id)
            val placed = client.clearSavesBeforeRestore(savePath, game.platformSlug, file.lookupId, roots, version, emulatorId) &&
                cacheManager.restoreSave(active.id, savePath, emulatorId)
            if (!placed) {
                val putBack = cacheManager.restoreSave(rollbackId, savePath, emulatorId)
                Logger.error(TAG, "[SaveSync] DISK gameId=${game.id} | restore of cache id=${active.id} failed; disk save put back from rollback id=$rollbackId ok=$putBack")
                return@withContext DiskCheck.Failed
            }
            val placedHash = cacheManager.calculateLocalSaveHash(savePath, version, emulatorId)
            if (syncRow != null && placedHash != null && syncRow.rommSaveId != null && syncRow.rommSaveId == active.rommSaveId) {
                saveSyncDao.updateLocalContentHash(
                    syncRow.id,
                    placedHash,
                    cacheManager.calculateLocalSaveIdentity(savePath, version, emulatorId)
                )
            }
            DiskCheck.Restored
        }
    }

    private suspend fun placeOnEmptyDisk(
        version: SaveVersion,
        emulatorId: String,
        active: SaveCacheEntity,
        target: String,
        expectedExtension: String?
    ): DiskCheck {
        if (!hasExtension(target, expectedExtension)) return DiskCheck.Failed
        if (saveHandlerRegistry.sigil.lacksEmulatorUser(version, emulatorId)) return DiskCheck.NoEmulatorUser
        Logger.info(TAG, "[SaveSync] DISK gameId=${version.gameId} | no save on disk for emulator=$emulatorId, placing active cache id=${active.id} | path=$target")
        if (!saveCacheManager.get().restoreSave(active.id, target, emulatorId)) return DiskCheck.Failed
        saveHandlerRegistry.sigil.rememberCard(version, emulatorId)
        return DiskCheck.Restored
    }

    private suspend fun isLastOfAnother(savePath: String, emulatorId: String, version: SaveVersion): Boolean =
        saveOwnershipTracker.otherGameAt(savePath, emulatorId, version) != null || sharedSaves.otherVersionAt(savePath, emulatorId, version) != null

    private fun hasExtension(path: String, expectedExtension: String?): Boolean {
        if (expectedExtension == null) return true
        val matches = File(path).extension.equals(expectedExtension, ignoreCase = true)
        if (!matches) {
            Logger.info(TAG, "[SaveSync] DISK | save path $path is not a .$expectedExtension file, writing nothing")
        }
        return matches
    }

    private suspend fun cacheSystemSave(
        version: SaveVersion,
        emulatorId: String,
        savePath: String,
        channelName: String?
    ): Boolean = withContext(NonCancellable + Dispatchers.IO) {
        val result = saveCacheManager.get().cacheCurrentSave(
            version = version,
            emulatorId = emulatorId,
            savePath = savePath,
            channelName = channelName,
            needsRemoteSync = true
        )
        result is SaveCacheManager.CacheResult.Created
    }

    suspend fun downloadPendingServerSaves(): Int = withContext(Dispatchers.IO) {
        if (accountSwitchMarkerStore.isSwitching()) {
            Logger.info(TAG, "[SaveSync] DOWNLOAD | account switch in progress, not writing save files")
            return@withContext 0
        }
        val pendingDownloads = saveSyncDao.getPendingDownloads(syncPreferencesRepository.getRommUserId())
        if (pendingDownloads.isEmpty()) {
            return@withContext 0
        }

        val serverSavesByGame = mutableMapOf<Long, List<RomMSave>?>()
        val livePaths = liveSavePath.perGame()
        val actionable = pendingDownloads.mapNotNull { entity ->
            val game = gameDao.getById(entity.gameId) ?: return@mapNotNull null
            if (entity.romFileId != SaveVersionKeys.ofMainFile(game)) return@mapNotNull null
            if (!game.runsOnThisDevice) {
                Logger.debug(TAG, "downloadPendingServerSaves: skipping non-installed gameId=${entity.gameId} silently")
                return@mapNotNull null
            }
            if (!sharedSaves.ownsSave(entity.version, entity.emulatorId)) {
                Logger.info(TAG, "[SaveSync] DOWNLOAD gameId=${entity.gameId} channel=${entity.channelName} | the save on this device is another version's, not replaced")
                return@mapNotNull null
            }
            if (isUnusedArchivedSlot(entity)) {
                Logger.info(TAG, "[SaveSync] DOWNLOAD gameId=${entity.gameId} channel=${entity.channelName} | archived save, not a slot; dropping its sync record")
                saveSyncDao.deleteById(entity.id)
                return@mapNotNull null
            }
            serverSaveGate.holdFor(entity.version, game.localPath, entity.channelName, entity.serverUpdatedAt)?.let { hold ->
                Logger.info(TAG, "[SaveSync] DOWNLOAD gameId=${entity.gameId} channel=${entity.channelName} | Not placed on disk: ${hold.reason}")
                if (hold is ServerSaveHold.Superseded && entity.syncStatus == SaveSyncEntity.STATUS_SERVER_NEWER) {
                    saveSyncDao.upsert(entity.copy(syncStatus = SaveSyncEntity.STATUS_SYNCED))
                }
                return@mapNotNull null
            }
            val livePath = livePaths.currentLocalSavePath(entity, game)
            val movedSinceUpload = localMovedSinceUpload(entity, livePath, entity.version, entity.emulatorId)
            val untrackedLocalSave = !movedSinceUpload && holdsUntrackedLocalSave(entity, game)
            if ((movedSinceUpload || untrackedLocalSave) && settleWhenDiskMatchesServer(entity, livePath, game, serverSavesByGame)) {
                return@mapNotNull null
            }
            if (movedSinceUpload) {
                if (entity.syncStatus != SaveSyncEntity.STATUS_CONFLICT) {
                    saveSyncDao.upsert(entity.copy(syncStatus = SaveSyncEntity.STATUS_CONFLICT))
                }
                Logger.warn(
                    TAG,
                    "downloadPendingServerSaves: gameId=${entity.gameId} channel=${entity.channelName} changed locally since its last upload; leaving it as a conflict rather than overwriting"
                )
                return@mapNotNull null
            }
            if (untrackedLocalSave) {
                if (entity.syncStatus != SaveSyncEntity.STATUS_CONFLICT) {
                    saveSyncDao.upsert(entity.copy(syncStatus = SaveSyncEntity.STATUS_CONFLICT))
                }
                Logger.warn(
                    TAG,
                    "downloadPendingServerSaves: gameId=${entity.gameId} channel=${entity.channelName} has a save on disk with no sync record proving it older than the server's; leaving it as a conflict rather than overwriting"
                )
                return@mapNotNull null
            }
            entity to game
        }
        if (actionable.isEmpty()) {
            return@withContext 0
        }

        for ((entity, game) in actionable) {
            syncQueueManager.addOperation(
                SyncOperation(
                    gameId = entity.gameId,
                    gameName = game.title,
                    coverPath = gameArtDao.resolved(entity.gameId).coverPath,
                    direction = SyncDirection.DOWNLOAD,
                    status = SyncStatus.PENDING
                )
            )
        }

        var downloaded = 0
        val client = apiClient.get()

        for ((syncEntity, _) in actionable) {
            syncQueueManager.updateOperation(syncEntity.gameId) { it.copy(status = SyncStatus.IN_PROGRESS) }

            val result = client.downloadSave(syncEntity.version, syncEntity.emulatorId, syncEntity.channelName, knownServerSaveId = syncEntity.rommSaveId)
            Logger.info(TAG, "[SaveSync] DOWNLOAD gameId=${syncEntity.gameId} channel=${syncEntity.channelName} status=${syncEntity.syncStatus} | pending download result=$result")
            when (result) {
                is SaveSyncResult.Success -> if (result.noOp) {
                    syncQueueManager.removeOperation(syncEntity.gameId)
                } else {
                    syncQueueManager.completeOperation(syncEntity.gameId)
                    downloaded++
                }
                is SaveSyncResult.NoSaveFound,
                is SaveSyncResult.NotConfigured -> {
                    syncQueueManager.removeOperation(syncEntity.gameId)
                    Logger.debug(TAG, "downloadPendingServerSaves: skipping gameId=${syncEntity.gameId} | result=$result")
                }
                is SaveSyncResult.NeedsHardcoreResolution -> {
                    saveSyncDao.upsert(syncEntity.copy(syncStatus = SaveSyncEntity.STATUS_NEEDS_HARDCORE_RESOLUTION))
                    syncQueueManager.removeOperation(syncEntity.gameId)
                    Logger.info(TAG, "downloadPendingServerSaves: gameId=${syncEntity.gameId} needs hardcore resolution; parked row as ${SaveSyncEntity.STATUS_NEEDS_HARDCORE_RESOLUTION} and dropped from bulk queue")
                }
                is SaveSyncResult.Error -> {
                    syncQueueManager.completeOperation(syncEntity.gameId, result.message)
                }
                else -> {
                    syncQueueManager.completeOperation(syncEntity.gameId, "Download failed")
                }
            }
        }

        downloaded
    }

    suspend fun syncSavesForNewDownload(version: SaveVersion, rommId: Long, emulatorId: String) = withContext(Dispatchers.IO) {
        val gameId = version.gameId
        val prefs = syncPreferencesRepository.preferences.first()
        if (!prefs.saveSyncEnabled) return@withContext

        val client = apiClient.get()
        val serverSaves = try {
            client.checkSavesForGame(version, rommId)
        } catch (e: SaveInventoryUnavailableException) {
            Logger.warn(TAG, "[SaveSync] NEW_DOWNLOAD gameId=$gameId | Server saves unavailable, skipping: ${e.message}")
            return@withContext
        }.filterNot { SaveSyncApiClient.isStateShapedSave(it) }
        if (serverSaves.isEmpty()) return@withContext

        val game = versionFiles.resolve(version)?.game ?: return@withContext
        val romBaseName = game.localPath?.let { File(it).nameWithoutExtension }

        val canonicalEmulatorId = if (emulatorId.isBlank() || emulatorId == "default") {
            client.resolveEmulatorForGame(game) ?: run {
                Logger.warn(TAG, "syncSavesForNewDownload: cannot resolve canonical emulator for gameId=$gameId; skipping")
                return@withContext
            }
        } else emulatorId

        val slotOf = serverSaves.associateWith { save ->
            SaveSyncApiClient.syncKeyOf(SaveSyncApiClient.resolveServerChannelName(save, romBaseName))
        }
        val head = serverSaves
            .filter { slotOf[it] == SaveSyncApiClient.AUTOSAVE_SLOT_NAME && !SaveSyncApiClient.isArchivedSave(it) }
            .maxByOrNull { SaveSyncApiClient.parseTimestamp(it.updatedAt) }
            ?: serverSaves.maxByOrNull { SaveSyncApiClient.parseTimestamp(it.updatedAt) }
            ?: return@withContext

        var cached = 0
        for (serverSave in serverSaves.sortedBy { SaveSyncApiClient.parseTimestamp(it.updatedAt) }) {
            if (serverSave.id == head.id) continue
            if (client.downloadToCache(serverSave.id, version, slotOf[serverSave]) != null) cached++
        }

        val headSlot = slotOf[head]
        if (!sharedSaves.ownsSave(version, canonicalEmulatorId)) {
            client.downloadToCache(head.id, version, headSlot)
            Logger.info(TAG, "syncSavesForNewDownload: gameId=$gameId | the save on this device is another version's, head saveId=${head.id} cached only")
            return@withContext
        }
        val result = client.downloadSave(
            version, canonicalEmulatorId, headSlot, skipBackup = false, knownServerSaveId = head.id, placeOutsideChannel = true
        )
        Logger.info(TAG, "syncSavesForNewDownload: gameId=$gameId | history cached=$cached of ${serverSaves.size - 1}, head saveId=${head.id} slot=$headSlot placed=${result::class.simpleName}")
        if (result is SaveSyncResult.Error) {
            Logger.error(TAG, "syncSavesForNewDownload: failed to place head '${head.fileName}': ${result.message}")
        }
    }

    suspend fun isUnusedArchivedSlot(entity: SaveSyncEntity): Boolean {
        val channel = entity.channelName?.takeIf(SaveSyncApiClient::isStampedName) ?: return false
        return activeSaveRepository.getActiveChannel(entity.version) != channel &&
            saveCacheDao.getMostRecentInChannel(entity.gameId, entity.romFileId, entity.ownerUserId, channel) == null
    }

    private suspend fun holdsUntrackedLocalSave(entity: SaveSyncEntity, game: GameEntity): Boolean {
        if (entity.lastUploadedHash != null || entity.localContentHash != null) return false
        if (activeSaveRepository.getActiveRow(entity.version) != null) return false
        val path = when (val lookup = lookupSystemSave(VersionFile.ofMain(game), entity.emulatorId)) {
            is SaveLookup.Found -> lookup.path
            SaveLookup.Absent -> return false
            is SaveLookup.Unreadable -> return true
        }
        return saveCacheManager.get().probeLocalSave(path, entity.version, entity.emulatorId) !is SaveCacheManager.LocalSaveProbe.Absent
    }

    private suspend fun settleWhenDiskMatchesServer(
        entity: SaveSyncEntity,
        livePath: String?,
        game: GameEntity,
        serverSavesByGame: MutableMap<Long, List<RomMSave>?>
    ): Boolean {
        val path = livePath ?: return false
        val rommId = game.rommId ?: return false
        if (!fileAccessLayer.exists(path)) return false
        val serverSaves = serverSavesByGame.getOrPut(game.id) {
            try {
                apiClient.get().checkSavesForGame(entity.version, rommId)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Logger.warn(TAG, "[SaveSync] DOWNLOAD gameId=${game.id} | Server saves unavailable for the conflict check: ${e.message}")
                null
            }
        } ?: return false
        val romBaseName = game.localPath?.let { File(it).nameWithoutExtension }
        val bucket = saveBucketOf(entity.channelName, romBaseName)
        val newest = serverSaves
            .filter { !SaveSyncApiClient.isStateShapedSave(it) && saveBucketOf(it.slot, romBaseName) == bucket }
            .maxByOrNull { SaveSyncApiClient.parseTimestamp(it.updatedAt) }
            ?: return false
        val serverHash = newest.contentHash ?: return false
        val liveHash = saveCacheManager.get().calculateLocalSaveHash(path, entity.version, entity.emulatorId) ?: return false
        if (liveHash != serverHash) return false
        saveSyncDao.upsert(
            entity.copy(
                syncStatus = SaveSyncEntity.STATUS_SYNCED,
                rommSaveId = newest.id,
                serverUpdatedAt = SaveSyncApiClient.parseTimestamp(newest.updatedAt),
                lastUploadedHash = liveHash,
                localContentHash = liveHash
            )
        )
        Logger.info(
            TAG,
            "[SaveSync] DOWNLOAD gameId=${game.id} channel=${entity.channelName} | Disk already holds server save ${newest.id}, marked synced without writing"
        )
        return true
    }

    private fun saveBucketOf(channelName: String?, romBaseName: String?): String =
        if (SaveSyncApiClient.isLatestBucket(channelName, romBaseName)) SaveSyncApiClient.AUTOSAVE_SLOT_NAME
        else channelName.orEmpty()

    private suspend fun localMovedSinceUpload(
        existing: SaveSyncEntity?,
        livePath: String?,
        version: SaveVersion,
        emulatorId: String
    ): Boolean {
        if (existing == null) return false
        val path = livePath ?: return false
        val transferredForms = setOfNotNull(existing.lastUploadedHash, existing.localContentHash)
        if (transferredForms.isEmpty() || !fileAccessLayer.exists(path)) return false
        val liveHash = saveCacheManager.get().calculateLocalSaveHash(path, version, emulatorId) ?: return false
        return liveHash !in transferredForms && !hasIdentity(existing.localIdentityHash, path, version, emulatorId)
    }

    /**
     * Compares the server's saves with this device's for the main file of every downloaded game.
     */
    suspend fun forceSaveCheck(): ForceSaveCheckResult = withContext(Dispatchers.IO) {
        val prefs = syncPreferencesRepository.preferences.first()
        if (!prefs.saveSyncEnabled) return@withContext ForceSaveCheckResult(0, 0, "Save sync disabled")

        val ownerUserId = syncPreferencesRepository.getRommUserId()
        val client = apiClient.get()
        val downloadedIds = gameDao.getDownloadedRommGameIds()
        val downloadedGames = gameDao.getByIdsChunked(downloadedIds)
        var inspected = 0
        var queued = 0
        val livePaths = liveSavePath.perGame()

        for (game in downloadedGames) {
            val rommId = game.rommId ?: continue
            val emulatorId = client.resolveEmulatorForGame(game) ?: continue
            val romBaseName = game.localPath?.let { File(it).nameWithoutExtension }
            val heldHashByRow = saveSyncDao.getByGame(game.id, MAIN_FILE, ownerUserId).associate { it.id to it.lastUploadedHash }
            val serverSaves = try {
                client.checkSavesForGame(SaveVersionKeys.mainOf(game.id), rommId)
            } catch (e: SaveInventoryUnavailableException) {
                Logger.warn(TAG, "[SaveSync] RECONCILE gameId=${game.id} | Server saves unavailable, skipping: ${e.message}")
                continue
            }
            if (serverSaves.isEmpty()) continue
            inspected++

            val firstTimeForGame = heldHashByRow.isEmpty()

            val latestPerChannel = serverSaves
                .filter { !SaveSyncApiClient.isStateShapedSave(it) && !SaveSyncApiClient.isArchivedSave(it) }
                .groupBy { save -> SaveSyncApiClient.resolveServerChannelName(save, romBaseName) }
                .mapValues { (_, saves) ->
                    saves.maxByOrNull { SaveSyncApiClient.parseTimestamp(it.updatedAt) }
                }
                .values
                .filterNotNull()

            for (latest in latestPerChannel) {
                val channelName = SaveSyncApiClient.resolveServerChannelName(latest, romBaseName)
                val syncKey = SaveSyncApiClient.syncKeyOf(channelName)
                val existing = saveSyncDao.getByGameEmulatorAndChannel(game.id, MAIN_FILE, emulatorId, syncKey, ownerUserId)
                val serverTime = SaveSyncApiClient.parseTimestamp(latest.updatedAt)
                val livePath = livePaths.currentLocalSavePath(existing, game)
                val localPresent = livePath?.let { File(it).exists() } == true
                if (existing != null && localPresent) {
                    val heldHash = heldHashByRow[existing.id]
                    val hashKnown = heldHash != null && latest.contentHash != null
                    if (hashKnown) {
                        if (heldHash == latest.contentHash) continue
                    } else if (existing.rommSaveId == latest.id && existing.serverUpdatedAt == serverTime) {
                        continue
                    }
                }

                val isActiveChannel = channelName == null ||
                    channelName.equals(SaveSyncApiClient.AUTOSAVE_SLOT_NAME, ignoreCase = true) ||
                    channelName.equals(SaveSyncApiClient.DEFAULT_SAVE_NAME, ignoreCase = true)
                val wouldDownload = firstTimeForGame || isActiveChannel
                val localMoved = wouldDownload && localMovedSinceUpload(existing, livePath, SaveVersionKeys.mainOf(game.id), emulatorId)
                val status = when {
                    localMoved -> SaveSyncEntity.STATUS_CONFLICT
                    wouldDownload -> SaveSyncEntity.STATUS_SERVER_NEWER
                    else -> SaveSyncEntity.STATUS_SYNCED
                }
                if (localMoved) {
                    Logger.warn(
                        TAG,
                        "forceSaveCheck: gameId=${game.id} channel=$channelName changed on both sides; parking a conflict instead of overwriting the local save"
                    )
                }

                saveSyncDao.upsert(
                    SaveSyncEntity(
                        id = existing?.id ?: 0,
                        gameId = game.id, romFileId = existing?.romFileId ?: MAIN_FILE,
                        rommId = rommId,
                        emulatorId = emulatorId,
                        channelName = syncKey,
                        rommSaveId = latest.id,
                        localSavePath = existing?.localSavePath,
                        localUpdatedAt = existing?.localUpdatedAt,
                        serverUpdatedAt = serverTime,
                        lastSyncedAt = existing?.lastSyncedAt,
                        syncStatus = status,
                        lastUploadedHash = existing?.lastUploadedHash,
                        localContentHash = existing?.localContentHash,
                        localIdentityHash = existing?.localIdentityHash,
                        lastSyncDeviceId = existing?.lastSyncDeviceId,
                        lastSyncDeviceName = existing?.lastSyncDeviceName,
                        userSelectedRestorePoint = existing?.userSelectedRestorePoint ?: false,
                        userSelectedRestorePointAt = existing?.userSelectedRestorePointAt,
                        ownerUserId = existing?.ownerUserId ?: ownerUserId
                    )
                )
                if (status == SaveSyncEntity.STATUS_SERVER_NEWER) queued++
            }
        }
        val downloaded = downloadPendingServerSaves()
        Logger.info(TAG, "forceSaveCheck: inspected=$inspected queued=$queued downloaded=$downloaded")
        ForceSaveCheckResult(inspected = inspected, queued = queued, message = null, downloaded = downloaded)
    }

    data class ForceSaveCheckResult(
        val inspected: Int,
        val queued: Int,
        val message: String?,
        val downloaded: Int = 0
    )

    companion object {
        private const val TAG = "SaveSyncOrchestrator"
        private val STATE_CHANNEL_PATTERN = Regex("""^state_""", RegexOption.IGNORE_CASE)

        fun isStateChannel(channel: String): Boolean = STATE_CHANNEL_PATTERN.containsMatchIn(channel)
    }
}
