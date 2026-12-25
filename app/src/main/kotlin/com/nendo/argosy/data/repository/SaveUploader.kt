package com.nendo.argosy.data.repository

import android.content.Context
import com.nendo.argosy.data.emulator.EmulatorRegistry
import com.nendo.argosy.data.emulator.GameCubeHeaderParser
import com.nendo.argosy.data.emulator.EmulatorResolver
import com.nendo.argosy.data.emulator.SavePathConfig
import com.nendo.argosy.data.emulator.SavePathRegistry
import com.nendo.argosy.data.local.dao.SaveCacheDao
import com.nendo.argosy.data.local.dao.SaveSyncDao
import com.nendo.argosy.data.local.entity.SaveSyncEntity
import com.nendo.argosy.data.preferences.SyncPreferencesRepository
import com.nendo.argosy.data.remote.romm.AccountApi
import com.nendo.argosy.data.remote.romm.RomMSave
import com.nendo.argosy.data.remote.romm.originDeviceName
import com.nendo.argosy.data.storage.FileAccessLayer
import com.nendo.argosy.data.storage.SAVE_ACCESS_NOT_PREPARED
import com.nendo.argosy.data.sync.LiveSavePath
import com.nendo.argosy.data.sync.SaveArchiver
import com.nendo.argosy.data.sync.SavePathResolver
import com.nendo.argosy.data.sync.SaveVersion
import com.nendo.argosy.data.sync.VersionFileResolver
import com.nendo.argosy.data.sync.platform.SaveContext
import com.nendo.argosy.data.sync.platform.PlatformSaveHandlerRegistry
import com.nendo.argosy.data.sync.platform.SigilSaveHandler
import com.nendo.argosy.data.sync.platform.UnitSaveHandler
import com.nendo.argosy.data.titledb.TitleDbRepository
import com.nendo.argosy.util.Logger
import com.nendo.argosy.util.SaveDebugLogger
import com.nendo.argosy.util.runCatchingCancellable
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.RequestBody.Companion.asRequestBody
import java.io.File
import java.time.Instant
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class SaveUploader @Inject constructor(
    @ApplicationContext private val context: Context,
    private val saveSyncDao: SaveSyncDao,
    private val saveCacheDao: SaveCacheDao,
    private val emulatorResolver: EmulatorResolver,
    private val versionFiles: VersionFileResolver,
    private val titleDbRepository: TitleDbRepository,
    private val saveArchiver: SaveArchiver,
    private val savePathResolver: SavePathResolver,
    private val fal: FileAccessLayer,
    private val saveHandlerRegistry: PlatformSaveHandlerRegistry,
    private val apiClient: dagger.Lazy<SaveSyncApiClient>,
    private val conflictDetector: ConflictDetector,
    private val saveCacheManager: dagger.Lazy<SaveCacheManager>,
    private val syncPreferencesRepository: SyncPreferencesRepository,
    private val emulatorSaveConfigRepository: EmulatorSaveConfigRepository,
    private val saveOwnershipTracker: com.nendo.argosy.data.sync.SaveOwnershipTracker
) {

    suspend fun uploadSave(
        version: SaveVersion,
        emulatorId: String,
        channelName: String? = null,
        forceOverwrite: Boolean = false,
        isHardcore: Boolean = false,
        uploadedCacheId: Long? = null
    ): SaveSyncResult = withContext(Dispatchers.IO) {
        if (!versionFiles.olderEndpointsCarry(version)) {
            return@withContext keepOnDevice(version, emulatorId, channelName, isHardcore)
        }
        val (gameId, romFileId) = version
        Logger.debug(TAG, "[SaveSync] UPLOAD gameId=$gameId emulator=$emulatorId channel=$channelName | Starting upload")
        val client = apiClient.get()
        val api = client.getApi()
        if (api == null) {
            Logger.debug(TAG, "[SaveSync] UPLOAD gameId=$gameId | No API connection")
            return@withContext SaveSyncResult.NotConfigured
        }
        val deviceId = client.getDeviceId()

        val file = versionFiles.resolve(version)
        if (file == null) {
            Logger.warn(TAG, "[SaveSync] UPLOAD gameId=$gameId | Game not found in database")
            return@withContext SaveSyncResult.Error("Game not found")
        }
        val game = file.game
        val rommId = game.rommId
        if (rommId == null) {
            Logger.debug(TAG, "[SaveSync] UPLOAD gameId=$gameId | No rommId, game not synced with RomM")
            return@withContext SaveSyncResult.NotConfigured
        }

        val resolvedEmulatorId = if (emulatorId.isBlank() || emulatorId == "default") {
            client.resolveEmulatorForGame(game) ?: run {
                if (client.launchesAdHoc(game)) {
                    Logger.debug(TAG, "[SaveSync] UPLOAD gameId=$gameId | Launches with an ad-hoc app, no save sync")
                    return@withContext SaveSyncResult.NotConfigured
                }
                Logger.warn(TAG, "[SaveSync] UPLOAD gameId=$gameId | Cannot resolve emulator from config")
                return@withContext SaveSyncResult.Error("Cannot determine emulator")
            }
        } else {
            emulatorId
        }
        if (resolvedEmulatorId != emulatorId) {
            Logger.debug(TAG, "[SaveSync] UPLOAD gameId=$gameId | Canonical emulator=$resolvedEmulatorId (original=$emulatorId)")
        }

        val ownerUserId = syncPreferencesRepository.getRommUserId()
        val syncEntity = saveSyncDao.getByGameEmulatorAndChannel(
            gameId, romFileId, resolvedEmulatorId, SaveSyncApiClient.syncKeyOf(channelName), ownerUserId
        )

        val emulatorPackage = emulatorResolver.getEmulatorPackageForGame(gameId, game.platformId, game.platformSlug)
        val preferredCore = client.resolveCoreForGame(game, resolvedEmulatorId)
        if (!com.nendo.argosy.data.emulator.RetroArchPathResolver.syncsSaves(resolvedEmulatorId, preferredCore, game.platformSlug)) {
            Logger.info(TAG, "[SaveSync] UPLOAD gameId=$gameId | RetroArch core $preferredCore has no save sync; skipped")
            return@withContext SaveSyncResult.NoSaveFound
        }
        val serverEmulator = EmulatorRegistry.toServerEmulator(resolvedEmulatorId, preferredCore)

        val cachedPath = LiveSavePath.forPackage(syncEntity, emulatorPackage)?.takeIf { path ->
            saveHandlerRegistry.isValidCachedSavePath(game.platformSlug, path) && fal.exists(path) &&
                !savePathResolver.isOffLegacyPcsx2Cards(file, resolvedEmulatorId, emulatorPackage, path)
        }
        if (syncEntity?.localSavePath != null && cachedPath == null) {
            Logger.debug(TAG, "[SaveSync] UPLOAD gameId=$gameId | Cached path no longer valid on disk, re-discovering | stalePath=${syncEntity.localSavePath}")
        }
        var localPath = cachedPath
            ?: savePathResolver.discoverSavePath(file, resolvedEmulatorId, preferredCore, emulatorPackage)

        if (localPath == null && (game.titleId != null || titleDbRepository.getCachedCandidates(gameId).isNotEmpty())) {
            Logger.debug(TAG, "[SaveSync] UPLOAD gameId=$gameId | Clearing stale titleId cache and retrying")
            titleDbRepository.clearTitleIdCache(gameId)
            localPath = savePathResolver.discoverSavePath(file.withoutIds(), resolvedEmulatorId, preferredCore, emulatorPackage)
        }

        if (localPath == null) {
            Logger.debug(TAG, "[SaveSync] UPLOAD gameId=$gameId | Could not discover save path | emulator=$emulatorId, platform=${game.platformSlug}")
            return@withContext SaveSyncResult.NoSaveFound
        }

        if (!fal.exists(localPath)) {
            Logger.debug(TAG, "[SaveSync] UPLOAD gameId=$gameId | Save file does not exist | path=$localPath")
            return@withContext SaveSyncResult.NoSaveFound
        }

        saveOwnershipTracker.otherGameAt(localPath, resolvedEmulatorId, version)?.let { owner ->
            Logger.warn(TAG, "[SaveSync] UPLOAD gameId=$gameId | Save at $localPath was last written by game $owner, not uploading it for this game")
            return@withContext SaveSyncResult.NoSaveFound
        }

        val config = SavePathRegistry.getConfigForPlatform(resolvedEmulatorId, game.platformSlug)
        val isDirectory = fal.isDirectory(localPath)
        val isFolderBased = config?.usesFolderBasedSaves == true && isDirectory
        val isGciBundle = config?.usesGciFormat == true

        val handler = saveHandlerRegistry.sigil.takeIf { it.route(file.version, resolvedEmulatorId) != null }
            ?: client.getHandler(config, game.platformSlug, resolvedEmulatorId)
        val saveContext = SaveContext(
            config = config ?: SavePathConfig(
                emulatorId = resolvedEmulatorId,
                defaultPaths = emptyList(),
                saveExtensions = listOf("sav", "srm")
            ),
            romPath = game.localPath,
            saveId = game.saveId ?: game.titleId,
            emulatorPackage = emulatorPackage,
            version = file.version,
            gameTitle = game.title,
            platformSlug = game.platformSlug,
            emulatorId = resolvedEmulatorId,
            localSavePath = localPath,
            coreName = preferredCore,
            basePathOverride = config?.emulatorId?.let {
                emulatorSaveConfigRepository.resolveEffectiveSavePath(it, game.platformSlug, emulatorPackage)
            }?.takeIf { it.isNotBlank() }
        )

        val unitPaths = handler.sourcePathsFor(localPath, saveContext) + localPath
        if (!fal.prepareSaveAccess(*unitPaths.toTypedArray())) {
            Logger.warn(TAG, "[SaveSync] UPLOAD gameId=$gameId | Save folder access could not be prepared, not uploaded")
            return@withContext SaveSyncResult.Error(SAVE_ACCESS_NOT_PREPARED)
        }
        val localModified = if (isDirectory) {
            Instant.ofEpochMilli(unitPaths.maxOf { savePathResolver.findNewestFileTime(it) })
        } else {
            Instant.ofEpochMilli(unitPaths.maxOf { fal.lastModified(it) })
        }
        Logger.debug(TAG, "[SaveSync] UPLOAD gameId=$gameId | Local modified time | localModified=$localModified")

        val prepared = handler.prepareForUpload(localPath, saveContext)
        if (prepared == null) {
            Logger.debug(TAG, "[SaveSync] UPLOAD gameId=$gameId | Handler returned no prepared save")
            return@withContext SaveSyncResult.NoSaveFound
        }

        val fileToUpload = prepared.file
        Logger.debug(TAG, "[SaveSync] UPLOAD gameId=$gameId | Save prepared | file=${fileToUpload.absolutePath}, size=${fileToUpload.length()}bytes, isTemporary=${prepared.isTemporary}")

        if (fileToUpload.length() <= SaveSyncApiClient.MIN_VALID_SAVE_SIZE_BYTES) {
            Logger.warn(TAG, "[SaveSync] UPLOAD gameId=$gameId | Rejecting empty save | size=${fileToUpload.length()}bytes, minRequired=${SaveSyncApiClient.MIN_VALID_SAVE_SIZE_BYTES}")
            if (prepared.isTemporary) fileToUpload.delete()
            return@withContext SaveSyncResult.NoSaveFound
        }

        var tempTrailerFile: File? = null

        try {
            val uploadFile = if (isHardcore) {
                if (prepared.isTemporary) {
                    saveArchiver.appendHardcoreTrailer(fileToUpload)
                    Logger.debug(TAG, "[SaveSync] UPLOAD gameId=$gameId | Appended hardcore trailer to prepared file")
                    fileToUpload
                } else {
                    tempTrailerFile = File(context.cacheDir, "upload_${fileToUpload.name}")
                    fileToUpload.copyTo(tempTrailerFile, overwrite = true)
                    saveArchiver.appendHardcoreTrailer(tempTrailerFile)
                    Logger.debug(TAG, "[SaveSync] UPLOAD gameId=$gameId | Appended hardcore trailer to copy")
                    tempTrailerFile
                }
            } else {
                fileToUpload
            }

            val contentHash = saveArchiver.calculateContentHash(uploadFile)

            run {
                val matchingCache = saveCacheDao.getByGameAndHash(gameId, romFileId, ownerUserId, contentHash)
                SaveDebugLogger.logUploadHash(
                    gameId = gameId,
                    channel = channelName,
                    sourcePath = localPath,
                    diskHash = contentHash,
                    expectedCacheId = matchingCache?.id,
                    expectedCacheHash = matchingCache?.contentHash
                )
            }

            val identityMappedHash = if (handler is UnitSaveHandler && syncEntity?.localContentHash != null) {
                saveCacheManager.get().calculateLocalSaveHash(localPath, version, resolvedEmulatorId)
            } else null
            val localIdentity = saveCacheManager.get().calculateLocalSaveIdentity(localPath, version, resolvedEmulatorId)
            val unchangedByIdentity = (identityMappedHash != null && identityMappedHash == syncEntity?.localContentHash) ||
                (localIdentity != null && localIdentity == syncEntity?.localIdentityHash)

            if (!forceOverwrite && (syncEntity?.localContentHash == contentHash || unchangedByIdentity)) {
                Logger.debug(TAG, "[SaveSync] UPLOAD gameId=$gameId | Skipped - content unchanged (hash=$contentHash, byIdentity=$unchangedByIdentity)")
                if (prepared.isTemporary) fileToUpload.delete()
                tempTrailerFile?.delete()
                syncEntity.rommSaveId?.let { knownId ->
                    val cache = saveCacheDao.getAllByGameChannelAndHash(gameId, romFileId, ownerUserId, channelName, contentHash).firstOrNull()
                        ?: saveCacheDao.getActive(gameId, romFileId, ownerUserId)
                            ?.takeIf { SaveSyncApiClient.syncKeyOf(it.channelName) == SaveSyncApiClient.syncKeyOf(channelName) && it.rommSaveId == null }
                    if (cache != null && cache.rommSaveId != knownId) {
                        saveCacheDao.updateRommSaveId(cache.id, knownId)
                        Logger.debug(TAG, "[SaveSync] UPLOAD gameId=$gameId | Self-healed orphan cache row | cacheId=${cache.id}, rommSaveId=$knownId")
                    }
                }
                val localMtime = localPath?.let { File(it).takeIf { f -> f.exists() }?.lastModified()?.let(Instant::ofEpochMilli) }
                saveSyncDao.upsert(
                    syncEntity.copy(
                        localUpdatedAt = localMtime ?: syncEntity.localUpdatedAt,
                        lastSyncedAt = Instant.now(),
                        localContentHash = if (unchangedByIdentity) syncEntity.localContentHash else contentHash,
                        localIdentityHash = if (unchangedByIdentity) syncEntity.localIdentityHash else localIdentity
                    )
                )
                prepared.sigilState?.let { saveHandlerRegistry.sigil.commit(it) }
                return@withContext SaveSyncResult.Success(noOp = true)
            }

            val romFile = game.localPath?.let { File(it) }
            val romBaseName = romFile?.nameWithoutExtension
            val latestSlotName = romBaseName ?: SaveSyncApiClient.DEFAULT_SAVE_NAME

            val isUnitBundle = prepared.isTemporary && !isDirectory && !isGciBundle &&
                saveArchiver.isZipArchive(fileToUpload)
            val isGciArchive = isGciBundle && saveArchiver.isZipArchive(fileToUpload)
            val uploadFileName = SaveSyncApiClient.computeUploadFileName(
                localSavePath = when {
                    handler is SigilSaveHandler -> fileToUpload.path
                    isUnitBundle || isGciArchive -> null
                    else -> localPath
                },
                channelName = channelName,
                romBaseName = romBaseName
            )

            val serverSaves = client.checkSavesForGame(version, rommId)
            Logger.debug(TAG, "[SaveSync] UPLOAD gameId=$gameId | Server saves found | count=${serverSaves.size}, files=${serverSaves.map { it.fileName }}")

            val latestServerSave = conflictDetector.pickLatestServerSave(serverSaves, channelName, romBaseName, isGciBundle)

            val headHash = latestServerSave?.contentHash?.takeIf { client.getCapabilities().trustsServerHash }
            if (!forceOverwrite && latestServerSave != null && headHash == contentHash && syncEntity != null) {
                Logger.debug(TAG, "[SaveSync] UPLOAD gameId=$gameId | Skipped - bytes match the server's current save id=${latestServerSave.id}")
                saveSyncDao.upsert(
                    syncEntity.copy(
                        rommSaveId = latestServerSave.id,
                        serverUpdatedAt = SaveSyncApiClient.parseTimestamp(latestServerSave.updatedAt),
                        lastSyncedAt = Instant.now(),
                        lastUploadedHash = headHash,
                        localContentHash = contentHash,
                        localIdentityHash = localIdentity,
                        syncStatus = SaveSyncEntity.STATUS_SYNCED
                    )
                )
                prepared.sigilState?.let { saveHandlerRegistry.sigil.commit(it) }
                return@withContext SaveSyncResult.Success(rommSaveId = latestServerSave.id, noOp = true)
            }

            val conflictDecision = conflictDetector.detectUploadConflict(
                gameId = gameId,
                channelName = channelName,
                forceOverwrite = forceOverwrite,
                currentDeviceId = deviceId,
                latestServerSave = latestServerSave,
                localModified = localModified
            )
            if (conflictDecision != null && conflictDecision.isConflict) {
                return@withContext SaveSyncResult.Conflict(
                    gameId = gameId,
                    localTimestamp = conflictDecision.localTimestamp,
                    serverTimestamp = conflictDecision.serverTimestamp,
                    serverDeviceName = conflictDecision.serverDeviceName,
                    serverSaveId = latestServerSave?.id,
                    localContentHash = contentHash,
                    serverContentHash = latestServerSave?.contentHash
                )
            }

            val uploadStartTime = System.currentTimeMillis()
            Logger.debug(TAG, "[SaveSync] UPLOAD gameId=$gameId | HTTP request | fileName=$uploadFileName, size=${uploadFile.length()}bytes, serverSavesCount=${serverSaves.size}")

            SaveDebugLogger.logSyncUploadStarted(
                gameId = gameId,
                gameName = game.title,
                channel = channelName,
                sizeBytes = uploadFile.length(),
                contentHash = contentHash
            )

            val requestBody = uploadFile.asRequestBody("application/octet-stream".toMediaType())
            val filePart = MultipartBody.Part.createFormData("saveFile", uploadFileName, requestBody)

            val slotForUpload = channelName ?: SaveSyncApiClient.AUTOSAVE_SLOT_NAME
            val isAutosaveSlot = SaveSyncApiClient.isAutosaveChannel(channelName)
            val autocleanupEnabled = isAutosaveSlot
            val autocleanupLimit = if (isAutosaveSlot) SaveSyncApiClient.AUTOCLEANUP_LIMIT else null
            val response = if (deviceId != null) {
                api.uploadSaveWithDevice(rommId, serverEmulator, deviceId, overwrite = forceOverwrite, slot = slotForUpload, autocleanup = autocleanupEnabled, autocleanupLimit = autocleanupLimit, saveFile = filePart)
            } else {
                api.uploadSave(rommId, serverEmulator, slot = slotForUpload, autocleanup = autocleanupEnabled, autocleanupLimit = autocleanupLimit, filePart)
            }

            if (response.code() == 409) {
                val serverTime = latestServerSave?.let { SaveSyncApiClient.parseTimestamp(it.updatedAt) } ?: Instant.now()
                val conflictLocalTime = syncEntity?.lastSyncedAt ?: localModified
                Logger.debug(TAG, "[SaveSync] UPLOAD gameId=$gameId | Decision=CONFLICT | Server returned 409 (device out of sync)")
                return@withContext SaveSyncResult.Conflict(
                    gameId = gameId,
                    localTimestamp = conflictLocalTime,
                    serverTimestamp = serverTime,
                    serverDeviceName = conflictDetector.extractUploaderDeviceName(latestServerSave, deviceId),
                    serverSaveId = latestServerSave?.id,
                    localContentHash = contentHash,
                    serverContentHash = latestServerSave?.contentHash
                )
            }

            if (response.isSuccessful) {
                val serverSave = response.body()
                    ?: return@withContext SaveSyncResult.Error("Empty response from server")
                Logger.info(TAG, "[SaveSync] UPLOAD gameId=$gameId | Complete | serverSaveId=${serverSave.id}, fileName=$uploadFileName")
                val serverTimestamp = SaveSyncApiClient.parseTimestamp(serverSave.updatedAt)
                val currentDeviceSync = serverSave.deviceSyncs?.firstOrNull { it.isCurrent }
                saveSyncDao.upsert(
                    SaveSyncEntity(
                        id = syncEntity?.id ?: 0,
                        gameId = gameId, romFileId = syncEntity?.romFileId ?: romFileId,
                        rommId = rommId,
                        emulatorId = resolvedEmulatorId,
                        channelName = SaveSyncApiClient.syncKeyOf(channelName),
                        rommSaveId = serverSave.id,
                        localSavePath = localPath,
                        localUpdatedAt = serverTimestamp,
                        serverUpdatedAt = serverTimestamp,
                        lastSyncedAt = Instant.now(),
                        syncStatus = SaveSyncEntity.STATUS_SYNCED,
                        lastUploadedHash = serverSave.contentHash?.takeIf { client.getCapabilities().trustsServerHash },
                        localContentHash = contentHash,
                        localIdentityHash = localIdentity,
                        lastSyncDeviceId = serverSave.originDeviceId ?: currentDeviceSync?.deviceId ?: deviceId ?: syncEntity?.lastSyncDeviceId,
                        lastSyncDeviceName = serverSave.originDeviceName() ?: currentDeviceSync?.deviceName ?: syncEntity?.lastSyncDeviceName,
                        userSelectedRestorePoint = false,
                        ownerUserId = syncEntity?.ownerUserId ?: ownerUserId
                    )
                )

                prepared.sigilState?.let { saveHandlerRegistry.sigil.commit(it) }
                Logger.debug(TAG, "[SaveSync] UPLOAD gameId=$gameId | wrote lastUploadedHash=${serverSave.contentHash} (server-verified; localHash=$contentHash)")
                if (serverSave.contentHash != null && serverSave.contentHash != contentHash) {
                    Logger.warn(TAG, "[SaveSync] HASH-MISMATCH gameId=$gameId | localHash=$contentHash serverHash=${serverSave.contentHash} file=${uploadFile.name} size=${uploadFile.length()} - client zip-hash algorithm has drifted from server _compute_zip_hash")
                }

                reconcileCacheRowsAfterUpload(
                    version = version,
                    ownerUserId = ownerUserId,
                    channelName = channelName,
                    uploadedCacheId = uploadedCacheId,
                    serverSave = serverSave
                )

                SaveDebugLogger.logSyncUploadCompleted(
                    gameId = gameId,
                    gameName = game.title,
                    channel = channelName,
                    serverId = serverSave.id,
                    durationMs = System.currentTimeMillis() - uploadStartTime
                )

                SaveSyncResult.Success(rommSaveId = serverSave.id, serverTimestamp = serverTimestamp)
            } else {
                val errorBody = response.errorBody()?.string()
                Logger.error(TAG, "[SaveSync] UPLOAD gameId=$gameId | HTTP failed | status=${response.code()}, body=$errorBody")

                SaveDebugLogger.logSyncUploadFailed(
                    gameId = gameId,
                    gameName = game.title,
                    channel = channelName,
                    error = "HTTP ${response.code()}: $errorBody"
                )

                if (response.code() == 404 && dropSyncStateIfRomIsGone(gameId, rommId, game.title, ownerUserId)) {
                    SaveSyncResult.NotConfigured
                } else {
                    SaveSyncResult.Error("Upload failed: ${response.code()}")
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Logger.error(TAG, "[SaveSync] UPLOAD gameId=$gameId | Exception during upload", e)

            SaveDebugLogger.logSyncUploadFailed(
                gameId = gameId,
                gameName = game.title,
                channel = channelName,
                error = e.message ?: "Unknown exception"
            )

            SaveSyncResult.Error(e.message ?: "Upload failed")
        } finally {
            if (prepared.isTemporary) fileToUpload.delete()
            tempTrailerFile?.delete()
        }
    }

    /**
     * Uploads the bytes held by a cache row rather than whatever is on the live save path.
     *
     * [ownerApi], when set, is the client of the account that owns the cache row: a queued upload
     * belongs to the account that created it, and negotiation is evaluated against that account's
     * token and device row, so the live connection must not stand in for it.
     */
    suspend fun uploadCacheEntry(
        version: SaveVersion,
        rommId: Long,
        emulatorId: String,
        channelName: String,
        cacheFile: File,
        contentHash: String?,
        overwrite: Boolean = false,
        uploadedCacheId: Long? = null,
        ownerApi: AccountApi? = null
    ): SaveSyncResult = withContext(Dispatchers.IO) {
        if (!versionFiles.olderEndpointsCarry(version)) return@withContext SaveSyncResult.KeptOnDevice
        val (gameId, romFileId) = version
        Logger.debug(TAG, "[SaveSync] UPLOAD_CACHE gameId=$gameId channel=$channelName | Starting cache upload | file=${cacheFile.name}, size=${cacheFile.length()}, overwrite=$overwrite, owner=${ownerApi?.rommUserId}")
        val client = apiClient.get()
        val api = ownerApi?.api ?: client.getApi()
            ?: return@withContext SaveSyncResult.NotConfigured
        val deviceId = ownerApi?.deviceId ?: client.getDeviceId()
        val ownerUserId = ownerApi?.rommUserId ?: syncPreferencesRepository.getRommUserId()

        if (!cacheFile.exists() || cacheFile.length() <= SaveSyncApiClient.MIN_VALID_SAVE_SIZE_BYTES) {
            Logger.warn(TAG, "[SaveSync] UPLOAD_CACHE gameId=$gameId | Cache file missing or empty | exists=${cacheFile.exists()}, size=${cacheFile.length()}")
            uploadedCacheId?.let { saveCacheDao.clearRemoteSyncFlag(it) }
            return@withContext SaveSyncResult.NotConfigured
        }

        val game = versionFiles.resolve(version)?.game
            ?: return@withContext SaveSyncResult.Error("Game not found")

        val resolvedEmulatorId = if (emulatorId == "default" || emulatorId.isBlank()) {
            client.resolveEmulatorForGame(game) ?: return@withContext if (client.launchesAdHoc(game)) {
                SaveSyncResult.NotConfigured
            } else {
                SaveSyncResult.Error("Cannot determine emulator")
            }
        } else {
            emulatorId
        }
        val serverEmulator = EmulatorRegistry.toServerEmulator(resolvedEmulatorId, client.resolveCoreForGame(game, resolvedEmulatorId))

        val config = SavePathRegistry.getConfigForPlatform(resolvedEmulatorId, game.platformSlug)
        val gciGame = config?.usesGciFormat == true &&
            !client.isSigilRoutedFor(version, config, game.platformSlug, resolvedEmulatorId)
        if (gciGame && !saveArchiver.isZipArchive(cacheFile) && GameCubeHeaderParser.parseGciHeader(cacheFile) == null) {
            Logger.warn(TAG, "[SaveSync] UPLOAD_CACHE gameId=$gameId | Cache file is not a GameCube memory card file, not uploading | file=${cacheFile.name}")
            uploadedCacheId?.let { saveCacheDao.clearRemoteSyncFlag(it) }
            return@withContext SaveSyncResult.NotConfigured
        }

        try {
            val ext = cacheFile.extension
            val uploadFileName = if (ext.isNotEmpty()) "$channelName.$ext" else channelName

            val requestBody = cacheFile.asRequestBody("application/octet-stream".toMediaType())
            val filePart = MultipartBody.Part.createFormData("saveFile", uploadFileName, requestBody)

            val response = if (deviceId != null) {
                api.uploadSaveWithDevice(
                    romId = rommId,
                    emulator = serverEmulator,
                    deviceId = deviceId,
                    overwrite = overwrite,
                    slot = channelName,
                    autocleanup = true,
                    autocleanupLimit = SaveSyncApiClient.AUTOCLEANUP_LIMIT,
                    saveFile = filePart
                )
            } else {
                api.uploadSave(
                    romId = rommId,
                    emulator = serverEmulator,
                    slot = channelName,
                    autocleanup = true,
                    autocleanupLimit = SaveSyncApiClient.AUTOCLEANUP_LIMIT,
                    saveFile = filePart
                )
            }

            if (response.code() == 409) {
                val conflictSaves = runCatchingCancellable { serverSavesFor(version, rommId, ownerApi) }
                    .onFailure { Logger.warn(TAG, "[SaveSync] UPLOAD_CACHE gameId=$gameId | Could not read the server save it conflicts with", it) }
                    .getOrDefault(emptyList())
                val conflictSlotSave = conflictSaves
                    .filter { it.slot != null && SaveSyncApiClient.equalsNormalized(it.slot, channelName) }
                    .maxByOrNull { SaveSyncApiClient.parseTimestamp(it.updatedAt) }
                val serverTime = conflictSlotSave?.let { SaveSyncApiClient.parseTimestamp(it.updatedAt) } ?: Instant.now()
                val conflictLocalTime = saveSyncDao.getByGameEmulatorAndChannel(gameId, romFileId, emulatorId, SaveSyncApiClient.syncKeyOf(channelName), ownerUserId)?.lastSyncedAt
                    ?: Instant.ofEpochMilli(cacheFile.lastModified())
                Logger.debug(TAG, "[SaveSync] UPLOAD_CACHE gameId=$gameId | Server returned 409 (device out of sync for slot=$channelName) | preSyncTime=$conflictLocalTime, server=$serverTime")
                return@withContext SaveSyncResult.Conflict(
                    gameId = gameId,
                    localTimestamp = conflictLocalTime,
                    serverTimestamp = serverTime,
                    serverDeviceName = conflictDetector.extractUploaderDeviceName(conflictSlotSave, deviceId),
                    serverSaveId = conflictSlotSave?.id,
                    localContentHash = contentHash,
                    serverContentHash = conflictSlotSave?.contentHash
                )
            }

            if (response.isSuccessful) {
                val serverSave = response.body()
                    ?: return@withContext SaveSyncResult.Error("Empty response from server")
                val serverTime = SaveSyncApiClient.parseTimestamp(serverSave.updatedAt)
                Logger.info(TAG, "[SaveSync] UPLOAD_CACHE gameId=$gameId | Complete | serverSaveId=${serverSave.id}, channel=$channelName, serverTime=$serverTime")
                reconcileCacheRowsAfterUpload(
                    version = version,
                    ownerUserId = ownerUserId,
                    channelName = channelName,
                    uploadedCacheId = uploadedCacheId,
                    serverSave = serverSave
                )
                saveSyncDao.getByGameEmulatorAndChannel(gameId, romFileId, resolvedEmulatorId, SaveSyncApiClient.syncKeyOf(channelName), ownerUserId)?.let { row ->
                    saveSyncDao.updateLocalContentHash(row.id, saveArchiver.calculateContentHash(cacheFile))
                    serverSave.contentHash?.takeIf { client.getCapabilities().trustsServerHash }?.let {
                        saveSyncDao.updateLastUploadedHash(row.id, it)
                    }
                }
                clearUserSelectedRestorePointIfSet(version, resolvedEmulatorId, channelName, ownerUserId)
                SaveSyncResult.Success(rommSaveId = serverSave.id, serverTimestamp = serverTime)
            } else {
                val errorBody = response.errorBody()?.string()
                Logger.error(TAG, "[SaveSync] UPLOAD_CACHE gameId=$gameId | HTTP failed | status=${response.code()}, body=$errorBody")
                if (response.code() == 404 && dropSyncStateIfRomIsGone(gameId, rommId, game.title, ownerUserId)) {
                    SaveSyncResult.NotConfigured
                } else {
                    SaveSyncResult.Error("Upload failed: ${response.code()}")
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Logger.error(TAG, "[SaveSync] UPLOAD_CACHE gameId=$gameId | Exception during upload", e)
            SaveSyncResult.Error(e.message ?: "Upload failed")
        }
    }

    /**
     * A 404 from an upload is ambiguous, so the rom is asked for directly before anything is
     * removed: only a rom the server also denies is treated as gone. Its sync rows and the
     * server half of its cached saves go with it, because they address a rom that will never
     * answer again and every retry is another failure the user has no way to clear. A
     * negative id is Argosy's own marker for a rom that left the library and needs no call.
     *
     * Returns whether the sync state was dropped. Cached save files are never removed; only
     * their link to the server is.
     */
    private suspend fun dropSyncStateIfRomIsGone(
        gameId: Long,
        rommId: Long,
        gameTitle: String,
        ownerUserId: Long?
    ): Boolean {
        val confirmedGone = rommId < 0 || apiClient.get().romIsMissing(rommId)
        if (!confirmedGone) {
            Logger.debug(TAG, "[SaveSync] UPLOAD gameId=$gameId | 404 but rom $rommId still exists, leaving sync state alone")
            return false
        }

        saveSyncDao.deleteByGameForOwner(gameId, ownerUserId)
        saveCacheDao.clearRemoteLinkage(gameId, ownerUserId)
        Logger.warn(
            TAG,
            "[SaveSync] UPLOAD gameId=$gameId | rom $rommId is gone from the server; dropped sync state for $gameTitle, kept its cached saves"
        )
        return true
    }

    private suspend fun keepOnDevice(
        version: SaveVersion,
        emulatorId: String,
        channelName: String?,
        isHardcore: Boolean
    ): SaveSyncResult {
        val file = versionFiles.resolve(version) ?: return SaveSyncResult.NoSaveFound
        val client = apiClient.get()
        val emulator = emulatorId.takeUnless { it.isBlank() || it == "default" }
            ?: client.resolveEmulatorForGame(file.game)
            ?: return SaveSyncResult.NoSaveFound
        val savePath = savePathResolver.discoverSavePath(
            file,
            emulator,
            client.resolveCoreForGame(file.game, emulator),
            emulatorResolver.getEmulatorPackageForGame(file.game.id, file.game.platformId, file.game.platformSlug)
        ) ?: return SaveSyncResult.NoSaveFound
        val lastWasAnother = saveOwnershipTracker.otherGameAt(savePath, emulator, version) != null ||
            saveOwnershipTracker.otherVersionAt(savePath, emulator, version) != null
        if (lastWasAnother) return SaveSyncResult.NoSaveFound
        val cached = saveCacheManager.get().cacheCurrentSave(
            version, emulator, savePath, channelName, isHardcore = isHardcore, needsRemoteSync = true
        )
        if (cached is SaveCacheManager.CacheResult.Duplicate) saveCacheDao.markUnsent(cached.cacheId)
        Logger.info(TAG, "[SaveSync] UPLOAD gameId=${version.gameId} | $version has no place on this server, its save stays here | cached=$cached")
        return if (cached.success) SaveSyncResult.KeptOnDevice else SaveSyncResult.NoSaveFound
    }

    private suspend fun serverSavesFor(version: SaveVersion, rommId: Long, ownerApi: AccountApi?): List<RomMSave> {
        val client = apiClient.get()
        return if (ownerApi != null) {
            client.checkSavesForGame(version, rommId, ownerApi)
        } else {
            client.checkSavesForGame(version, rommId)
        }
    }

    private suspend fun clearUserSelectedRestorePointIfSet(
        version: SaveVersion,
        emulatorId: String,
        channelName: String?,
        ownerUserId: Long?
    ) {
        val row = saveSyncDao.getByGameEmulatorAndChannel(
            version.gameId, version.romFileId, emulatorId, SaveSyncApiClient.syncKeyOf(channelName), ownerUserId
        )
        if (row?.userSelectedRestorePoint == true) {
            saveSyncDao.clearUserSelectedRestorePoint(row.id)
        }
    }

    private suspend fun reconcileCacheRowsAfterUpload(
        version: SaveVersion,
        ownerUserId: Long?,
        channelName: String?,
        uploadedCacheId: Long?,
        serverSave: RomMSave
    ) {
        val (gameId, romFileId) = version
        uploadedCacheId?.let { saveCacheDao.updateServerCurrentAtSync(it, true) }
        val verifiedHash = serverSave.contentHash ?: return
        val serverTimestamp = SaveSyncApiClient.parseTimestamp(serverSave.updatedAt)
        val matches = saveCacheDao.getAllByGameChannelAndHash(gameId, romFileId, ownerUserId, channelName, verifiedHash)
        val older = matches.firstOrNull { uploadedCacheId == null || it.id != uploadedCacheId }
        if (uploadedCacheId != null && older != null) {
            saveCacheManager.get().deleteCachedSave(uploadedCacheId)
            if (older.rommSaveId != serverSave.id) {
                saveCacheDao.updateRommSaveId(older.id, serverSave.id)
            }
            saveCacheDao.markSynced(older.id, Instant.now())
            if (serverTimestamp != null && older.cachedAt != serverTimestamp) {
                saveCacheDao.updateCachedAt(older.id, serverTimestamp)
            }
            Logger.debug(TAG, "[SaveSync] UPLOAD gameId=$gameId | Discarded duplicate cache row | cacheId=$uploadedCacheId (existingCacheId=${older.id})")
            return
        }
        val keeper = matches.firstOrNull { uploadedCacheId != null && it.id == uploadedCacheId }
            ?: matches.firstOrNull()
            ?: uploadedCacheId?.let { saveCacheDao.getById(it) }
            ?: return
        saveCacheDao.updateServerCurrentAtSync(keeper.id, true)
        if (keeper.rommSaveId != serverSave.id) {
            saveCacheDao.updateRommSaveId(keeper.id, serverSave.id)
            Logger.debug(TAG, "[SaveSync] UPLOAD gameId=$gameId | Self-healed orphan cache row | cacheId=${keeper.id}, rommSaveId=${serverSave.id}")
        }
        if (serverSave.contentHash != null && keeper.contentHash != serverSave.contentHash) {
            saveCacheDao.updateContentHash(keeper.id, serverSave.contentHash)
            Logger.debug(TAG, "[SaveSync] UPLOAD gameId=$gameId | Adopted server hash on cache row | cacheId=${keeper.id}, serverHash=${serverSave.contentHash}")
        }
        if (serverTimestamp != null && keeper.cachedAt != serverTimestamp) {
            saveCacheDao.updateCachedAt(keeper.id, serverTimestamp)
            Logger.debug(TAG, "[SaveSync] UPLOAD gameId=$gameId | Aligned cache cachedAt to server updatedAt | cacheId=${keeper.id}, serverTimestamp=$serverTimestamp")
        }
    }

    companion object {
        private const val TAG = "SaveUploader"
    }
}
