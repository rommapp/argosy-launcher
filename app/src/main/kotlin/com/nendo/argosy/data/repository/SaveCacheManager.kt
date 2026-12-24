package com.nendo.argosy.data.repository

import android.content.Context
import android.util.Log
import com.nendo.argosy.util.Logger
import com.nendo.argosy.data.emulator.EmulatorResolver
import com.nendo.argosy.data.emulator.packageForEmulator
import com.nendo.argosy.data.emulator.SavePathRegistry
import com.nendo.argosy.data.local.dao.GameDao
import com.nendo.argosy.data.local.dao.PendingSyncQueueDao
import com.nendo.argosy.data.local.dao.SaveCacheDao
import com.nendo.argosy.data.local.dao.SaveOwnershipDao
import com.nendo.argosy.data.local.dao.SaveSyncDao
import com.nendo.argosy.data.local.dao.isServerBacked
import com.nendo.argosy.data.local.entity.GameEntity
import com.nendo.argosy.data.local.entity.SaveCacheEntity
import com.nendo.argosy.data.local.entity.SaveSyncEntity
import com.nendo.argosy.data.emulator.SwitchTitleIds
import com.nendo.argosy.data.platform.PlatformDefinitions
import com.nendo.argosy.data.preferences.SyncPreferencesRepository
import com.nendo.argosy.data.remote.romm.RomMConnectionManager
import com.nendo.argosy.data.storage.FileAccessLayer
import com.nendo.argosy.data.storage.isProvenAbsent
import com.nendo.argosy.data.sync.ArchiveRoot
import com.nendo.argosy.data.sync.ResolvedSaveUnit
import com.nendo.argosy.data.sync.SaveArchiver
import com.nendo.argosy.data.sync.SaveBytes
import com.nendo.argosy.data.sync.SaveOwnershipTracker
import com.nendo.argosy.data.sync.SavePathResolver
import com.nendo.argosy.data.sync.SaveUnitResolver
import com.nendo.argosy.data.sync.SaveVersion
import com.nendo.argosy.data.sync.SaveVersionKeys
import com.nendo.argosy.data.sync.VersionFileResolver
import com.nendo.argosy.data.sync.version
import com.nendo.argosy.data.sync.platform.GciSaveHandler
import com.nendo.argosy.data.sync.platform.PlatformSaveHandlerRegistry
import com.nendo.argosy.data.sync.platform.ReadBudgetFileAccess
import com.nendo.argosy.data.sync.platform.SigilCollect
import com.nendo.argosy.data.sync.platform.SigilRestore
import com.nendo.argosy.data.sync.platform.SigilSaveHandler
import com.nendo.argosy.data.sync.platform.SwitchSaveHandler
import com.nendo.argosy.domain.model.SaveSlotClassifier
import com.nendo.argosy.domain.model.SaveSlotKind
import com.nendo.argosy.util.SaveDebugLogger
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.withContext
import java.io.File
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class SaveCacheManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val saveCacheDao: SaveCacheDao,
    private val saveSyncDao: SaveSyncDao,
    private val pendingSyncQueueDao: PendingSyncQueueDao,
    private val gameDao: GameDao,
    private val syncPreferencesRepository: SyncPreferencesRepository,
    private val savePathResolver: SavePathResolver,
    private val saveArchiver: SaveArchiver,
    private val fal: FileAccessLayer,
    private val saveHandlerRegistry: PlatformSaveHandlerRegistry,
    private val saveOwnershipTracker: SaveOwnershipTracker,
    private val saveOwnershipDao: SaveOwnershipDao,
    private val saveUnitResolver: SaveUnitResolver,
    private val gciSaveHandler: GciSaveHandler,
    private val sigilSaveHandler: SigilSaveHandler,
    private val emulatorResolver: EmulatorResolver,
    private val connectionManager: dagger.Lazy<RomMConnectionManager>,
    private val versionFiles: VersionFileResolver
) {
    private val TIMESTAMP_FORMAT = DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss")
        .withZone(ZoneId.systemDefault())

    companion object {
        private const val TAG = "SaveCacheManager"
        private const val SWITCH_TITLE_ID_LENGTH = 16
        private const val COPY_DIR_SUFFIX = "_copy"
        const val UNIT_CACHE_SUFFIX = ".unit.zip"
        private val RZIP_MAGIC = "#RZIPv".toByteArray(Charsets.US_ASCII)

        private const val MIN_UNLOCKED_SLOTS = 5
        const val LARGE_CACHE_COPIES = 3
        const val LARGE_CACHE_BYTES = 3L * 1024 * 1024 * 1024

        internal fun thinnedLocalVersionIds(
            caches: List<SaveCacheEntity>,
            keepNewest: Int,
            zone: ZoneId
        ): Set<Long> =
            caches.sortedByDescending { it.cachedAt }
                .drop(keepNewest)
                .groupBy { it.cachedAt.atZone(zone).toLocalDate() }
                .values
                .flatMap { day -> day.drop(1) }
                .map { it.id }
                .toSet()
    }

    sealed class CacheResult {
        data class Created(val timestamp: Long, val cacheId: Long = 0) : CacheResult()
        data class Duplicate(val cacheId: Long, val contentHash: String) : CacheResult()
        data object Failed : CacheResult()

        /**
         * No save for the game exists at the save root.
         * [Failed] covers a save that exists, or may exist, and was not cached.
         */
        data object Absent : CacheResult()

        val success: Boolean get() = this is Created || this is Duplicate
    }

    sealed interface LocalSaveProbe {
        data object Absent : LocalSaveProbe
        data object Unreadable : LocalSaveProbe

        /**
         * [contentHash] covers everything the save travels with, a cartridge clock included.
         * [identityHash] covers the save alone, null when nothing tells the two apart.
         */
        data class Present(val contentHash: String, val identityHash: String? = null) : LocalSaveProbe {
            /**
             * Whether this is the save the known hashes in [known] belong to, its clock aside.
             */
            fun isAnyOf(known: Collection<String?>): Boolean = contentHash in known || (identityHash != null && identityHash in known)
        }
    }

    private val cacheBaseDir: File
        get() = com.nendo.argosy.util.AppPaths.saveCacheDir(context.filesDir)

    private suspend fun cacheRelativeDir(ownerUserId: Long?, version: SaveVersion, timestamp: String): String =
        "${com.nendo.argosy.util.AppPaths.ownerCacheSegment(ownerUserId)}${versionFiles.cacheFolderOf(version)}/$timestamp"

    private suspend fun gameOf(version: SaveVersion): GameEntity? = versionFiles.resolve(version)?.game

    suspend fun cacheCurrentSave(
        version: SaveVersion,
        emulatorId: String,
        savePath: String,
        channelName: String? = null,
        isLocked: Boolean = false,
        cheatsUsed: Boolean = false,
        isHardcore: Boolean = false,
        slotName: String? = null,
        skipDuplicateCheck: Boolean = false,
        needsRemoteSync: Boolean = false,
        precomputedContentHash: String? = null,
        coreName: String? = null,
        claimNewSaves: Boolean = false
    ): CacheResult = withContext(Dispatchers.IO) {
        val (gameId, romFileId) = version
        @Suppress("NAME_SHADOWING")
        val channelName = resolveDefaultChannel(channelName, isHardcore)
        val secureSaves = syncPreferencesRepository.isSecureSaves()
        val serverBacked = isServerBacked(gameId)
        val ownerUserId = historyOwner(serverBacked)
        @Suppress("NAME_SHADOWING")
        val needsRemoteSync = needsRemoteSync && serverBacked
        val sigil = when (val collected = sigilSaveHandler.collect(version, emulatorId, claimNewSaves)) {
            SigilCollect.NotRouted -> null
            is SigilCollect.Found -> collected
            SigilCollect.Absent -> {
                Logger.debug(TAG, "No save to cache for game $gameId under $emulatorId")
                return@withContext CacheResult.Absent
            }
            is SigilCollect.Unreadable -> {
                if (isEmptySaveFile(savePath)) {
                    Logger.debug(TAG, "Save for game $gameId under $emulatorId is an empty file, nothing to cache")
                    return@withContext CacheResult.Absent
                }
                Logger.warn(TAG, "Save for game $gameId under $emulatorId is unreadable: ${collected.reason}")
                return@withContext CacheResult.Failed
            }
        }
        if (sigil == null && isEmptySaveFile(savePath)) {
            Logger.debug(TAG, "Save for game $gameId under $emulatorId is an empty file, nothing to cache")
            return@withContext CacheResult.Absent
        }
        if (sigil == null && !fal.exists(savePath)) {
            Logger.warn(TAG,"Save file does not exist: $savePath")
            return@withContext CacheResult.Failed
        }

        if (!fal.prepareSaveAccess(savePath)) {
            Logger.warn(TAG, "Save folder access could not be prepared, not caching: $savePath")
            sigil?.bytes?.release()
            return@withContext CacheResult.Failed
        }
        val saveFile = fal.getTransformedFile(savePath)
        var tempFile: File? = null
        val unit = if (sigil != null || fal.isDirectory(savePath)) null else multiMemberUnit(version, emulatorId, savePath, coreName)

        try {
            val archived = archiveForCache(version, savePath, saveFile, unit, precomputedContentHash, sigil)
                ?: return@withContext CacheResult.Failed
            tempFile = archived.tempFile
            val contentHash = archived.contentHash
            val tempOrSource = archived.source

            val identityHash = archived.identityHash
                ?: unit?.unit?.identityHash?.takeIf { it.isNotEmpty() }
                ?: contentHash
            val identityKnown = unit != null || archived.identityHash != null

            if (!skipDuplicateCheck) {
                val existingWithHash = saveCacheDao.getAllByGameChannelAndHash(gameId, romFileId, ownerUserId, channelName, contentHash).firstOrNull()
                    ?: identityHash.takeIf { identityKnown }?.let { saveCacheDao.getLatestByGameChannelAndIdentity(gameId, romFileId, ownerUserId, channelName, it) }
                    ?: identityHash.takeIf { identityKnown }?.let { saveCacheDao.getAllByGameChannelAndHash(gameId, romFileId, ownerUserId, channelName, it).lastOrNull() }
                if (existingWithHash != null) {
                    Log.d(TAG, "Duplicate save detected for game $gameId (hash=$contentHash, identity=$identityHash, hardcore=$isHardcore), skipping cache")
                    SaveDebugLogger.logCacheDuplicate(
                        gameId = gameId,
                        gameName = null,
                        channel = channelName,
                        contentHash = contentHash
                    )
                    tempFile?.delete()
                    if (channelName != null) saveCacheDao.setActiveRow(gameId, romFileId, ownerUserId, existingWithHash.id)
                    if (!secureSaves && !isHardcore) recordLocalWriteAnchor(version, emulatorId, channelName, savePath, ownerUserId, createMissing = false)
                    saveOwnershipTracker.record(savePath, emulatorId, contentHash, version, channelName, deviceScoped = !serverBacked)
                    return@withContext CacheResult.Duplicate(existingWithHash.id, contentHash)
                }
            }

            val now = Instant.now()
            val timestamp = TIMESTAMP_FORMAT.format(now)
            val relativeDir = cacheRelativeDir(ownerUserId, version, timestamp)
            val gameDir = File(cacheBaseDir, relativeDir)
            gameDir.mkdirs()

            val (cachePath, cachedFile) = if (archived.isArchive) {
                val zipName = archived.fileName
                    ?: if (unit != null) "${unit.unit.key}$UNIT_CACHE_SUFFIX" else "save.zip"
                val finalZip = File(gameDir, zipName)
                tempOrSource.renameTo(finalZip).let { renamed ->
                    if (!renamed) {
                        tempOrSource.copyTo(finalZip, overwrite = true)
                        tempOrSource.delete()
                    }
                }
                tempFile = null
                "$relativeDir/$zipName" to finalZip
            } else {
                val destFile = File(gameDir, saveFile.name)
                saveFile.copyTo(destFile, overwrite = true)
                "$relativeDir/${saveFile.name}" to destFile
            }

            if (isHardcore && !connectionManager.get().snapshotsEnabled()) {
                saveArchiver.appendHardcoreTrailer(cachedFile)
            }

            val saveSize = cachedFile.length()

            if (slotName != null) {
                val existing = saveCacheDao.getByGameAndSlot(gameId, romFileId, ownerUserId, slotName)
                if (existing != null) {
                    val oldFile = File(cacheBaseDir, existing.cachePath)
                    oldFile.delete()
                    oldFile.parentFile?.takeIf { it.listFiles()?.isEmpty() == true }?.delete()
                    saveCacheDao.deleteById(existing.id)
                    Log.d(TAG, "Replaced existing slot '$slotName' for game $gameId")
                }
            }

            val entity = SaveCacheEntity(
                gameId = gameId, romFileId = romFileId,
                emulatorId = emulatorId,
                cachedAt = now,
                saveSize = saveSize,
                cachePath = cachePath,
                note = channelName,
                isLocked = isLocked,
                contentHash = contentHash,
                identityHash = identityHash,
                cheatsUsed = cheatsUsed,
                isHardcore = isHardcore,
                slotName = slotName,
                channelName = channelName,
                needsRemoteSync = needsRemoteSync,
                ownerUserId = ownerUserId,
                saveFormat = formatOf(sigil)
            )
            val insertedId = saveCacheDao.insert(entity)

            if (channelName != null) {
                saveCacheDao.setActiveRow(gameId, romFileId, ownerUserId, insertedId)
                saveCacheDao.clearDirtyFlagForChannel(gameId, romFileId, ownerUserId, channelName, excludeId = insertedId)
            } else {
                saveCacheDao.clearDirtyFlagForLatest(gameId, romFileId, ownerUserId)
            }
            if (!secureSaves && !isHardcore) recordLocalWriteAnchor(version, emulatorId, channelName, savePath, ownerUserId, createMissing = false)
            saveOwnershipTracker.record(savePath, emulatorId, contentHash, version, channelName, deviceScoped = !serverBacked)
            val slotInfo = when {
                isHardcore -> " [HARDCORE]"
                channelName != null -> " (channel: $channelName)"
                else -> ""
            }
            Log.d(TAG, "Cached save for game $gameId at $cachePath (hash=$contentHash)$slotInfo")

            SaveDebugLogger.logCacheCreated(
                gameId = gameId,
                gameName = null,
                channel = channelName,
                sizeBytes = saveSize,
                contentHash = contentHash,
                isHardcore = isHardcore,
                needsRemoteSync = needsRemoteSync,
                emulatorId = emulatorId
            )

            pruneOldCaches(version, ownerUserId)
            CacheResult.Created(now.toEpochMilli(), insertedId)
        } catch (e: CancellationException) {
            tempFile?.delete()
            throw e
        } catch (e: Exception) {
            Logger.error(TAG,"Failed to cache save", e)
            tempFile?.delete()
            CacheResult.Failed
        }
    }

    /**
     * Files a server save into the cache under [savedName], the name the server gave it, whatever
     * [downloadedFile] is called. [activate] decides whether the new row also becomes the game's
     * active save and the game's dirty flags are cleared; a history fill passes false so the save
     * the user resumes from does not move under them.
     */
    suspend fun cacheServerDownload(
        version: SaveVersion,
        emulatorId: String,
        downloadedFile: File,
        savedName: String,
        channelName: String?,
        activate: Boolean,
        serverTimestamp: Instant? = null,
        isLocked: Boolean = false,
        needsRemoteSync: Boolean = false,
        rommSaveId: Long? = null
    ): CacheResult = withContext(Dispatchers.IO) {
        val (gameId, romFileId) = version
        @Suppress("NAME_SHADOWING")
        val channelName = resolveDefaultChannel(channelName, isHardcore = false)
        val ownerUserId = syncPreferencesRepository.getRommUserId()
        if (!downloadedFile.exists() || downloadedFile.length() == 0L) {
            Logger.warn(TAG,"Downloaded file missing or empty: ${downloadedFile.absolutePath}")
            return@withContext CacheResult.Failed
        }

        try {
            val isZip = downloadedFile.inputStream().use { input ->
                val magic = ByteArray(2)
                input.read(magic) == 2 &&
                    magic[0] == 0x50.toByte() &&
                    magic[1] == 0x4B.toByte()
            }

            val contentHash = if (isZip) {
                saveArchiver.calculateZipHash(downloadedFile)
            } else {
                saveArchiver.calculateFileHash(downloadedFile)
            }

            val now = serverTimestamp ?: Instant.now()
            val timestamp = TIMESTAMP_FORMAT.format(now)
            val relativeDir = cacheRelativeDir(ownerUserId, version, timestamp)
            val gameDir = File(cacheBaseDir, relativeDir)
            gameDir.mkdirs()

            val (cachePath, cachedFile) = if (isZip) {
                val zipName = if (downloadIsUnitBundle(version, emulatorId, downloadedFile)) "save$UNIT_CACHE_SUFFIX" else "save.zip"
                val finalZip = File(gameDir, zipName)
                downloadedFile.copyTo(finalZip, overwrite = true)
                "$relativeDir/$zipName" to finalZip
            } else {
                val destFile = File(gameDir, savedName)
                downloadedFile.copyTo(destFile, overwrite = true)
                "$relativeDir/$savedName" to destFile
            }

            val saveSize = cachedFile.length()

            val entity = SaveCacheEntity(
                gameId = gameId, romFileId = romFileId,
                emulatorId = emulatorId,
                cachedAt = now,
                saveSize = saveSize,
                cachePath = cachePath,
                note = channelName,
                isLocked = isLocked,
                contentHash = contentHash,
                channelName = channelName,
                needsRemoteSync = needsRemoteSync,
                rommSaveId = rommSaveId,
                ownerUserId = ownerUserId,
                serverCurrentAtSync = true
            )
            val insertedId = saveCacheDao.insert(entity)

            if (activate) {
                saveCacheDao.setActiveRow(gameId, romFileId, ownerUserId, insertedId)
                saveCacheDao.clearDirtyFlagForLatest(gameId, romFileId, ownerUserId)
            }

            Log.d(TAG, "Cached server download for game $gameId at $cachePath (zip=$isZip, channel=$channelName, activate=$activate)")

            SaveDebugLogger.logCacheCreated(
                gameId = gameId,
                gameName = null,
                channel = channelName,
                sizeBytes = saveSize,
                contentHash = contentHash,
                isHardcore = false,
                needsRemoteSync = needsRemoteSync,
                emulatorId = emulatorId
            )

            pruneOldCaches(version, ownerUserId)
            CacheResult.Created(now.toEpochMilli(), insertedId)
        } catch (e: Exception) {
            Logger.error(TAG,"Failed to cache server download", e)
            CacheResult.Failed
        }
    }

    /**
     * Files [archive], a zip of a save that no emulator on this device reads, in the history of
     * [version] under [emulatorId], stored as [fileName]. The row never becomes the active save and
     * is never queued for upload. Returns [CacheResult.Duplicate] for a zip whose content [version]
     * already holds.
     */
    suspend fun cacheArchive(
        version: SaveVersion,
        emulatorId: String,
        archive: File,
        fileName: String
    ): CacheResult = withContext(Dispatchers.IO) {
        val (gameId, romFileId) = version
        if (!archive.isFile || archive.length() == 0L) {
            Logger.warn(TAG, "Archive missing or empty: ${archive.absolutePath}")
            return@withContext CacheResult.Failed
        }
        try {
            val ownerUserId = historyOwner(isServerBacked(gameId))
            val contentHash = saveArchiver.calculateZipHash(archive)
            saveCacheDao.getByGameAndHash(gameId, romFileId, ownerUserId, contentHash)?.let { existing ->
                Log.d(TAG, "Archive for game $gameId already cached as ${existing.id} (hash=$contentHash)")
                return@withContext CacheResult.Duplicate(existing.id, contentHash)
            }
            val now = Instant.now()
            val relativeDir = cacheRelativeDir(ownerUserId, version, TIMESTAMP_FORMAT.format(now))
            val dir = File(cacheBaseDir, relativeDir)
            dir.mkdirs()
            val cachedFile = File(dir, fileName)
            archive.copyTo(cachedFile, overwrite = true)
            val insertedId = saveCacheDao.insert(
                SaveCacheEntity(
                    gameId = gameId, romFileId = romFileId,
                    emulatorId = emulatorId,
                    cachedAt = now,
                    saveSize = cachedFile.length(),
                    cachePath = "$relativeDir/$fileName",
                    contentHash = contentHash,
                    ownerUserId = ownerUserId,
                    saveFormat = SaveCacheEntity.FORMAT_NATIVE
                )
            )
            Log.d(TAG, "Cached archive for game $gameId at $relativeDir/$fileName (hash=$contentHash)")
            pruneOldCaches(version, ownerUserId)
            CacheResult.Created(now.toEpochMilli(), insertedId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Logger.error(TAG, "Failed to cache archive for game $gameId", e)
            CacheResult.Failed
        }
    }

    fun isUnitCache(entity: SaveCacheEntity): Boolean = entity.cachePath.endsWith(UNIT_CACHE_SUFFIX)

    /**
     * Where the single file cached as [entity] goes in the save unit whose primary member is at
     * [primaryPath]: the member of that file's name the game's layout names, else [primaryPath].
     */
    suspend fun cachedFileTarget(entity: SaveCacheEntity, primaryPath: String): String = withContext(Dispatchers.IO) {
        val name = entity.cachePath.substringAfterLast('/')
        if (isUnitCache(entity) || name == primaryPath.substringAfterLast('/')) return@withContext primaryPath
        val game = gameOf(entity.version) ?: return@withContext primaryPath
        val layout = saveUnitResolver.layoutFor(game, entity.emulatorId, null) ?: return@withContext primaryPath
        val contentName = saveUnitResolver.contentNameOf(game, entity.emulatorId) ?: return@withContext primaryPath
        saveUnitResolver.memberPathBeside(name, primaryPath, layout, game.platformSlug, contentName, game) ?: primaryPath
    }

    private suspend fun downloadIsUnitBundle(version: SaveVersion, emulatorId: String, zip: File): Boolean {
        if (emulatorId !in PlatformSaveHandlerRegistry.UNIT_EMULATOR_IDS) return false
        val game = gameOf(version) ?: return false
        val config = SavePathRegistry.getConfigForPlatform(emulatorId, game.platformSlug) ?: return false
        if (config.usesFolderBasedSaves || config.usesGciFormat) return false
        val layout = saveUnitResolver.layoutFor(game, emulatorId, null) ?: return false
        val contentName = saveUnitResolver.contentNameOf(game, emulatorId) ?: return false
        val entries = saveArchiver.listFileEntries(zip)
        if (entries.isEmpty()) return false
        val placed = saveUnitResolver.placeEntries(
            entries, layout, game.platformSlug, contentName, game, saveUnitResolver.optionsFor(layout, game.id)
        )
        return placed.size == entries.size
    }

    private class Archived(
        val contentHash: String,
        val source: File,
        val tempFile: File?,
        val fileName: String? = null,
        val identityHash: String? = null
    ) {
        val isArchive: Boolean get() = tempFile != null
    }

    private suspend fun archiveForCache(
        version: SaveVersion,
        savePath: String,
        saveFile: File,
        unit: ResolvedSaveUnit?,
        precomputedContentHash: String?,
        sigil: SigilCollect.Found? = null
    ): Archived? {
        if (sigil != null) {
            val bytes = sigil.bytes ?: return null
            val file = File(context.cacheDir, "temp_sigil_${System.nanoTime()}")
            if (!bytes.moveTo(file)) {
                bytes.release()
                file.delete()
                return null
            }
            return Archived(
                contentHash = precomputedContentHash ?: sigil.contentHash,
                source = file,
                tempFile = file,
                fileName = sigil.artifact,
                identityHash = sigil.identityHash.takeIf { it.isNotEmpty() }
            )
        }
        val gciMembers = if (unit == null) gciUnitMembers(savePath)?.takeIf { it.size > 1 } else null
        val members = unit?.memberPaths ?: gciMembers
        if (members != null) {
            if (!fal.prepareSaveAccess(*members.toTypedArray())) return null
            val zip = File(context.cacheDir, "temp_unit_${System.currentTimeMillis()}.zip")
            if (!saveArchiver.zipFiles(members.map { fal.getTransformedFile(it) }, zip)) {
                Logger.error(TAG,"Failed to bundle save unit | members=$members")
                zip.delete()
                return null
            }
            val bundleHash = saveArchiver.calculateZipHash(zip)
            if (unit != null && unit.unit.contentHash.isNotEmpty() && unit.unit.contentHash != bundleHash) {
                Logger.warn(TAG,"Unit hash parity mismatch | sigil=${unit.unit.contentHash} archive=$bundleHash members=$members")
            }
            return Archived(precomputedContentHash ?: bundleHash, zip, zip)
        }
        if (fal.isDirectory(savePath)) {
            val game = gameOf(version)
            val roots = resolveArchiveRoots(saveFile, savePath, game)
            if (roots.isEmpty()) {
                Logger.warn(TAG,"No save folders matched for game ${version.gameId} at $savePath -- skipping cache to avoid zipping unrelated saves")
                return null
            }
            val zip = File(context.cacheDir, "temp_save_${System.currentTimeMillis()}.zip")
            if (!zipArchiveRoots(roots, zip, game)) {
                Logger.error(TAG,"Failed to zip save folder(s)")
                zip.delete()
                return null
            }
            return Archived(precomputedContentHash ?: hashArchiveRoots(roots), zip, zip)
        }
        return Archived(precomputedContentHash ?: saveArchiver.calculateContentHash(saveFile), saveFile, null)
    }

    @androidx.annotation.VisibleForTesting
    internal fun placedMatchesArchive(archive: File, placed: List<String>): Boolean =
        java.util.zip.ZipFile(archive).use { zip ->
            val entries = zip.entries().toList()
                .filter { !it.isDirectory && it.name.endsWith(".gci", ignoreCase = true) }
                .associateBy { File(it.name).name }
            if (placed.map { File(it).name }.toSet() != entries.keys) return@use false
            placed.all { path ->
                val entry = entries[File(path).name] ?: return@all false
                val written = fal.readBytes(path) ?: return@all false
                zip.getInputStream(entry).use { it.readBytes() }.contentEquals(written)
            }
        }

    private fun isGciUnitArchive(entity: SaveCacheEntity, targetPath: String): Boolean =
        entity.cachePath.endsWith(".zip") && targetPath.endsWith(".gci", ignoreCase = true)

    private fun gciUnitMembers(savePath: String): List<String>? =
        if (savePath.endsWith(".gci", ignoreCase = true)) gciSaveHandler.unitMembers(savePath) else null

    private suspend fun isFolderCache(entity: SaveCacheEntity): Boolean {
        if (!entity.cachePath.endsWith(".zip") || isUnitCache(entity)) return false
        if (entity.emulatorId !in PlatformSaveHandlerRegistry.UNIT_EMULATOR_IDS) return true
        val game = gameOf(entity.version) ?: return true
        val config = SavePathRegistry.getConfigForPlatform(entity.emulatorId, game.platformSlug) ?: return true
        return config.usesFolderBasedSaves || config.usesGciFormat
    }

    /**
     * Every live path the save at [savePath] occupies for this version and emulator, the primary
     * included, so a caller that clears or backs up a save acts on the whole unit. Just the
     * path itself when no unit resolves.
     */
    suspend fun unitMemberPaths(version: SaveVersion, emulatorId: String, savePath: String): List<String> {
        val game = gameOf(version) ?: return listOf(savePath)
        return saveUnitResolver.resolveForSavePath(savePath, game, emulatorId, null, hash = false)
            ?.memberPaths?.takeIf { it.isNotEmpty() }
            ?: listOf(savePath)
    }

    /**
     * Writes every member of a cached unit under the root [primaryPath] sits in, without the
     * ownership and anchor bookkeeping [restoreSave] does, for the built-in launch path that
     * hands the primary bytes to the core itself.
     */
    suspend fun materializeUnit(entity: SaveCacheEntity, primaryPath: String): Boolean = withContext(Dispatchers.IO) {
        if (!isUnitCache(entity)) return@withContext false
        val cacheFile = File(cacheBaseDir, entity.cachePath)
        if (!cacheFile.exists()) return@withContext false
        restoreUnit(entity, cacheFile, primaryPath)
    }

    private suspend fun restoreUnit(entity: SaveCacheEntity, cacheFile: File, targetPath: String): Boolean {
        val game = gameOf(entity.version) ?: return false
        val layout = saveUnitResolver.layoutFor(game, entity.emulatorId, null) ?: return false
        val contentName = saveUnitResolver.contentNameOf(game, entity.emulatorId) ?: return false
        val destinations = saveUnitResolver.placeBundle(
            saveArchiver.listFileEntries(cacheFile), targetPath, layout, game.platformSlug, contentName, game
        )
        if (destinations == null) {
            Logger.error(TAG,"[RESTORE] cache=${entity.id} unit bundle has entries the layout cannot place | zip=${cacheFile.name}")
            return false
        }
        val ok = saveArchiver.unzipEntriesTo(cacheFile, destinations)
        if (ok) saveUnitResolver.clearSuperseded(destinations.values, targetPath, layout, game)
        Log.d(TAG, "[RESTORE] cache=${entity.id} unit=${cacheFile.name} placed=${destinations.values} ok=$ok")
        return ok
    }

    private suspend fun multiMemberUnit(
        version: SaveVersion,
        emulatorId: String,
        savePath: String,
        coreName: String?
    ): ResolvedSaveUnit? {
        val game = gameOf(version) ?: return null
        return saveUnitResolver.resolveForSavePath(savePath, game, emulatorId, coreName, hash = true)
            ?.takeIf { it.isMulti }
    }

    /**
     * Caches the save currently at [savePath] as a rollback version before something overwrites
     * it. True when there is nothing to protect or it is now cached (or already was); false when
     * the bytes could not be cached, and the caller must not overwrite them.
     */
    suspend fun protectBeforeOverwrite(version: SaveVersion, emulatorId: String, savePath: String): Boolean =
        keepBeforeOverwrite(version, emulatorId, savePath) !is CacheResult.Failed

    /**
     * [protectBeforeOverwrite], answering with the cache row that holds the save.
     */
    suspend fun keepBeforeOverwrite(version: SaveVersion, emulatorId: String, savePath: String): CacheResult = withContext(Dispatchers.IO) {
        if (!fal.prepareSaveAccess(savePath)) return@withContext CacheResult.Failed
        when (sigilSaveHandler.collectHashes(version, emulatorId)) {
            SigilCollect.NotRouted -> {
                val live = if (fal.isProvenAbsent(savePath)) unitMemberPaths(version, emulatorId, savePath).first() else savePath
                val holdsSave = if (fal.isProvenAbsent(live)) false else holdsSaveOf(version, live)
                when (holdsSave) {
                    false -> CacheResult.Absent
                    null -> CacheResult.Failed
                    true -> cacheAsRollback(version, emulatorId, live)
                }
            }
            SigilCollect.Absent -> CacheResult.Absent
            is SigilCollect.Unreadable -> CacheResult.Failed
            is SigilCollect.Found -> cacheAsRollback(version, emulatorId, savePath)
        }
    }

    private suspend fun holdsSaveOf(version: SaveVersion, savePath: String): Boolean? {
        if (!fal.isDirectory(savePath)) return true
        if (!fal.isListable(savePath)) return null
        if (fal.listFilesUnion(savePath).isEmpty()) return false
        val game = gameOf(version) ?: return true
        val saveId = game.saveId ?: game.titleId ?: return true
        val handler = saveHandlerRegistry.getFolderHandler(game.platformSlug) ?: return true
        if (!handler.bundlesMatchingFolders) return true
        if (fal.listFiles(savePath) == null) return true
        return handler.findAllSaveFoldersBySaveId(savePath, saveId).isNotEmpty()
    }

    suspend fun cacheAsRollback(
        version: SaveVersion,
        emulatorId: String,
        savePath: String
    ): CacheResult = withContext(Dispatchers.IO) {
        if (!fal.prepareSaveAccess(savePath)) return@withContext CacheResult.Failed
        val sigil = when (val collected = sigilSaveHandler.collect(version, emulatorId)) {
            SigilCollect.NotRouted -> null
            is SigilCollect.Found -> collected
            SigilCollect.Absent, is SigilCollect.Unreadable -> return@withContext CacheResult.Failed
        }
        if (sigil == null && !fal.exists(savePath)) {
            Logger.warn(TAG,"Save file does not exist for rollback: $savePath")
            return@withContext CacheResult.Failed
        }

        val saveFile = fal.getTransformedFile(savePath)
        val rowVersion = rollbackVersionFor(version, emulatorId, savePath)
        val ownerUserId = historyOwner(isServerBacked(rowVersion.gameId))
        var tempFile: File? = null
        val unit = if (sigil != null || fal.isDirectory(savePath)) null else multiMemberUnit(version, emulatorId, savePath, null)

        try {
            val archived = archiveForCache(version, savePath, saveFile, unit, precomputedContentHash = null, sigil = sigil)
                ?: return@withContext CacheResult.Failed
            tempFile = archived.tempFile
            val contentHash = archived.contentHash
            val tempOrSource = archived.source

            val existingWithHash = saveCacheDao.getAllByGameChannelAndHash(rowVersion.gameId, rowVersion.romFileId, ownerUserId, null, contentHash).firstOrNull()
            if (existingWithHash != null) {
                Log.d(TAG, "Rollback skipped - identical save already cached (hash=$contentHash)")
                tempFile?.delete()
                return@withContext CacheResult.Duplicate(existingWithHash.id, contentHash)
            }

            val now = Instant.now()
            val timestamp = TIMESTAMP_FORMAT.format(now)
            val relativeDir = cacheRelativeDir(ownerUserId, rowVersion, timestamp)
            val gameDir = File(cacheBaseDir, relativeDir)
            gameDir.mkdirs()

            val (cachePath, cachedFile) = if (archived.isArchive) {
                val zipName = archived.fileName
                    ?: if (unit != null) "${unit.unit.key}$UNIT_CACHE_SUFFIX" else "save.zip"
                val finalZip = File(gameDir, zipName)
                tempOrSource.renameTo(finalZip).let { renamed ->
                    if (!renamed) {
                        tempOrSource.copyTo(finalZip, overwrite = true)
                        tempOrSource.delete()
                    }
                }
                tempFile = null
                "$relativeDir/$zipName" to finalZip
            } else {
                val destFile = File(gameDir, saveFile.name)
                saveFile.copyTo(destFile, overwrite = true)
                "$relativeDir/${saveFile.name}" to destFile
            }

            val saveSize = cachedFile.length()

            val entity = SaveCacheEntity(
                gameId = rowVersion.gameId, romFileId = rowVersion.romFileId,
                emulatorId = emulatorId,
                cachedAt = now,
                saveSize = saveSize,
                cachePath = cachePath,
                note = "Rollback",
                isLocked = false,
                contentHash = contentHash,
                isRollback = true,
                ownerUserId = ownerUserId,
                saveFormat = formatOf(sigil)
            )
            val rollbackId = saveCacheDao.insert(entity)
            Log.d(TAG, "Created rollback save for $rowVersion at $cachePath (requested by $version)")

            CacheResult.Created(now.toEpochMilli(), rollbackId)
        } catch (e: Exception) {
            Logger.error(TAG,"Failed to cache rollback save", e)
            tempFile?.delete()
            CacheResult.Failed
        }
    }

    suspend fun restoreThroughSigil(entity: SaveCacheEntity): SigilRestore = withContext(Dispatchers.IO) {
        val cacheFile = File(cacheBaseDir, entity.cachePath)
        if (!cacheFile.exists()) return@withContext SigilRestore.NotRouted
        restoreUnlessNative(entity, cacheFile, entity.emulatorId)
    }

    private fun formatOf(sigil: SigilCollect.Found?): String =
        if (sigil != null) SaveCacheEntity.FORMAT_NEUTRAL else SaveCacheEntity.FORMAT_NATIVE

    private suspend fun restoreUnlessNative(entity: SaveCacheEntity, cacheFile: File, emulatorId: String?): SigilRestore {
        if (entity.saveFormat == SaveCacheEntity.FORMAT_NATIVE) return SigilRestore.NotRouted
        val version = entity.version
        if (entity.saveFormat != SaveCacheEntity.FORMAT_NEUTRAL) {
            return sigilSaveHandler.restore(version, cacheFile, emulatorId, cacheFile.name)
        }
        val unrouted = SigilRestore.Refused("cache ${entity.id} holds a Sigil unit and no Sigil layout covers this emulator now")
        val route = sigilSaveHandler.localRoute(version, emulatorId) ?: return unrouted
        val restored = sigilSaveHandler.restoreInto(route, version, SaveBytes.Stored(cacheFile), cacheFile.name)
        return if (restored == SigilRestore.NotRouted) unrouted else restored
    }

    private suspend fun isSigilRouteRoot(version: SaveVersion, emulatorId: String, path: String): Boolean =
        sigilSaveHandler.localRoute(version, emulatorId)?.root?.trimEnd('/') == path.trimEnd('/')

    suspend fun findCachedByHash(version: SaveVersion, contentHash: String, identityHash: String? = null): SaveCacheEntity? =
        withContext(Dispatchers.IO) {
            getByGameAndHash(version, contentHash) ?: identityHash?.let {
                saveCacheDao.getLatestByGameAndIdentity(version.gameId, version.romFileId, syncPreferencesRepository.getRommUserId(), it)
            }
        }

    /**
     * Writes cache [cacheId] to [targetPath] for [targetEmulatorId], the emulator that reads the
     * save there. Anchor, ownership and the post-restore hash are recorded under that emulator,
     * whichever emulator the cached save came from.
     */
    suspend fun restoreSave(cacheId: Long, targetPath: String, targetEmulatorId: String): Boolean = withContext(Dispatchers.IO) {
        val entity = saveCacheDao.getById(cacheId)
        if (entity == null) {
            Logger.error(TAG,"Cache entry not found: $cacheId")
            return@withContext false
        }
        val secureSaves = syncPreferencesRepository.isSecureSaves()

        val cacheFile = File(cacheBaseDir, entity.cachePath)
        if (!cacheFile.exists()) {
            Logger.error(TAG,"Cache file not found: ${entity.cachePath}")
            return@withContext false
        }

        if (!fal.prepareSaveAccess(targetPath)) {
            Logger.warn(TAG, "Save folder access could not be prepared, nothing restored: $targetPath")
            return@withContext false
        }
        var placedGciMembers: List<String>? = null
        try {
            val version = entity.version
            val sigilRestore = restoreUnlessNative(entity, cacheFile, targetEmulatorId).let { routed ->
                if (routed == SigilRestore.NotRouted && isSigilRouteRoot(version, targetEmulatorId, targetPath)) {
                    sigilSaveHandler.restore(version, cacheFile, targetEmulatorId, cacheFile.name)
                } else {
                    routed
                }
            }
            when (sigilRestore) {
                SigilRestore.NotRouted -> if (isSigilRouteRoot(version, targetEmulatorId, targetPath)) {
                    Logger.warn(TAG, "Restore of cache $cacheId refused: $targetPath is the Sigil save root of $targetEmulatorId and no Sigil layout takes the cached files")
                    return@withContext false
                }
                is SigilRestore.Refused -> {
                    Logger.warn(TAG, "Restore of cache $cacheId refused: ${sigilRestore.reason}")
                    return@withContext false
                }
                is SigilRestore.Restored -> {
                    Log.d(TAG, "Restored save from cache $cacheId through Sigil (legacy hardcore marker=${sigilRestore.hardcoreMarker})")
                    val reported = sigilRestore.identityHash
                    val identityUnknown = entity.identityHash == null || entity.identityHash == entity.contentHash
                    if (identityUnknown && reported.isNotEmpty() && reported != entity.identityHash) {
                        saveCacheDao.fillIdentityHash(cacheId, reported)
                    }
                    recordPlacement(entity, targetPath, targetEmulatorId, secureSaves)
                    return@withContext true
                }
            }
            val writeOk = if (isUnitCache(entity)) {
                restoreUnit(entity, cacheFile, targetPath)
            } else if (isGciUnitArchive(entity, targetPath)) {
                gciSaveHandler.placeUnitArchive(cacheFile, File(targetPath).parent ?: targetPath)
                    .also { placedGciMembers = it }
                    .isNotEmpty()
            } else if (isFolderCache(entity)) {
                val game = gameOf(entity.version)
                if (!archiveHoldsThisSave(cacheFile, game, targetPath)) {
                    return@withContext false
                }
                fal.mkdirs(targetPath)
                val targetFile = fal.getTransformedFile(targetPath)
                val folderHandler = game?.platformSlug?.let { saveHandlerRegistry.getFolderHandler(it) }
                val preserveRoots = folderHandler?.bundlesMatchingFolders == true
                Log.d(TAG, "[RESTORE] cache=$cacheId zip=${cacheFile.name} size=${cacheFile.length()} target=$targetPath transformed=${targetFile.absolutePath} exists=${targetFile.exists()} dir=${targetFile.isDirectory} preserveRoots=$preserveRoots platform=${game?.platformSlug}")
                val ok = when {
                    game != null && PlatformDefinitions.getCanonicalSlug(game.platformSlug) == "switch" -> {
                        val emulatorPackage = emulatorResolver.packageForEmulator(
                            game.id,
                            game.platformId,
                            game.platformSlug,
                            targetEmulatorId
                        )
                        saveHandlerRegistry.switchSaveHandler.placeArchive(cacheFile, targetPath, emulatorPackage)
                    }
                    saveArchiver.isJksvFormat(cacheFile) ->
                        saveArchiver.unzipPreservingStructure(cacheFile, targetFile, SwitchSaveHandler.JKSV_EXCLUDE_FILES)
                    preserveRoots -> saveArchiver.unzipToFolder(cacheFile, targetFile).also { placed ->
                        if (placed) folderHandler?.ensureContainerPrepared(targetFile)
                    }
                    folderHandler != null && game != null -> {
                        val emulatorPackage = if (folderHandler.placesWithEmulatorPackage) {
                            emulatorResolver.packageForEmulator(
                                game.id,
                                game.platformId,
                                game.platformSlug,
                                targetEmulatorId
                            )
                        } else {
                            null
                        }
                        folderHandler.placeArchive(
                            cacheFile,
                            targetFile,
                            game.saveId ?: game.titleId,
                            SavePathRegistry.getConfigForPlatform(targetEmulatorId, game.platformSlug),
                            emulatorPackage
                        )
                    }
                    else -> saveArchiver.unzipSingleFolder(cacheFile, targetFile)
                }
                Log.d(TAG, "[RESTORE] unzip returned=$ok | post-restore listing of $targetPath: ${restoreListing(targetPath)}")
                ok
            } else {
                val parentPath = targetPath.substringBeforeLast('/')
                if (parentPath.isNotEmpty() && parentPath != targetPath) {
                    fal.mkdirs(parentPath)
                }
                val bytesWithoutTrailer = saveArchiver.readBytesWithoutTrailer(cacheFile)
                if (bytesWithoutTrailer != null) {
                    fal.writeBytes(targetPath, bytesWithoutTrailer)
                } else {
                    fal.copyFile(cacheFile.absolutePath, targetPath)
                }
            }

            if (!writeOk) {
                Logger.error(TAG,"Failed to materialize cache $cacheId at $targetPath (write returned false)")
                SaveDebugLogger.logError(
                    operation = "restoreSave",
                    gameId = entity.gameId,
                    gameName = null,
                    channel = entity.channelName,
                    error = IllegalStateException("write returned false for $targetPath")
                )
                return@withContext false
            }

            if (!fal.commitSaveAccess(targetPath)) {
                Logger.error(TAG, "Restored cache $cacheId into the mirrored copy but could not write it to $targetPath")
                return@withContext false
            }

            Log.d(TAG, "Restored save from cache $cacheId to $targetPath")

            SaveDebugLogger.logCacheRestored(
                gameId = entity.gameId,
                gameName = null,
                channel = entity.channelName,
                cacheId = cacheId,
                targetPath = targetPath
            )

            val placed = placedGciMembers
            if (placed != null) {
                val intact = placedMatchesArchive(cacheFile, placed)
                Logger.debug(TAG, "[RESTORE_VERIFY] cache=$cacheId gci bundle members=${placed.size} intact=$intact")
                if (!intact) {
                    Logger.warn(TAG, "Restore of cache $cacheId wrote GameCube files that differ from the archive | target=$targetPath")
                    return@withContext false
                }
            } else try {
                val actualHash = computeRestoredHash(entity.version, targetPath, targetEmulatorId)
                val match = actualHash != null && actualHash == entity.contentHash
                Log.d(TAG, "[RESTORE_VERIFY] cache=$cacheId target=$targetPath expected=${entity.contentHash} actual=$actualHash match=$match | hashedListing=${restoreListing(targetPath)}")
                SaveDebugLogger.logRestoreVerify(
                    gameId = entity.gameId,
                    cacheId = cacheId,
                    targetPath = targetPath,
                    expectedHash = entity.contentHash,
                    actualHash = actualHash,
                    match = match
                )
                if (entity.contentHash != null && actualHash != null && !match) {
                    Logger.warn(TAG,"Restore hash mismatch for cache $cacheId: expected=${entity.contentHash}, actual=$actualHash, target=$targetPath -- failing restore so caller falls through to network fetch")
                    return@withContext false
                }
            } catch (e: Exception) {
                Logger.warn(TAG,"Restore verify failed for cache $cacheId: ${e.message}")
            }

            recordPlacement(entity, targetPath, targetEmulatorId, secureSaves)
            true
        } catch (e: Exception) {
            Logger.error(TAG,"Failed to restore save from cache", e)
            SaveDebugLogger.logError(
                operation = "restoreSave",
                gameId = entity.gameId,
                gameName = null,
                channel = entity.channelName,
                error = e
            )
            false
        }
    }

    /**
     * Records that [entity] now sits at [targetPath] for [targetEmulatorId]: the local-write anchor
     * (Secure Saves off, casual saves only) and the owning account, both under that emulator.
     */
    suspend fun recordPlacement(
        entity: SaveCacheEntity,
        targetPath: String,
        targetEmulatorId: String,
        secureSaves: Boolean
    ) {
        if (!secureSaves && !entity.isHardcore) {
            recordLocalWriteAnchor(
                entity.version,
                targetEmulatorId,
                entity.channelName,
                targetPath,
                entity.ownerUserId ?: syncPreferencesRepository.getRommUserId(),
                createMissing = true
            )
        }
        saveOwnershipTracker.record(
            targetPath,
            targetEmulatorId,
            entity.contentHash,
            entity.version,
            entity.channelName,
            deviceScoped = !isServerBacked(entity.gameId)
        )
    }

    /**
     * The files a native cache row holds, by path relative to the folder they were cached from:
     * each entry of a zipped row, or the single file under its own name. Null when the cache file
     * is missing or unreadable, or an entry names a path outside that folder.
     */
    suspend fun nativeFiles(entity: SaveCacheEntity): Map<String, ByteArray>? = withContext(Dispatchers.IO) {
        val cacheFile = File(cacheBaseDir, entity.cachePath)
        if (!cacheFile.isFile) return@withContext null
        if (!entity.cachePath.endsWith(".zip")) {
            val bytes = saveArchiver.readBytesWithoutTrailer(cacheFile) ?: cacheFile.readBytes()
            return@withContext mapOf(cacheFile.name to bytes)
        }
        try {
            java.util.zip.ZipInputStream(cacheFile.inputStream()).use { zip ->
                val files = LinkedHashMap<String, ByteArray>()
                generateSequence { zip.nextEntry }.filterNot { it.isDirectory }.forEach { entry ->
                    val name = entry.name.trimStart('/')
                    if (name.split('/').any { it == ".." }) return@withContext null
                    files[name] = zip.readBytes()
                }
                files
            }
        } catch (e: java.io.IOException) {
            Logger.warn(TAG, "Cache ${entity.id} could not be read as a zip: ${e.message}")
            null
        }
    }

    suspend fun deleteCachedSave(cacheId: Long) = withContext(Dispatchers.IO) {
        val entity = saveCacheDao.getById(cacheId) ?: return@withContext

        val cacheFile = File(cacheBaseDir, entity.cachePath)
        val parentDir = cacheFile.parentFile
        cacheFile.delete()
        if (parentDir?.listFiles()?.isEmpty() == true) {
            parentDir.delete()
        }

        saveCacheDao.deleteById(cacheId)
        Log.d(TAG, "Deleted cached save $cacheId")

        SaveDebugLogger.logCacheDeleted(
            gameId = entity.gameId,
            gameName = null,
            channel = entity.channelName,
            cacheId = cacheId,
            reason = "user_delete"
        )
    }

    suspend fun renameSave(cacheId: Long, name: String?) = withContext(Dispatchers.IO) {
        saveCacheDao.setNote(cacheId, name?.takeIf { it.isNotBlank() })
    }

    suspend fun renameChannel(version: SaveVersion, oldName: String, newName: String) = withContext(Dispatchers.IO) {
        saveCacheDao.renameChannel(
            gameId = version.gameId, romFileId = version.romFileId,
            ownerUserId = syncPreferencesRepository.getRommUserId(),
            oldName = oldName,
            newName = newName
        )
    }

    suspend fun getSavesInChannel(version: SaveVersion, channelName: String): List<SaveCacheEntity> =
        withContext(Dispatchers.IO) {
            saveCacheDao.getAllInChannel(
                gameId = version.gameId, romFileId = version.romFileId,
                ownerUserId = syncPreferencesRepository.getRommUserId(),
                channelName = channelName
            )
        }

    suspend fun channelExists(version: SaveVersion, channelName: String): Boolean =
        getMostRecentInChannel(version, channelName) != null

    suspend fun contentHashOf(cacheId: Long): String? = withContext(Dispatchers.IO) {
        saveCacheDao.getById(cacheId)?.contentHash
    }

    suspend fun channelsHoldingHash(version: SaveVersion, contentHash: String): Set<String> =
        withContext(Dispatchers.IO) {
            saveCacheDao.getAllByGameAndHash(
                gameId = version.gameId, romFileId = version.romFileId,
                ownerUserId = syncPreferencesRepository.getRommUserId(),
                hash = contentHash
            ).mapNotNull { it.channelName?.lowercase() }.toSet()
        }

    suspend fun copyToChannel(cacheId: Long, channelName: String): Long? = withContext(Dispatchers.IO) {
        val source = saveCacheDao.getById(cacheId)
        if (source == null) {
            Logger.error(TAG,"Source cache entry not found: $cacheId")
            return@withContext null
        }

        val sourceFile = File(cacheBaseDir, source.cachePath)
        if (!sourceFile.exists()) {
            Logger.error(TAG,"Source cache file not found: ${source.cachePath}")
            return@withContext null
        }

        val now = Instant.now()
        val timestamp = TIMESTAMP_FORMAT.format(now)
        val baseDir = cacheRelativeDir(source.ownerUserId, source.version, timestamp)
        val landsOnSource = File(cacheBaseDir, "$baseDir/${sourceFile.name}").canonicalPath == sourceFile.canonicalPath
        val relativeDir = if (landsOnSource) "${baseDir}$COPY_DIR_SUFFIX" else baseDir
        val gameDir = File(cacheBaseDir, relativeDir)

        try {
            gameDir.mkdirs()
            val destFile = File(gameDir, sourceFile.name)
            sourceFile.copyTo(destFile, overwrite = true)

            val cachePath = "$relativeDir/${sourceFile.name}"
            val entity = SaveCacheEntity(
                gameId = source.gameId, romFileId = source.romFileId,
                emulatorId = source.emulatorId,
                cachedAt = now,
                saveSize = destFile.length(),
                cachePath = cachePath,
                note = channelName,
                isLocked = SaveSlotClassifier.kindOf(
                    channelName = channelName,
                    isLatest = false,
                    isArchival = false
                ) == SaveSlotKind.NAMED,
                contentHash = source.contentHash,
                channelName = channelName,
                needsRemoteSync = isServerBacked(source.gameId),
                ownerUserId = source.ownerUserId,
                saveFormat = source.saveFormat
            )

            val newId = saveCacheDao.insert(entity)
            Log.d(TAG, "Created channel '$channelName' from cache $cacheId -> $newId")
            newId
        } catch (e: Exception) {
            Logger.error(TAG,"Failed to copy cache to channel", e)
            gameDir.deleteRecursively()
            null
        }
    }

    suspend fun deleteSave(cacheId: Long) = deleteCachedSave(cacheId)

    fun getCachesForGame(version: SaveVersion): Flow<List<SaveCacheEntity>> = flow {
        emitAll(
            saveCacheDao.observeByGame(version.gameId, version.romFileId, syncPreferencesRepository.getRommUserId())
                .distinctUntilChanged()
        )
    }

    /**
     * A restore unpacks straight over the live save directory, so an archive that does not
     * hold this game's save must not be written. Mirrors the download path's check; the two
     * differ only in where the archive came from.
     */
    private suspend fun archiveHoldsThisSave(
        cacheFile: File,
        game: GameEntity?,
        targetPath: String
    ): Boolean {
        val entry = game ?: return true
        val saveId = entry.saveId ?: entry.titleId ?: return true
        if (PlatformDefinitions.getCanonicalSlug(entry.platformSlug) == "switch") {
            return switchArchiveHoldsTitle(cacheFile, saveId, targetPath)
        }
        val handler = saveHandlerRegistry.getFolderHandler(entry.platformSlug) ?: return true

        val roots = saveArchiver.peekRootEntryNames(cacheFile)
        val tier = handler.matchArchive(cacheFile, saveId)
        if (tier == null) {
            Logger.error(
                TAG,
                "[RESTORE] refusing archive that does not hold saveId=$saveId | " +
                    "roots=$roots, target=$targetPath, zip=${cacheFile.name}"
            )
            return false
        }
        if (tier != com.nendo.argosy.data.sync.platform.FolderSaveHandler.ArchiveRootMatch.EXACT) {
            Log.d(TAG, "[RESTORE] archive matched on $tier | saveId=$saveId, roots=$roots")
        }
        return true
    }

    private fun switchArchiveHoldsTitle(cacheFile: File, saveId: String, targetPath: String): Boolean {
        val roots = saveArchiver.peekRootEntryNames(cacheFile)
        val deviceTitles = if (SwitchSaveHandler.DEVICE_ARCHIVE_ROOT in roots) {
            saveArchiver.listFileEntries(cacheFile)
                .filter { it.startsWith("${SwitchSaveHandler.DEVICE_ARCHIVE_ROOT}/") }
                .map { it.removePrefix("${SwitchSaveHandler.DEVICE_ARCHIVE_ROOT}/").substringBefore('/') }
        } else {
            emptyList()
        }
        val titles = (roots.map { it.removeSuffix("_device") } + deviceTitles)
            .filter { it.length == SWITCH_TITLE_ID_LENGTH && it.all { c -> c.isDigit() || c.uppercaseChar() in 'A'..'F' } }
            .map { SwitchTitleIds.baseApplicationId(it.uppercase()) }
            .toSet()
        val gameTitle = SwitchTitleIds.baseApplicationId(saveId.uppercase())
        val foreign = titles - gameTitle
        if (foreign.isEmpty()) return true
        Logger.error(
            TAG,
            "[RESTORE] refusing Switch archive holding another title | titles=$foreign, saveId=$saveId, " +
                "target=$targetPath, zip=${cacheFile.name}"
        )
        return false
    }

    /**
     * The folders an archive of this save is built from and the root name each takes, which is
     * the same set [SaveUploader] ships: prefix platforms bundle every sibling under its own
     * name, a layout with named roots (3DS `data` plus `extdata`) answers for itself, and every
     * other save is the one folder at [savePath].
     */
    private fun resolveArchiveRoots(saveFile: File, savePath: String, game: GameEntity?): List<ArchiveRoot> {
        val saveId = game?.saveId ?: game?.titleId
        val handler = game?.platformSlug?.let { saveHandlerRegistry.getFolderHandler(it) }
        val canonical = game?.platformSlug?.let { PlatformDefinitions.getCanonicalSlug(it) }
        if (canonical == "switch") return saveHandlerRegistry.switchSaveHandler.archiveRoots(savePath, null)
        if (saveId == null || handler == null) return listOf(ArchiveRoot(saveFile.name, saveFile))
        if (handler.bundlesMatchingFolders) {
            return handler.findAllSaveFoldersBySaveId(savePath, saveId)
                .map { fal.getTransformedFile(it) }
                .filter { it.exists() && it.isDirectory }
                .map { ArchiveRoot(it.name, it) }
        }
        return handler.namedArchiveRoots(savePath, saveId)
            ?.filter { it.folder.exists() && it.folder.isDirectory }
            ?: listOf(ArchiveRoot(saveFile.name, saveFile))
    }

    private fun zipArchiveRoots(roots: List<ArchiveRoot>, target: File, game: GameEntity?): Boolean =
        if (game != null && PlatformDefinitions.getCanonicalSlug(game.platformSlug) == "switch") {
            saveHandlerRegistry.switchSaveHandler.zipArchive(roots, target)
        } else if (roots.size == 1 && roots[0].isOwnName) {
            saveArchiver.zipFolder(roots[0].folder, target)
        } else {
            saveArchiver.zipNamedFolders(roots, target)
        }

    private fun hashArchiveRoots(roots: List<ArchiveRoot>): String =
        if (roots.size == 1 && roots[0].isOwnName) {
            saveArchiver.calculateFolderAsZipHash(roots[0].folder)
        } else {
            saveArchiver.calculateNamedFoldersAsZipHash(roots)
        }

    private fun restoreListing(targetPath: String): String = try {
        val f = fal.getTransformedFile(targetPath)
        when {
            !f.exists() -> "MISSING"
            f.isFile -> "FILE size=${f.length()}"
            else -> {
                val children = f.listFiles()?.sortedBy { it.name } ?: emptyList()
                "DIR count=${children.size} [" + children.joinToString(", ") { "${it.name}:${if (it.isDirectory) "d" else it.length().toString()}" } + "]"
            }
        }
    } catch (e: Exception) {
        "LISTING_ERROR ${e.message}"
    }

    private suspend fun computeRestoredHash(version: SaveVersion, targetPath: String, emulatorId: String): String? {
        val game = gameOf(version)
        if (game != null && fal.isFile(targetPath)) {
            saveUnitResolver.resolveForSavePath(targetPath, game, emulatorId, null, hash = true)
                ?.takeIf { it.isMulti && it.unit.contentHash.isNotEmpty() }
                ?.let { return it.unit.contentHash }
        }
        return calculateLocalSaveHash(targetPath, version.takeIf { game != null }, emulatorId)
    }

    /**
     * Removes copies of one save that one version of [gameId] holds more than once in a channel,
     * for each of its versions. Returns how many went.
     */
    suspend fun dedupeIdenticalCaches(gameId: Long): Int = withContext(Dispatchers.IO) {
        val all = saveCacheDao.getByGameForEveryOwner(gameId)
            .filter { !it.contentHash.isNullOrBlank() }
        val groups = all.groupBy { listOf(it.romFileId, it.ownerUserId, it.contentHash, it.channelName, it.isHardcore) }
        var deleted = 0
        for ((_, dupes) in groups) {
            if (dupes.size <= 1) continue
            val keeper = dupes.maxWithOrNull(
                compareBy(
                    { if (it.isActive) 1 else 0 },
                    { if (it.isLocked) 1 else 0 },
                    { if (it.rommSaveId != null) 1 else 0 },
                    { it.cachedAt },
                    { it.id }
                )
            ) ?: continue
            if (keeper.isActive) {
                val serverId = keeper.rommSaveId ?: dupes.firstNotNullOfOrNull { it.rommSaveId }
                if (serverId != null && keeper.rommSaveId == null) saveCacheDao.updateRommSaveId(keeper.id, serverId)
                if (!keeper.isLocked && dupes.any { it.isLocked }) saveCacheDao.setLocked(keeper.id, true)
            }
            for (entry in dupes) {
                if (entry.id == keeper.id || entry.isActive) continue
                val cacheFile = File(cacheBaseDir, entry.cachePath)
                val parentDir = cacheFile.parentFile
                cacheFile.delete()
                if (parentDir?.listFiles()?.isEmpty() == true) parentDir.delete()
                saveCacheDao.deleteById(entry.id)
                deleted++
                SaveDebugLogger.logCacheDeleted(
                    gameId = gameId,
                    gameName = null,
                    channel = entry.channelName,
                    cacheId = entry.id,
                    reason = "dedupe (kept id=${keeper.id}, hash=${entry.contentHash?.take(12)})"
                )
            }
        }
        if (deleted > 0) {
            Log.d(TAG, "Deduped $deleted identical caches for game $gameId")
        }
        deleted
    }

    suspend fun getCachesForGameOnce(version: SaveVersion, ownerUserId: Long?): List<SaveCacheEntity> =
        saveCacheDao.getByGame(version.gameId, version.romFileId, ownerUserId)

    /**
     * Trims one version's cache to the configured limit, or for large saves to the newest
     * [LARGE_CACHE_COPIES] or [LARGE_CACHE_BYTES], whichever keeps more. A game not on a server also
     * keeps each day's newest copy. Active, waiting, conflict-held, locked and hardcore copies and
     * rows a pending queue row points at are never evicted.
     */
    suspend fun pruneOldCaches(
        version: SaveVersion,
        ownerUserId: Long?
    ) = withContext(Dispatchers.IO) {
        val (gameId, romFileId) = version
        val owned = saveCacheDao.getByGameAndOwner(gameId, romFileId, ownerUserId)
        if (owned.any { it.saveSize >= ReadBudgetFileAccess.IN_MEMORY_UNIT_BYTES }) {
            pruneLargeCaches(version, owned)
            return@withContext
        }
        val prefs = syncPreferencesRepository.preferences.first()
        val limit = prefs.saveCacheLimit
        val serverBacked = isServerBacked(gameId)

        val caches = owned.filter { it.rommSaveId == null }
        val totalCount = caches.size
        if (totalCount <= limit) return@withContext

        val lockedCount = caches.count { it.isLocked }
        val effectiveLimit = maxOf(limit, lockedCount + MIN_UNLOCKED_SLOTS)

        val toDeleteCount = totalCount - effectiveLimit
        if (toDeleteCount <= 0) return@withContext

        val pinnedIds = pendingSyncQueueDao.getPinnedCacheIdsForGame(gameId, romFileId)
        val evictable = saveCacheDao
            .getOldestUnlockedForOwnerExcluding(gameId, romFileId, ownerUserId, pinnedIds)
            .filterNot { it.rommSaveId != null || it.isActive || it.needsRemoteSync || it.isHardcore }
        val toDelete = if (serverBacked) {
            evictable.take(toDeleteCount)
        } else {
            val thinned = thinnedLocalVersionIds(caches, effectiveLimit, ZoneId.systemDefault())
            evictable.filter { it.id in thinned }
        }
        if (toDelete.isEmpty()) return@withContext

        for (cache in toDelete) {
            val cacheFile = File(cacheBaseDir, cache.cachePath)
            val parentDir = cacheFile.parentFile
            cacheFile.delete()
            if (parentDir?.listFiles()?.isEmpty() == true) {
                parentDir.delete()
            }
        }

        saveCacheDao.deleteByIds(toDelete.map { it.id })
        Log.d(TAG, "Pruned ${toDelete.size} old caches for game $gameId (pinned=${pinnedIds.size})")

        SaveDebugLogger.logCachePruned(
            gameId = gameId,
            gameName = null,
            prunedCount = toDelete.size,
            remainingCount = totalCount - toDelete.size
        )
    }

    private suspend fun pruneLargeCaches(version: SaveVersion, caches: List<SaveCacheEntity>) {
        val (gameId, romFileId) = version
        val newestFirst = caches.sortedByDescending { it.cachedAt }
        var total = 0L
        val fitting = newestFirst.takeWhile { total += it.saveSize; total <= LARGE_CACHE_BYTES }.size
        val pinnedIds = pendingSyncQueueDao.getPinnedCacheIdsForGame(gameId, romFileId).toSet()
        val toDelete = newestFirst.drop(maxOf(LARGE_CACHE_COPIES, fitting))
            .filterNot { it.id in pinnedIds || it.isActive || it.needsRemoteSync || it.isLocked || it.isHardcore }
        if (toDelete.isEmpty()) return
        toDelete.forEach { cache ->
            val cacheFile = File(cacheBaseDir, cache.cachePath)
            cacheFile.delete()
            cacheFile.parentFile?.takeIf { it.listFiles()?.isEmpty() == true }?.delete()
        }
        saveCacheDao.deleteByIds(toDelete.map { it.id })
        Logger.info(TAG, "Pruned ${toDelete.size} large copies for game $gameId, ${newestFirst.size - toDelete.size} kept")
        SaveDebugLogger.logCachePruned(
            gameId = gameId,
            gameName = null,
            prunedCount = toDelete.size,
            remainingCount = newestFirst.size - toDelete.size
        )
    }

    suspend fun getCacheById(cacheId: Long): SaveCacheEntity? =
        saveCacheDao.getById(cacheId)

    /**
     * The top-level entry names of a cached archive, or null when the cache is not an archive
     * or its file is gone. A pre-restore clear uses this to remove only what the archive replaces.
     */
    suspend fun archiveRootNames(cacheId: Long): Set<String>? = withContext(Dispatchers.IO) {
        val entity = saveCacheDao.getById(cacheId) ?: return@withContext null
        if (!entity.cachePath.endsWith(".zip")) return@withContext null
        val file = File(cacheBaseDir, entity.cachePath)
        if (!file.exists()) return@withContext null
        saveArchiver.peekRootEntryNames(file)
    }

    suspend fun getLatestHardcoreSave(version: SaveVersion): SaveCacheEntity? =
        saveCacheDao.getLatestHardcoreSave(version.gameId, version.romFileId, syncPreferencesRepository.getRommUserId())

    suspend fun hasHardcoreSave(version: SaveVersion): Boolean =
        saveCacheDao.hasHardcoreSave(version.gameId, version.romFileId, syncPreferencesRepository.getRommUserId())

    /**
     * Whether [entity] resumes as hardcore: it is marked hardcore and its file is cached. On a
     * server without snapshots the file must also carry the hardcore trailer, the only record of
     * hardcore that travels through that server; a snapshot server records it on the snapshot.
     */
    suspend fun isValidHardcoreSave(entity: SaveCacheEntity): Boolean = withContext(Dispatchers.IO) {
        if (!entity.isHardcore) return@withContext false
        val cacheFile = File(cacheBaseDir, entity.cachePath)
        if (!cacheFile.exists()) return@withContext false
        connectionManager.get().snapshotsEnabled() || saveArchiver.hasHardcoreTrailer(cacheFile)
    }

    suspend fun getMostRecentSave(version: SaveVersion): SaveCacheEntity? =
        saveCacheDao.getMostRecentNonRollback(version.gameId, version.romFileId, syncPreferencesRepository.getRommUserId())

    suspend fun getMostRecentInChannel(version: SaveVersion, channelName: String): SaveCacheEntity? =
        saveCacheDao.getMostRecentInChannel(version.gameId, version.romFileId, syncPreferencesRepository.getRommUserId(), channelName)

    suspend fun getByGameAndHash(version: SaveVersion, hash: String): SaveCacheEntity? =
        saveCacheDao.getByGameAndHash(version.gameId, version.romFileId, syncPreferencesRepository.getRommUserId(), hash)

    suspend fun getSaveBytes(cacheId: Long): ByteArray? = withContext(Dispatchers.IO) {
        val entity = saveCacheDao.getById(cacheId) ?: return@withContext null
        getSaveBytesFromEntity(entity)
    }

    suspend fun getSaveBytesFromEntity(entity: SaveCacheEntity): ByteArray? = withContext(Dispatchers.IO) {
        val cacheFile = File(cacheBaseDir, entity.cachePath)
        if (!cacheFile.exists()) {
            Logger.error(TAG,"Cache file not found: ${entity.cachePath}")
            return@withContext null
        }

        try {
            if (isUnitCache(entity)) {
                saveArchiver.listFileEntries(cacheFile).firstOrNull()?.let { primary ->
                    saveArchiver.readEntryBytes(cacheFile, primary)
                }
            } else if (isFolderCache(entity)) {
                val tempDir = File(context.cacheDir, "save_extract_${System.currentTimeMillis()}")
                tempDir.mkdirs()
                if (saveArchiver.unzipToFolder(cacheFile, tempDir)) {
                    val srmFile = tempDir.walkTopDown().firstOrNull { it.extension == "srm" }
                    val bytes = srmFile?.readBytes()
                    tempDir.deleteRecursively()
                    bytes
                } else {
                    tempDir.deleteRecursively()
                    null
                }
            } else {
                saveArchiver.readBytesWithoutTrailer(cacheFile) ?: cacheFile.readBytes()
            }
        } catch (e: Exception) {
            Logger.error(TAG,"Failed to read cache file: ${entity.cachePath}", e)
            null
        }
    }

    /**
     * Deletes the cached versions the server also holds and keeps every version that exists only
     * on this device. Returns the number of versions kept.
     */
    suspend fun deleteServerHeldCachesForGame(gameId: Long): Int = withContext(Dispatchers.IO) {
        val (localOnly, serverHeld) = saveCacheDao.getByGameForEveryOwner(gameId)
            .partition { it.rommSaveId == null || it.needsRemoteSync }
        for (cache in serverHeld) {
            val cacheFile = File(cacheBaseDir, cache.cachePath)
            val parentDir = cacheFile.parentFile
            if (cacheFile.isDirectory) cacheFile.deleteRecursively() else cacheFile.delete()
            if (parentDir?.listFiles()?.isEmpty() == true) {
                parentDir.delete()
            }
        }
        saveCacheDao.deleteByIds(serverHeld.map { it.id })

        if (localOnly.isEmpty()) {
            val gameDirs = listOf(File(cacheBaseDir, gameId.toString())) +
                (cacheBaseDir.listFiles { f ->
                    f.isDirectory && com.nendo.argosy.util.AppPaths.isOwnerCacheDir(f.name)
                }?.map { File(it, gameId.toString()) } ?: emptyList())
            for (gameDir in gameDirs) {
                if (gameDir.exists() && gameDir.isDirectory) {
                    gameDir.deleteRecursively()
                }
            }
        }

        Log.d(TAG, "Deleted ${serverHeld.size} server-held cached saves for game $gameId, kept ${localOnly.size} local-only")
        localOnly.size
    }

    fun getCacheFile(entity: SaveCacheEntity): File = File(cacheBaseDir, entity.cachePath)

    /**
     * Reads the archive written for [cacheId] back off disk and re-derives its hash.
     *
     * An archive is only evidence that the live bytes are safe to remove once it has been read
     * back and matched. A write that reported success but landed truncated, unreadable, or
     * against a full volume is precisely the case that would otherwise cost the save, and it is
     * indistinguishable from a good one without re-reading.
     */
    suspend fun verifyCachedArchive(cacheId: Long): Boolean = withContext(Dispatchers.IO) {
        val entity = saveCacheDao.getById(cacheId) ?: return@withContext false
        val expected = entity.contentHash
        if (expected.isNullOrBlank()) return@withContext false
        val file = getCacheFile(entity)
        if (!file.exists() || file.length() == 0L) return@withContext false
        try {
            val actual = when {
                file.name.endsWith(".zip") -> saveArchiver.calculateZipHash(file)
                saveArchiver.getTrailerSize(file) > 0L ->
                    saveArchiver.readBytesWithoutTrailer(file)?.let { saveArchiver.calculateBytesHash(it) }
                else -> saveArchiver.calculateFileHash(file)
            }
            val match = actual == expected
            if (!match) {
                Logger.error(TAG,"Archive verify failed for cache $cacheId: expected=$expected, actual=$actual")
            }
            match
        } catch (e: Exception) {
            Logger.error(TAG,"Archive verify threw for cache $cacheId", e)
            false
        }
    }

    suspend fun reassignCacheOwner(cacheId: Long, ownerUserId: Long?) =
        withContext(Dispatchers.IO) { saveCacheDao.updateOwner(cacheId, ownerUserId) }

    /**
     * Whether the save at [savePath] still hashes as it did when one of [version]'s sync records for
     * [channelName] last matched a server save, by download or upload. Records of other emulators
     * count, since switching emulators carries the same server save over.
     */
    suspend fun isUnchangedServerPlacement(
        version: SaveVersion,
        emulatorId: String,
        channelName: String?,
        savePath: String
    ): Boolean = withContext(Dispatchers.IO) {
        val channelKey = SaveSyncApiClient.syncKeyOf(channelName)
        val placements = saveSyncDao.getByGame(version.gameId, version.romFileId, syncPreferencesRepository.getRommUserId())
            .filter { it.channelName == channelKey && it.rommSaveId != null }
            .sortedByDescending { it.emulatorId == emulatorId }
        if (placements.isEmpty()) return@withContext false
        val localHash = calculateLocalSaveHash(savePath, version, emulatorId)
        if (localHash != null && placements.any { it.localContentHash == localHash }) return@withContext true
        val identities = placements.mapNotNull { it.localIdentityHash }
        if (identities.isEmpty()) return@withContext false
        calculateLocalSaveIdentity(savePath, version, emulatorId) in identities
    }

    /**
     * Sigil's identity hash of the save at [savePath]: the save data without companion files such
     * as a cartridge clock. Null for a save Sigil does not route or cannot read.
     */
    suspend fun calculateLocalSaveIdentity(savePath: String, version: SaveVersion, emulatorId: String): String? =
        withContext(Dispatchers.IO) {
            if (!fal.exists(savePath)) return@withContext null
            (sigilSaveHandler.collectHashes(version, emulatorId) as? SigilCollect.Found)?.identityHash
        }

    /**
     * Hash of the save at [savePath] exactly as [cacheCurrentSave] archives it and the server
     * hashes the artifact Argosy sends: a folder save as the archive of the version's own folders
     * (never a shared container), a multi-member unit as its bundle, anything else as the file.
     * The version and emulator come from the caller when it has them, else from the ownership row
     * the last cache or restore recorded for the path.
     */
    suspend fun calculateLocalSaveHash(
        savePath: String,
        version: SaveVersion?,
        emulatorId: String? = null
    ): String? = (probeLocalSave(savePath, version, emulatorId) as? LocalSaveProbe.Present)?.contentHash

    /**
     * The save at [savePath] hashed as [calculateLocalSaveHash] hashes it, telling a save that is
     * not there apart from one that is there and cannot be read.
     */
    suspend fun probeLocalSave(
        savePath: String,
        version: SaveVersion?,
        emulatorId: String? = null
    ): LocalSaveProbe = withContext(Dispatchers.IO) {
        val owner = if (version == null || emulatorId == null) saveOwnershipDao.getLatestByPath(savePath) else null
        val saveVersion = version ?: owner?.version
        if (saveVersion != null) {
            when (val collected = sigilSaveHandler.collectHashes(saveVersion, emulatorId ?: owner?.emulatorId)) {
                SigilCollect.NotRouted -> Unit
                is SigilCollect.Found -> return@withContext LocalSaveProbe.Present(
                    collected.contentHash,
                    collected.identityHash.takeIf { it.isNotEmpty() }
                )
                SigilCollect.Absent -> return@withContext LocalSaveProbe.Absent
                is SigilCollect.Unreadable -> return@withContext if (isEmptySaveFile(savePath)) {
                    LocalSaveProbe.Absent
                } else {
                    LocalSaveProbe.Unreadable
                }
            }
        }
        if (!fal.exists(savePath) || isEmptySaveFile(savePath)) return@withContext LocalSaveProbe.Absent
        if (!fal.prepareSaveAccess(savePath)) return@withContext LocalSaveProbe.Unreadable
        val hash = try {
            val saveFile = fal.getTransformedFile(savePath)
            val gciMembers = gciUnitMembers(savePath)?.takeIf { it.size > 1 }
            if (fal.isDirectory(savePath)) {
                val roots = resolveArchiveRoots(saveFile, savePath, saveVersion?.let { gameOf(it) })
                if (roots.isEmpty()) null else hashArchiveRoots(roots)
            } else if (gciMembers != null) {
                if (!fal.prepareSaveAccess(*gciMembers.toTypedArray())) return@withContext LocalSaveProbe.Unreadable
                saveArchiver.calculateFilesAsZipHash(gciMembers)
            } else {
                unitHashFor(savePath, saveVersion, emulatorId ?: owner?.emulatorId) ?: saveArchiver.calculateContentHash(saveFile)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Logger.error(TAG,"Failed to calculate hash for $savePath", e)
            null
        }
        hash?.let { LocalSaveProbe.Present(it) } ?: LocalSaveProbe.Unreadable
    }

    private fun isEmptySaveFile(savePath: String): Boolean =
        fal.isFile(savePath) && fal.length(savePath) == 0L

    private suspend fun unitHashFor(savePath: String, version: SaveVersion?, emulatorId: String?): String? {
        if (version == null || emulatorId == null) return null
        if (emulatorId !in PlatformSaveHandlerRegistry.UNIT_EMULATOR_IDS) return null
        val game = gameOf(version) ?: return null
        val resolved = saveUnitResolver.resolveForSavePath(savePath, game, emulatorId, null, hash = true)
            ?.takeIf { it.isMulti && it.unit.contentHash.isNotEmpty() }
            ?: return null
        val unit = resolved.unit
        val contentHash = if (resolved.memberPaths.any { isRetroArchCompressed(it) }) {
            saveArchiver.calculateFilesAsZipHash(resolved.memberPaths)
        } else {
            unit.contentHash
        }
        if (unit.identityHash.isEmpty() || unit.identityHash == unit.contentHash) return contentHash
        val ownerUserId = syncPreferencesRepository.getRommUserId()
        return saveCacheDao.getLatestByGameAndIdentity(version.gameId, version.romFileId, ownerUserId, unit.identityHash)?.contentHash
            ?: saveCacheDao.getByGameAndHash(version.gameId, version.romFileId, ownerUserId, unit.identityHash)?.contentHash
            ?: contentHash
    }

    private fun isRetroArchCompressed(path: String): Boolean = try {
        fal.getTransformedFile(path).inputStream().use { input ->
            val head = ByteArray(RZIP_MAGIC.size)
            input.read(head) == head.size && head.contentEquals(RZIP_MAGIC)
        }
    } catch (e: java.io.IOException) {
        false
    }

    private suspend fun recordLocalWriteAnchor(
        version: SaveVersion,
        emulatorId: String,
        channelName: String?,
        savePath: String,
        ownerUserId: Long?,
        createMissing: Boolean
    ) {
        if (channelName == null) return
        val (gameId, romFileId) = version
        val key = SaveSyncApiClient.syncKeyOf(channelName)
        val existing = saveSyncDao.getByGameEmulatorAndChannel(gameId, romFileId, emulatorId, key, ownerUserId)
        if (existing == null && !createMissing) return
        val rommId = if (existing == null) gameDao.getById(gameId)?.rommId ?: return else existing.rommId
        val within = sigilSaveHandler.saveWithin(version, emulatorId, savePath)
        val newest = within?.let(savePathResolver::newestWriteTime) ?: when {
            fal.isDirectory(savePath) -> newestUnitWriteTime(version, savePath)
            else -> fal.lastModified(savePath)
        }
        if (newest <= 0L) return
        val row = existing ?: SaveSyncEntity(
            gameId = gameId, romFileId = romFileId,
            rommId = rommId,
            emulatorId = emulatorId,
            channelName = key,
            localSavePath = savePath,
            syncStatus = SaveSyncEntity.STATUS_PENDING_UPLOAD,
            ownerUserId = ownerUserId
        )
        saveSyncDao.upsert(row.copy(localUpdatedAt = Instant.ofEpochMilli(newest)))
    }

    /**
     * Newest write across every directory the archive covers, not only the resolved one. The
     * anchor is compared against the same set on the next scan; anchoring on one component
     * while scanning both would report the other component dirty on every pass.
     */
    private suspend fun newestUnitWriteTime(version: SaveVersion, savePath: String): Long {
        val game = gameOf(version)
        val saveId = game?.saveId ?: game?.titleId
        val handler = game?.platformSlug?.let { saveHandlerRegistry.getFolderHandler(it) }
        val components = if (saveId != null && handler != null) {
            handler.namedArchiveRoots(savePath, saveId).orEmpty().map { it.folder.path }
        } else {
            emptyList()
        }
        return (components + savePath).maxOf { savePathResolver.findNewestFileTime(it) }
    }

    private suspend fun isServerBacked(gameId: Long): Boolean = gameDao.isServerBacked(gameId)

    private suspend fun rollbackVersionFor(version: SaveVersion, emulatorId: String, savePath: String): SaveVersion {
        saveOwnershipTracker.otherVersionAt(savePath, emulatorId, version)?.let { return it }
        val otherGame = saveOwnershipTracker.otherGameAt(savePath, emulatorId, version) ?: return version
        return saveOwnershipTracker.lastVersionAt(savePath, emulatorId)?.takeIf { it.gameId == otherGame } ?: SaveVersionKeys.mainOf(otherGame)
    }

    private suspend fun historyOwner(serverBacked: Boolean): Long? =
        if (serverBacked) syncPreferencesRepository.getRommUserId() else null

    private fun resolveDefaultChannel(channelName: String?, isHardcore: Boolean): String? {
        if (channelName != null) return channelName
        if (isHardcore) return null
        return SaveSyncApiClient.AUTOSAVE_SLOT_NAME
    }
}
