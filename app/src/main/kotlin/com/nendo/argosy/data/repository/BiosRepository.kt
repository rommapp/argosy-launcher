package com.nendo.argosy.data.repository

import android.content.Context
import com.nendo.argosy.data.emulator.BiosFolderReach
import com.nendo.argosy.data.emulator.BiosPathConfig
import com.nendo.argosy.data.emulator.BiosPathRegistry
import com.nendo.argosy.data.emulator.EffectiveBiosFolder
import com.nendo.argosy.data.emulator.EmulatorBiosFolders
import com.nendo.argosy.data.emulator.EmulatorRegistry
import com.nendo.argosy.data.emulator.EmulatorResolver
import com.nendo.argosy.data.emulator.PeanutsBiosInstaller
import com.nendo.argosy.data.emulator.PeanutsBiosResult
import com.nendo.argosy.data.emulator.PeanutsNative
import com.nendo.argosy.data.emulator.SwitchKeyManager
import com.nendo.argosy.data.local.dao.FirmwareDao
import com.nendo.argosy.data.local.dao.getDownloadedForPlatformFamily
import com.nendo.argosy.data.platform.PlatformDefinitions
import com.nendo.argosy.data.local.dao.PlatformDao
import com.nendo.argosy.data.local.entity.FirmwareEntity
import com.nendo.argosy.data.local.entity.PlatformEntity
import com.nendo.argosy.data.preferences.BuiltinEmulatorPreferencesRepository
import com.nendo.argosy.data.preferences.StoragePreferencesRepository
import com.nendo.argosy.data.remote.romm.RomMApi
import com.nendo.argosy.data.remote.romm.RomMFirmware
import com.nendo.argosy.data.remote.romm.RomMResult
import com.nendo.argosy.data.storage.FileAccessLayer
import com.nendo.argosy.data.storage.StorageAttributionRepository
import com.nendo.argosy.data.storage.StorageCategory
import com.nendo.argosy.util.AppPaths
import com.nendo.argosy.util.FileNames
import com.nendo.argosy.util.Logger
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.security.MessageDigest
import java.time.Instant
import java.util.UUID
import java.util.zip.ZipFile
import java.util.zip.ZipInputStream
import javax.inject.Inject
import javax.inject.Singleton

private const val TAG = "BiosRepository"
private const val BIOS_INTERNAL_DIR = "bios"
private const val FIRMWARE_STALL_TIMEOUT_MS = 90_000L
private const val FIRMWARE_PART_SUFFIX = ".part"
private const val FIRMWARE_DOWNLOAD_ATTEMPTS = 6
private const val HTTP_PARTIAL_CONTENT = 206
private const val EDEN_EMULATOR_ID = "eden"
private const val SWITCH_SLUG = "switch"
private const val SWITCH_INSTALLED_FILES = 2
private const val PEANUTS_INSTALLED_FILES = 1

data class BiosPlatformStatus(
    val platformSlug: String,
    val platformName: String,
    val totalFiles: Int,
    val downloadedFiles: Int,
    val missingFiles: Int
)

data class BiosDownloadProgress(
    val firmwareId: Long,
    val fileName: String,
    val bytesDownloaded: Long,
    val totalBytes: Long
) {
    val progress: Float get() = if (totalBytes > 0) bytesDownloaded.toFloat() / totalBytes else 0f
}

sealed class BiosDownloadResult {
    data class Success(val localPath: String) : BiosDownloadResult()
    data class Error(val message: String) : BiosDownloadResult()
}

/**
 * Bulk-download progress: which file of how many, and how far into that file.
 *
 * The byte arguments are what let a single large file show movement. Reporting only the file index
 * left a multi-gigabyte download sitting on one unchanging notch for minutes, which reads as a hang.
 */
typealias FirmwareBulkProgress = (
    current: Int,
    total: Int,
    fileName: String,
    fileProgress: Float,
    bytesDownloaded: Long,
    totalBytes: Long
) -> Unit

data class FirmwareDownloadFailure(
    val fileName: String,
    val platformSlug: String,
    val reason: String
)

/**
 * What a bulk firmware download actually achieved.
 *
 * A count alone cannot distinguish a finished run from a partial one, so the caller reported every
 * run as complete and a file that never arrived looked downloaded until the user went looking for
 * it on disk. [failures] is what makes an incomplete run sayable.
 */
data class FirmwareDownloadSummary(
    val downloaded: Int = 0,
    val failures: List<FirmwareDownloadFailure> = emptyList()
)

@Singleton
class BiosRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val firmwareDao: FirmwareDao,
    private val platformDao: PlatformDao,
    private val storagePreferencesRepository: StoragePreferencesRepository,
    private val builtinEmulatorPreferencesRepository: BuiltinEmulatorPreferencesRepository,
    private val switchKeyManager: SwitchKeyManager,
    private val attributionRepository: StorageAttributionRepository,
    private val fal: FileAccessLayer,
    private val peanutsBios: PeanutsBiosInstaller,
    private val emulatorResolver: EmulatorResolver,
    private val biosFolders: EmulatorBiosFolders
) {
    private var api: RomMApi? = null
    private val firmwareRowsLock = Mutex()

    fun setApi(api: RomMApi?) {
        this.api = api
    }

    private fun getInternalBiosDir(): File {
        val dir = File(context.filesDir, BIOS_INTERNAL_DIR)
        if (!dir.exists()) dir.mkdirs()
        return dir
    }

    private fun resolveBiosDir(basePath: String): File {
        val baseDir = File(basePath)
        return if (baseDir.name.equals("bios", ignoreCase = true)) {
            baseDir
        } else {
            File(basePath, "bios")
        }
    }

    /**
     * The directory BIOS is actually kept in: the configured location when one is set, the app's
     * own storage otherwise.
     *
     * Downloads resolve through here rather than writing to internal storage unconditionally. With
     * the write pinned to internal, a newly downloaded file did not appear at the configured
     * location until the setting was changed again and [migrateToCustomPath] happened to move it,
     * so the folder a user had pointed an emulator at stayed empty with nothing to explain why.
     */
    private suspend fun biosRootsArgosyWritesTo(): List<String> {
        val roots = mutableListOf(getInternalBiosDir().absolutePath)
        val customPath = storagePreferencesRepository.preferences.first().customBiosPath ?: return roots

        val customDir = resolveBiosDir(customPath)
        if (customDir.isDirectory && customDir.list() != null) {
            roots += customDir.absolutePath
        } else {
            Logger.info(TAG, "reconcile: configured BIOS dir unreadable, leaving its rows alone: $customDir")
        }
        return roots
    }

    private suspend fun getActiveBiosPlatformDir(platformSlug: String): File {
        val customPath = storagePreferencesRepository.preferences.first().customBiosPath
        val base = if (customPath != null) resolveBiosDir(customPath) else getInternalBiosDir()
        val dir = File(base, FileNames.sanitize(platformSlug))
        if (!dir.exists()) dir.mkdirs()
        return dir
    }

    /**
     * Copies [platformSlug]'s BIOS files into [targetPath] through [FileAccessLayer] and returns how
     * many were written. A file the folder already holds with the same contents is not counted.
     */
    suspend fun copyBiosForPlatformTo(platformSlug: String, targetPath: String): Int = withContext(Dispatchers.IO) {
        val sourceFiles = getActiveBiosPlatformDir(platformSlug).listFiles()
            ?.filter { it.isFile && !it.name.endsWith(FIRMWARE_PART_SUFFIX) }
            ?: return@withContext 0
        val targetDir = targetPath.trimEnd('/')
        if (!fal.isDirectory(targetDir) && !fal.mkdirs(targetDir)) {
            Logger.error(TAG, "Could not create $targetDir to copy BIOS for $platformSlug")
            return@withContext 0
        }
        fal.prepareFolderAccess(targetDir)
        var copied = 0
        for (file in sourceFiles) {
            try {
                when (copyThroughFileAccess(file, "$targetDir/${file.name}") { calculateMd5(file) }) {
                    FirmwareWrite.WRITTEN -> copied++
                    FirmwareWrite.ALREADY_CURRENT -> Unit
                    FirmwareWrite.FAILED -> Logger.error(TAG, "Failed to copy BIOS file ${file.name} to $targetDir")
                }
            } catch (e: Exception) {
                Logger.error(TAG, "Failed to copy BIOS file ${file.name} to $targetDir", e)
            }
        }
        if (copied > 0 && !fal.commitSaveAccess(targetDir)) {
            Logger.error(TAG, "BIOS copies did not reach $targetDir")
            return@withContext 0
        }
        if (copied > 0 && fal.isRestrictedPath(targetDir)) biosFolders.adoptAppOwnership(targetDir)
        Logger.info(TAG, "Copied $copied BIOS files for $platformSlug to $targetDir")
        copied
    }

    fun getLibretroSystemDir(): File {
        val dir = AppPaths.libretroSystemDir(context.filesDir)
        if (!dir.exists()) dir.mkdirs()
        return dir
    }

    suspend fun syncPlatformFirmware(
        platformId: Long,
        platformSlug: String,
        firmware: List<RomMFirmware>
    ) = withContext(Dispatchers.IO) {
        firmwareRowsLock.withLock { reconcilePlatformFirmware(platformId, platformSlug, firmware) }
    }

    private suspend fun reconcilePlatformFirmware(
        platformId: Long,
        platformSlug: String,
        firmware: List<RomMFirmware>
    ) {
        val offered = firmware.filterNot { BiosPathRegistry.isRetiredFirmware(it.fileName) }
        val (missing, available) = offered.partition { it.missingFromFs }
        val heldWhileMissing = missing.filter { firmwareDao.getByRommId(it.id)?.localPath != null }.map { it.id }
        if (missing.isNotEmpty()) {
            Logger.info(TAG, "Skipping ${missing.size} firmware files missing from the server for $platformSlug, keeping ${heldWhileMissing.size} already downloaded")
        }
        if (available.isEmpty() && heldWhileMissing.isEmpty()) {
            Logger.info(TAG, "No firmware available for $platformSlug, clearing its server entries")
            firmwareDao.deleteServerFirmwareByPlatform(platformId)
            return
        }

        Logger.info(TAG, "Syncing ${available.size} firmware files for $platformSlug")

        val localByName = firmwareDao.getLocalByPlatform(platformId).associateBy { it.fileName.lowercase() }
        val entities = available.mapNotNull { fw ->
            val local = localByName[fw.fileName.lowercase()]
            if (local != null && !serverCopyWins(local, fw)) {
                Logger.info(TAG, "${fw.fileName}: keeping the copy found on this device over the server's")
                return@mapNotNull null
            }
            val existing = firmwareDao.getByRommId(fw.id) ?: local
            val replaced = existing?.localPath != null && serverCopyChanged(existing, fw)
            if (replaced) {
                Logger.info(TAG, "${fw.fileName} changed on the server, its local copy needs downloading again")
            }
            val kept = existing?.takeUnless { replaced }
            FirmwareEntity(
                id = existing?.id ?: 0,
                platformId = platformId,
                platformSlug = platformSlug,
                rommId = fw.id,
                fileName = fw.fileName,
                filePath = fw.filePath,
                fileSizeBytes = fw.fileSizeBytes,
                md5Hash = fw.md5Hash,
                sha1Hash = fw.sha1Hash,
                localPath = kept?.localPath,
                downloadedAt = kept?.downloadedAt,
                lastVerifiedAt = kept?.lastVerifiedAt
            ).takeIf { it != existing }
        }

        if (entities.isNotEmpty()) firmwareDao.upsertAll(entities)
        firmwareDao.deleteRemovedServerFirmware(platformId, available.map { it.id } + heldWhileMissing)
    }

    private fun serverCopyWins(local: FirmwareEntity, offered: RomMFirmware): Boolean =
        local.localPath == null || BiosPathRegistry.isUpstreamMd5(offered.fileName, offered.md5Hash)

    private fun serverCopyChanged(stored: FirmwareEntity, offered: RomMFirmware): Boolean {
        val md5 = offered.md5Hash
        val sha1 = offered.sha1Hash
        return when {
            md5 != null && stored.md5Hash != null -> !md5.equals(stored.md5Hash, ignoreCase = true)
            sha1 != null && stored.sha1Hash != null -> !sha1.equals(stored.sha1Hash, ignoreCase = true)
            else -> offered.fileSizeBytes > 0 && stored.fileSizeBytes > 0 &&
                offered.fileSizeBytes != stored.fileSizeBytes
        }
    }

    /**
     * Deletes firmware no supported emulator reads from Argosy's own BIOS folders, finished or
     * partial, along with its rows. The server's copy is never touched.
     */
    suspend fun purgeRetiredFirmware() = withContext(Dispatchers.IO) {
        firmwareRowsLock.withLock {
            val retiredRows = firmwareDao.getAll().filter { BiosPathRegistry.isRetiredFirmware(it.fileName) }
            if (retiredRows.isNotEmpty()) firmwareDao.deleteByIds(retiredRows.map { it.id })

            val freed = biosRootsArgosyWritesTo()
                .flatMap { root -> File(root).listFiles()?.filter { it.isDirectory }.orEmpty() }
                .flatMap { platformDir -> platformDir.listFiles()?.filter { it.isFile }.orEmpty() }
                .filter { BiosPathRegistry.isRetiredFirmware(it.name.removeSuffix(FIRMWARE_PART_SUFFIX)) }
                .sumOf { file ->
                    val size = file.length()
                    if (file.delete()) size else 0L.also { Logger.warn(TAG, "Could not delete retired firmware $file") }
                }
            if (freed > 0 || retiredRows.isNotEmpty()) {
                Logger.info(TAG, "Purged retired firmware: ${retiredRows.size} rows, $freed bytes freed")
                attributionRepository.markDirty(StorageCategory.BIOS)
            }
        }
    }

    suspend fun downloadFirmware(
        firmwareId: Long,
        onProgress: ((BiosDownloadProgress) -> Unit)? = null
    ): BiosDownloadResult = withContext(Dispatchers.IO) {
        val firmware = firmwareDao.getByRommId(firmwareId)
        if (firmware == null) {
            Logger.error(TAG, "Download failed: Firmware not found for rommId=$firmwareId")
            return@withContext BiosDownloadResult.Error("Firmware not found")
        }
        if (firmware.isLocal) return@withContext restoreLocalCopy(firmware)
        val currentApi = api
        if (currentApi == null) {
            Logger.error(TAG, "Download failed: API not connected")
            return@withContext BiosDownloadResult.Error("Not connected")
        }

        val platformDir = getActiveBiosPlatformDir(firmware.platformSlug)
        val diskName = FileNames.sanitize(firmware.fileName)
        val targetFile = File(platformDir, diskName)
        val partFile = File(platformDir, "$diskName$FIRMWARE_PART_SUFFIX")

        val expectedBytes = firmware.fileSizeBytes

        try {
            Logger.info(TAG, "Downloading firmware: ${firmware.fileName} (id=${firmware.rommId})")

            if (expectedBytes > 0 && partFile.length() > expectedBytes) {
                partFile.delete()
            }

            var attempt = 0
            var lastError: String? = null

            while (attempt < FIRMWARE_DOWNLOAD_ATTEMPTS) {
                attempt++
                val resumeFrom = partFile.length()
                if (expectedBytes > 0 && resumeFrom == expectedBytes) break

                val range = if (resumeFrom > 0) "bytes=$resumeFrom-" else null
                if (range != null) {
                    Logger.info(
                        TAG,
                        "Resuming ${firmware.fileName} from $resumeFrom bytes (attempt $attempt)"
                    )
                }

                val response = currentApi.downloadFirmware(firmware.rommId, firmware.fileName, range)
                if (!response.isSuccessful) {
                    Logger.error(TAG, "Download failed for ${firmware.fileName}: HTTP ${response.code()}")
                    return@withContext BiosDownloadResult.Error("Download failed: HTTP ${response.code()}")
                }

                val body = response.body()
                    ?: return@withContext BiosDownloadResult.Error("Empty response")

                val serverResumed = response.code() == HTTP_PARTIAL_CONTENT
                if (resumeFrom > 0 && !serverResumed) {
                    Logger.info(TAG, "Server ignored the range request, restarting ${firmware.fileName}")
                    partFile.delete()
                }

                val startedAt = if (serverResumed) resumeFrom else 0L
                val totalBytes = if (expectedBytes > 0) expectedBytes else body.contentLength()

                try {
                    body.byteStream().use { input ->
                        FileOutputStream(partFile, startedAt > 0).use { output ->
                            val buffer = ByteArray(8192)
                            var bytesRead: Int
                            var totalBytesRead = startedAt
                            var lastReadAt = System.currentTimeMillis()

                            while (input.read(buffer).also { bytesRead = it } != -1) {
                                if (System.currentTimeMillis() - lastReadAt > FIRMWARE_STALL_TIMEOUT_MS) {
                                    throw java.io.IOException("Firmware download stalled")
                                }
                                output.write(buffer, 0, bytesRead)
                                lastReadAt = System.currentTimeMillis()
                                totalBytesRead += bytesRead
                                onProgress?.invoke(
                                    BiosDownloadProgress(
                                        firmwareId = firmware.rommId,
                                        fileName = firmware.fileName,
                                        bytesDownloaded = totalBytesRead,
                                        totalBytes = totalBytes
                                    )
                                )
                            }
                        }
                    }
                    lastError = null
                } catch (e: java.io.IOException) {
                    lastError = e.message ?: "Connection interrupted"
                    Logger.warn(
                        TAG,
                        "${firmware.fileName} interrupted at ${partFile.length()} bytes " +
                            "(attempt $attempt of $FIRMWARE_DOWNLOAD_ATTEMPTS): $lastError"
                    )
                    if (partFile.length() <= resumeFrom) break
                    continue
                }

                if (expectedBytes <= 0 || partFile.length() >= expectedBytes) break
            }

            if (lastError != null && (expectedBytes <= 0 || partFile.length() != expectedBytes)) {
                Logger.error(TAG, "Gave up on ${firmware.fileName}: $lastError")
                return@withContext BiosDownloadResult.Error(lastError)
            }

            if (expectedBytes > 0 && partFile.length() != expectedBytes) {
                Logger.error(
                    TAG,
                    "Short read for ${firmware.fileName}: got ${partFile.length()} of $expectedBytes bytes"
                )
                return@withContext BiosDownloadResult.Error("Download incomplete, try again")
            }

            if (firmware.md5Hash != null) {
                val actualMd5 = calculateMd5(partFile)
                if (!actualMd5.equals(firmware.md5Hash, ignoreCase = true)) {
                    partFile.delete()
                    return@withContext BiosDownloadResult.Error("MD5 mismatch: expected ${firmware.md5Hash}, got $actualMd5")
                }
            }

            firmwareRowsLock.withLock {
                val current = firmwareDao.getByRommId(firmware.rommId)
                if (current == null) {
                    partFile.delete()
                    Logger.info(TAG, "Dropped ${firmware.fileName}: the server stopped offering it during the download")
                    return@withContext BiosDownloadResult.Error("No longer offered by the server")
                }
                targetFile.delete()
                if (!partFile.renameTo(targetFile)) {
                    partFile.delete()
                    Logger.error(TAG, "Could not move ${firmware.fileName} into place")
                    return@withContext BiosDownloadResult.Error("Could not save the downloaded file")
                }
                firmwareDao.updateLocalPath(current.id, targetFile.absolutePath, Instant.now())
            }
            if (firmware.rommId in storagePreferencesRepository.getSkippedFirmwareIds()) {
                storagePreferencesRepository.setFirmwareSkipped(firmware.rommId, skipped = false)
            }
            Logger.info(TAG, "Downloaded firmware: ${firmware.fileName}")

            attributionRepository.markDirty(StorageCategory.BIOS)
            BiosDownloadResult.Success(targetFile.absolutePath)
        } catch (e: Exception) {
            Logger.error(TAG, "Failed to download firmware: ${e.message}", e)
            BiosDownloadResult.Error(e.message ?: "Download failed")
        }
    }

    /**
     * Clears the recorded path of any firmware whose file is no longer on disk, so a BIOS that was
     * moved or deleted counts as missing again and can be fetched a second time.
     *
     * Only directories Argosy downloads into are examined, and a configured one only while it
     * reads back, so an unmounted card is unreachable rather than empty. Copies distributed into
     * an emulator's own folder are left alone: absent there means the emulator or the user moved
     * it, which redownloading does not address.
     *
     * Returns how many rows were cleared.
     */
    suspend fun reconcileDownloadedFirmware(): Int = withContext(Dispatchers.IO) {
        val ownedRoots = biosRootsArgosyWritesTo()
        var cleared = 0
        for (firmware in firmwareDao.getAllDownloaded()) {
            val path = firmware.localPath ?: continue
            if (ownedRoots.none { path.startsWith(it) }) continue
            if (File(path).exists()) continue
            firmwareDao.updateLocalPath(firmware.id, null, null)
            cleared++
        }
        if (cleared > 0) {
            Logger.info(TAG, "Reconciled firmware: $cleared recorded file(s) no longer on disk")
            attributionRepository.markDirty(StorageCategory.BIOS)
        }
        cleared
    }

    suspend fun downloadAllMissing(
        onProgress: FirmwareBulkProgress? = null
    ): FirmwareDownloadSummary = withContext(Dispatchers.IO) {
        reconcileDownloadedFirmware()
        val skipped = storagePreferencesRepository.getSkippedFirmwareIds()
        val missing = firmwareDao.getSyncEnabledMissing().filterNot { it.rommId in skipped }
        if (missing.isEmpty()) return@withContext FirmwareDownloadSummary()

        Logger.info(TAG, "Downloading ${missing.size} missing firmware files")
        var downloaded = 0
        val failed = mutableListOf<FirmwareDownloadFailure>()

        missing.forEachIndexed { index, firmware ->
            onProgress?.invoke(index + 1, missing.size, firmware.fileName, 0f, 0L, firmware.fileSizeBytes)
            val step: (BiosDownloadProgress) -> Unit = { p ->
                onProgress?.invoke(
                    index + 1, missing.size, firmware.fileName, p.progress, p.bytesDownloaded, p.totalBytes
                )
            }
            when (val result = downloadFirmware(firmware.rommId, step)) {
                is BiosDownloadResult.Success -> downloaded++
                is BiosDownloadResult.Error -> failed += FirmwareDownloadFailure(
                    fileName = firmware.fileName,
                    platformSlug = firmware.platformSlug,
                    reason = result.message
                )
            }
        }

        Logger.info(TAG, "Downloaded $downloaded of ${missing.size} firmware files")
        FirmwareDownloadSummary(downloaded, failed)
    }

    /**
     * The files a platform's download button fetches: the missing ones, or every one when none is
     * missing. Files the user removed with [pruneFirmware] are left out of both.
     */
    suspend fun platformDownloadTargets(platformSlug: String): List<FirmwareEntity> = withContext(Dispatchers.IO) {
        reconcileDownloadedFirmware()
        val skipped = storagePreferencesRepository.getSkippedFirmwareIds()
        val wanted = firmwareDao.getByPlatformSlug(platformSlug).filterNot { it.rommId in skipped }
        wanted.filter { it.localPath == null }.ifEmpty { wanted }
    }

    suspend fun getSkippedFirmwareIds(): Set<Long> = storagePreferencesRepository.getSkippedFirmwareIds()

    /**
     * Deletes Argosy's downloaded copy of a firmware file and keeps bulk and platform downloads
     * from fetching it again, until the user downloads that file by itself. Copies already
     * distributed to emulators and the server's file are left alone.
     */
    suspend fun pruneFirmware(rommId: Long): Boolean = withContext(Dispatchers.IO) {
        val ownedRoots = biosRootsArgosyWritesTo()
        val pruned = firmwareRowsLock.withLock {
            val firmware = firmwareDao.getByRommId(rommId) ?: return@withLock false
            val path = firmware.localPath
            if (path != null && ownedRoots.any { path.startsWith(it) }) {
                val file = File(path)
                if (file.exists() && !file.delete()) {
                    Logger.warn(TAG, "Could not delete ${firmware.fileName} | path=$path")
                    return@withLock false
                }
                File("$path$FIRMWARE_PART_SUFFIX").delete()
            }
            firmwareDao.updateLocalPath(firmware.id, null, null)
            true
        }
        if (pruned) {
            storagePreferencesRepository.setFirmwareSkipped(rommId, skipped = true)
            attributionRepository.markDirty(StorageCategory.BIOS)
        }
        pruned
    }

    /**
     * Copies a firmware file found on the device into Argosy's BIOS folder as [fileName] on
     * [platform] and returns whether a copy was added. A downloaded server copy, a server copy whose
     * MD5 is the upstream one and differs from [md5], and a local row in [skipped] are kept as they are.
     */
    suspend fun adoptLocalFirmware(
        platform: PlatformEntity,
        fileName: String,
        source: File,
        md5: String,
        skipped: Set<Long>
    ): Boolean = withContext(Dispatchers.IO) {
        val added = firmwareRowsLock.withLock {
            val existing = firmwareDao.getByPlatformAndFileName(platform.id, fileName)
            val existingOnDisk = existing?.localPath?.let { File(it).isFile } == true
            val target = File(getActiveBiosPlatformDir(platform.slug), FileNames.sanitize(existing?.fileName ?: fileName))
            when {
                existing == null -> {
                    placeFirmwareCopy(source, target)
                    val id = firmwareDao.insert(localFirmwareRow(platform, fileName, source, md5, target))
                    firmwareDao.updateRommId(id, -id)
                    true
                }
                existing.isLocal -> when {
                    existing.localPath == null && existing.rommId in skipped -> false
                    existingOnDisk && existing.md5Hash.equals(md5, ignoreCase = true) -> false
                    else -> {
                        placeFirmwareCopy(source, target)
                        firmwareDao.upsert(
                            localFirmwareRow(platform, existing.fileName, source, md5, target)
                                .copy(id = existing.id, rommId = existing.rommId)
                        )
                        true
                    }
                }
                existingOnDisk -> false
                BiosPathRegistry.isUpstreamMd5(existing.fileName, existing.md5Hash) -> {
                    if (!existing.md5Hash.equals(md5, ignoreCase = true)) {
                        false
                    } else {
                        placeFirmwareCopy(source, target)
                        firmwareDao.updateLocalPath(existing.id, target.absolutePath, Instant.now())
                        true
                    }
                }
                else -> {
                    placeFirmwareCopy(source, target)
                    firmwareDao.upsert(
                        localFirmwareRow(platform, existing.fileName, source, md5, target)
                            .copy(id = existing.id, rommId = -existing.id)
                    )
                    true
                }
            }
        }
        if (added) attributionRepository.markDirty(StorageCategory.BIOS)
        added
    }

    private fun localFirmwareRow(
        platform: PlatformEntity,
        fileName: String,
        source: File,
        md5: String,
        target: File
    ) = FirmwareEntity(
        platformId = platform.id,
        platformSlug = platform.slug,
        rommId = 0,
        fileName = fileName,
        filePath = source.absolutePath,
        fileSizeBytes = source.length(),
        md5Hash = md5,
        sha1Hash = null,
        localPath = target.absolutePath,
        downloadedAt = Instant.now(),
        isLocal = true
    )

    private suspend fun restoreLocalCopy(firmware: FirmwareEntity): BiosDownloadResult {
        val source = File(firmware.filePath)
        if (!source.isFile) {
            Logger.warn(TAG, "Local firmware source is gone | file=${firmware.fileName}, source=${firmware.filePath}")
            return BiosDownloadResult.Error("Source file missing")
        }
        if (firmware.md5Hash != null && !calculateMd5(source).equals(firmware.md5Hash, ignoreCase = true)) {
            Logger.warn(TAG, "Local firmware source changed since it was found | file=${firmware.fileName}")
            return BiosDownloadResult.Error("Source file changed")
        }
        val target = File(getActiveBiosPlatformDir(firmware.platformSlug), FileNames.sanitize(firmware.fileName))
        try {
            firmwareRowsLock.withLock {
                placeFirmwareCopy(source, target)
                firmwareDao.updateLocalPath(firmware.id, target.absolutePath, Instant.now())
            }
        } catch (e: java.io.IOException) {
            Logger.error(TAG, "Could not copy local firmware ${firmware.fileName}", e)
            return BiosDownloadResult.Error(e.message ?: "Copy failed")
        }
        if (firmware.rommId in storagePreferencesRepository.getSkippedFirmwareIds()) {
            storagePreferencesRepository.setFirmwareSkipped(firmware.rommId, skipped = false)
        }
        attributionRepository.markDirty(StorageCategory.BIOS)
        return BiosDownloadResult.Success(target.absolutePath)
    }

    suspend fun redownloadAll(
        onProgress: FirmwareBulkProgress? = null
    ): FirmwareDownloadSummary = withContext(Dispatchers.IO) {
        cleanupDisabledPlatformBios()
        reconcileDownloadedFirmware()

        val skipped = storagePreferencesRepository.getSkippedFirmwareIds()
        val all = firmwareDao.getSyncEnabledAll().filterNot { it.rommId in skipped }
        if (all.isEmpty()) return@withContext FirmwareDownloadSummary()

        Logger.info(TAG, "Redownloading all ${all.size} firmware files")
        var downloaded = 0
        val failed = mutableListOf<FirmwareDownloadFailure>()

        all.forEachIndexed { index, firmware ->
            onProgress?.invoke(index + 1, all.size, firmware.fileName, 0f, 0L, firmware.fileSizeBytes)
            val step: (BiosDownloadProgress) -> Unit = { p ->
                onProgress?.invoke(
                    index + 1, all.size, firmware.fileName, p.progress, p.bytesDownloaded, p.totalBytes
                )
            }
            when (val result = downloadFirmware(firmware.rommId, step)) {
                is BiosDownloadResult.Success -> downloaded++
                is BiosDownloadResult.Error -> failed += FirmwareDownloadFailure(
                    fileName = firmware.fileName,
                    platformSlug = firmware.platformSlug,
                    reason = result.message
                )
            }
        }

        Logger.info(TAG, "Redownloaded $downloaded of ${all.size} firmware files")
        FirmwareDownloadSummary(downloaded, failed)
    }

    private suspend fun cleanupDisabledPlatformBios() {
        val toClean = firmwareDao.getDownloadedForDisabledPlatforms()
        if (toClean.isEmpty()) return

        val platformSlugs = toClean.map { it.platformSlug }.distinct()
        Logger.info(TAG, "Cleaning up BIOS for disabled platforms: $platformSlugs")

        var cleaned = 0
        for (firmware in toClean) {
            firmware.localPath?.let { path ->
                val file = File(path)
                if (file.exists()) file.delete()
            }
            firmwareDao.updateLocalPath(firmware.id, null, null)
            cleaned++
        }

        val customFolders = biosFolders.customFolders()
        val heldByEnabledPlatforms = copiesHeldByEnabledPlatforms(customFolders)
        for (slug in platformSlugs) {
            cleanupDistributedCopies(slug, heldByEnabledPlatforms, customFolders)
            val platformDir = File(getInternalBiosDir(), FileNames.sanitize(slug))
            if (platformDir.exists()) platformDir.deleteRecursively()
        }

        Logger.info(TAG, "Cleaned up $cleaned firmware files for disabled platforms")
        attributionRepository.markDirty(StorageCategory.BIOS)
    }

    /**
     * Removes a distributed copy only when the file on disk is the one Argosy put there.
     *
     * The destination is a directory the user manages and shares with the emulator, so a name
     * collision with their own BIOS is ordinary rather than exceptional. Size is compared first
     * because a mismatch is the common case and hashing every candidate would read hundreds of
     * megabytes to learn nothing; the hash decides only once the size already agrees.
     */
    internal fun deleteDistributedCopy(target: File, firmware: FirmwareEntity) {
        if (!target.exists() || !target.isFile) return
        if (firmware.fileSizeBytes > 0 && target.length() != firmware.fileSizeBytes) return

        val expected = firmware.md5Hash
        if (expected != null && !calculateMd5(target).equals(expected, ignoreCase = true)) return

        target.delete()
    }

    private fun distributionDirs(config: BiosPathConfig, customFolders: Map<String, String>): List<File> =
        if (config.emulatorId == EmulatorRegistry.BUILTIN_PACKAGE) {
            listOf(getLibretroSystemDir())
        } else {
            biosFolders.resolve(config.emulatorId, customFolders)?.paths.orEmpty().map { File(it) }
        }

    private fun distributedCopyCandidates(
        dir: File,
        config: BiosPathConfig,
        firmware: FirmwareEntity,
        canonicalSlug: String
    ): List<File> = listOfNotNull(
        File(dir, FileNames.sanitize(firmware.fileName)),
        File(dir, FileNames.sanitizeRelativePath(config.targetNameFor(firmware.fileName))),
        BiosPathRegistry.getNestedBiosPath(firmware.fileName)?.let { File(dir, it) },
        BiosPathRegistry.getBuiltinPlatformBiosPath(canonicalSlug, firmware.fileName)
            ?.takeIf { config.emulatorId == EmulatorRegistry.BUILTIN_PACKAGE }
            ?.let { File(dir, FileNames.sanitizeRelativePath(it)) },
        BiosPathRegistry.getRetroArchBiosName(firmware.md5Hash)?.let { File(dir, it) }
    )

    private suspend fun copiesHeldByEnabledPlatforms(customFolders: Map<String, String>): Set<File> =
        firmwareDao.getSyncEnabledAll()
            .filter { it.localPath != null }
            .flatMapTo(mutableSetOf()) { firmware ->
                val canonicalSlug = PlatformDefinitions.getCanonicalSlug(firmware.platformSlug)
                BiosPathRegistry.getUnpromptedEmulatorsForPlatform(canonicalSlug).flatMap { config ->
                    distributionDirs(config, customFolders).flatMap { dir ->
                        distributedCopyCandidates(dir, config, firmware, canonicalSlug)
                    }
                }
            }

    private suspend fun cleanupDistributedCopies(
        platformSlug: String,
        heldByEnabledPlatforms: Set<File>,
        customFolders: Map<String, String>
    ) {
        val firmwareFiles = firmwareDao.getByPlatformSlug(platformSlug)
        val canonicalSlug = PlatformDefinitions.getCanonicalSlug(platformSlug)
        val emulators = BiosPathRegistry.getUnpromptedEmulatorsForPlatform(canonicalSlug)

        for (config in emulators) {
            for (dir in distributionDirs(config, customFolders)) {
                if (!dir.exists()) continue
                for (firmware in firmwareFiles) {
                    try {
                        distributedCopyCandidates(dir, config, firmware, canonicalSlug)
                            .filterNot { it in heldByEnabledPlatforms }
                            .forEach { deleteDistributedCopy(it, firmware) }
                    } catch (e: Exception) {
                        Logger.debug(TAG, "Could not clean distributed BIOS ${firmware.fileName} from $dir: ${e.message}")
                    }
                }
            }
        }
    }

    suspend fun distributeBiosToEmulator(
        platformSlug: String,
        emulatorId: String
    ): Int = withContext(Dispatchers.IO) {
        copyFirmwareToEmulator(
            platformSlug,
            emulatorId,
            firmwareDao.getDownloadedForPlatformFamily(platformSlug),
            biosFolders.customFolders()
        ).copied
    }

    private suspend fun distributeOwnFirmware(
        platformSlug: String,
        emulatorId: String,
        customFolders: Map<String, String>
    ): FirmwareCopy =
        copyFirmwareToEmulator(
            platformSlug,
            emulatorId,
            firmwareDao.getByPlatformSlug(platformSlug).filter { it.localPath != null },
            customFolders
        )

    private data class FirmwareCopy(val copied: Int, val failure: DistributeFailure? = null)

    private fun copyFirmwareToEmulator(
        platformSlug: String,
        emulatorId: String,
        downloaded: List<FirmwareEntity>,
        customFolders: Map<String, String>,
        forLaunch: Boolean = false
    ): FirmwareCopy {
        val config = BiosPathRegistry.getEmulatorBiosPaths(emulatorId) ?: return FirmwareCopy(0)
        val canonicalSlug = PlatformDefinitions.getCanonicalSlug(platformSlug)
        if (!config.supports(canonicalSlug)) return FirmwareCopy(0)
        if (downloaded.isEmpty()) {
            Logger.debug(TAG, "No downloaded BIOS for $platformSlug to copy to $emulatorId")
            return FirmwareCopy(0)
        }

        val isBuiltin = emulatorId == EmulatorRegistry.BUILTIN_PACKAGE
        val requiresExactFilenames = emulatorId.startsWith("retroarch") ||
            emulatorId == "melonds" ||
            isBuiltin

        val targetPaths = if (isBuiltin) {
            listOf(getLibretroSystemDir().absolutePath)
        } else {
            biosFolders.resolve(emulatorId, customFolders)?.paths.orEmpty()
        }

        var copiedCount = 0
        var presentCount = 0
        var folderFailure: DistributeFailure? = null
        for (targetPath in targetPaths) {
            val restricted = fal.isRestrictedPath(targetPath)
            val targetDir = File(targetPath)
            val unreachable = if (restricted) biosFolders.reach(targetPath).failure else null
            if (unreachable != null) {
                Logger.info(TAG, "BIOS folder unreachable | emulator=$emulatorId, path=$targetPath, failure=$unreachable")
                if (folderFailure == null) folderFailure = unreachable
                continue
            }
            if (forLaunch) {
                val parent = targetPath.trimEnd('/').substringBeforeLast('/')
                val parentPresent = if (restricted) fal.isDirectory(parent) else File(parent).isDirectory
                if (!parentPresent) {
                    Logger.debug(TAG, "Launch BIOS check: skipping $targetPath, $parent is absent")
                    continue
                }
            }
            if (restricted) {
                if (!fal.isDirectory(targetPath) && !fal.mkdirs(targetPath)) continue
                fal.prepareFolderAccess(targetPath)
            } else {
                if (!targetDir.exists() && !targetDir.mkdirs()) continue
                if (!targetDir.canWrite()) continue
            }

            for (firmware in downloaded) {
                val sourceFile = File(firmware.localPath!!)
                if (!sourceFile.exists()) continue
                if (firmware.fileName.startsWith(".")) continue

                val targetFileName = if (requiresExactFilenames) {
                    BiosPathRegistry.exactSystemFileName(
                        fileName = firmware.fileName,
                        builtinPlatformSlug = canonicalSlug.takeIf { isBuiltin }
                    ) { firmware.md5Hash ?: calculateMd5(sourceFile) }
                } else {
                    config.targetNameFor(firmware.fileName)
                }

                val relativeTarget = FileNames.sanitizeRelativePath(targetFileName)
                if (relativeTarget.isEmpty()) {
                    Logger.debug(TAG, "Skipped ${firmware.fileName}: target name $targetFileName folds to nothing")
                    continue
                }
                val targetFile = File(targetDir, relativeTarget)
                if (forLaunch) {
                    val present = if (restricted) fal.exists(targetFile.path) else targetFile.exists()
                    if (present) {
                        presentCount++
                        continue
                    }
                }
                try {
                    if (restricted) {
                        val write = copyThroughFileAccess(sourceFile, targetFile.path) {
                            firmware.md5Hash ?: calculateMd5(sourceFile)
                        }
                        if (write == FirmwareWrite.FAILED) {
                            Logger.error(TAG, "Failed to copy ${firmware.fileName} into $targetPath")
                            continue
                        }
                        Logger.debug(TAG, "Copied ${firmware.fileName} -> $targetFileName to $targetPath")
                    } else {
                        targetFile.parentFile?.mkdirs()
                        if (placeFirmwareCopy(sourceFile, targetFile)) {
                            Logger.debug(TAG, "Copied ${firmware.fileName} -> $targetFileName to $targetPath")
                        }
                    }
                    copiedCount++
                } catch (e: Exception) {
                    Logger.error(TAG, "Failed to copy ${firmware.fileName}: ${e.message}")
                }
            }

            if (restricted && copiedCount > 0 && !fal.commitSaveAccess(targetPath)) {
                Logger.error(TAG, "BIOS copies did not reach $targetPath")
                copiedCount = 0
            }
            if (restricted && (copiedCount > 0 || presentCount > 0)) biosFolders.adoptAppOwnership(targetPath)
            if (copiedCount > 0 || presentCount > 0) break
        }

        return FirmwareCopy(copiedCount, folderFailure.takeIf { copiedCount == 0 && presentCount == 0 })
    }

    private val BiosFolderReach.failure: DistributeFailure?
        get() = when (this) {
            BiosFolderReach.OPEN_APP_ONCE -> DistributeFailure.OPEN_EMULATOR_ONCE
            BiosFolderReach.ROOT_NEEDED -> DistributeFailure.FOLDER_NEEDS_ROOT
            BiosFolderReach.READY, BiosFolderReach.CREATABLE, BiosFolderReach.UNCHECKED -> null
        }

    /**
     * Places [platformSlug]'s downloaded BIOS missing from [emulatorId]'s BIOS folder before a launch
     * and returns how many files landed. A file already at a target name is kept whatever it holds,
     * and no folder is made unless the folder above it exists. Switch firmware is never placed here.
     */
    suspend fun placeMissingBiosForLaunch(
        platformSlug: String,
        emulatorId: String
    ): Int = withContext(Dispatchers.IO) {
        val canonical = PlatformDefinitions.getCanonicalSlug(platformSlug)
        if (canonical == SWITCH_SLUG || canonical == com.nendo.argosy.data.emulator.BananaNative.PLATFORM_SLUG) return@withContext 0
        if (emulatorId == EmulatorRegistry.BUILTIN_PACKAGE || emulatorId == EmulatorRegistry.BUILTIN_ID) return@withContext 0
        val placed = copyFirmwareToEmulator(
            platformSlug,
            emulatorId,
            firmwareDao.getDownloadedForPlatformFamily(platformSlug),
            biosFolders.customFolders(),
            forLaunch = true
        )
        Logger.info(TAG, "Launch BIOS check | emulator=$emulatorId, platform=$platformSlug, placed=${placed.copied}, failure=${placed.failure}")
        placed.copied
    }

    private enum class FirmwareWrite { WRITTEN, ALREADY_CURRENT, FAILED }

    private fun copyThroughFileAccess(source: File, target: String, sourceMd5: () -> String): FirmwareWrite {
        if (fal.exists(target) && fal.length(target) == source.length()) {
            val held = fal.readBytes(target)
            if (held != null && md5Of(held).equals(sourceMd5(), ignoreCase = true)) return FirmwareWrite.ALREADY_CURRENT
        }
        val parent = target.substringBeforeLast('/')
        if (!fal.isDirectory(parent) && !fal.mkdirs(parent)) return FirmwareWrite.FAILED
        val out = fal.getOutputStream(target) ?: return FirmwareWrite.FAILED
        out.use { sink -> source.inputStream().use { it.copyTo(sink) } }
        return FirmwareWrite.WRITTEN
    }

    data class FirmwareInstallResult(val copied: Int, val failure: DistributeFailure?)

    /**
     * Copies [platformSlug]'s downloaded BIOS to the one emulator [emulatorId] the platform launches
     * with, as the platform's Install to Emulator does. [emulatorId] may name the built-in emulator
     * by [EmulatorRegistry.BUILTIN_ID] or by its package. A failure is set only when nothing landed.
     */
    suspend fun installBiosForPlatform(platformSlug: String, emulatorId: String): FirmwareInstallResult =
        withContext(Dispatchers.IO) {
            val result = distributeOwnFirmware(platformSlug, biosConfigId(emulatorId), biosFolders.customFolders())
            FirmwareInstallResult(
                copied = result.copied,
                failure = result.failure ?: DistributeFailure.INSTALL_FAILED.takeIf { result.copied == 0 }
            )
        }

    private suspend fun distributionTargets(platformSlug: String, builtinEnabled: Boolean): List<String> {
        val unprompted = BiosPathRegistry.getUnpromptedEmulatorsForPlatform(platformSlug)
            .map { it.emulatorId }
            .filter { builtinEnabled || it != EmulatorRegistry.BUILTIN_PACKAGE }
        return (unprompted + listOfNotNull(launchEmulatorBiosId(platformSlug))).distinct()
    }

    private suspend fun launchEmulatorBiosId(platformSlug: String): String? {
        val platform = platformDao.getBySlug(platformSlug) ?: return null
        return launchEmulatorForBios(platform.id, platformSlug)?.emulatorId?.let(::biosConfigId)
    }

    private fun biosConfigId(emulatorId: String): String =
        if (emulatorId == EmulatorRegistry.BUILTIN_ID) EmulatorRegistry.BUILTIN_PACKAGE else emulatorId

    data class LaunchEmulatorBios(val emulatorId: String, val displayName: String)

    /**
     * The emulator a game of the platform launches with when the game sets none of its own, as
     * [EmulatorResolver.resolveEmulatorForPlatform] resolves it, under its canonical id. Null for no
     * emulator and for an app Argosy does not know.
     */
    suspend fun launchEmulatorForBios(platformId: Long, platformSlug: String): LaunchEmulatorBios? {
        val def = emulatorResolver.resolveEmulatorForPlatform(platformId, platformSlug) ?: return null
        if (EmulatorRegistry.isAdHoc(def)) return null
        return LaunchEmulatorBios(emulatorResolver.canonicalEmulatorId(def), def.displayName)
    }

    suspend fun customBiosFolders(): Map<String, String> = biosFolders.customFolders()

    suspend fun effectiveBiosFolder(emulatorId: String, customFolders: Map<String, String>): EffectiveBiosFolder? =
        withContext(Dispatchers.IO) { biosFolders.resolve(emulatorId, customFolders) }

    /**
     * Whether the player may choose [emulatorId]'s BIOS folder for [platformSlug]: the emulator has
     * BIOS folders Install to Emulator writes to for that platform. False for the built-in emulator
     * and for Switch platforms, whose firmware installs never read this folder.
     */
    fun hasChoosableBiosFolder(emulatorId: String, platformSlug: String): Boolean {
        if (emulatorId == EmulatorRegistry.BUILTIN_ID || emulatorId == EmulatorRegistry.BUILTIN_PACKAGE) return false
        val canonical = PlatformDefinitions.getCanonicalSlug(platformSlug)
        if (canonical == SWITCH_SLUG || canonical == com.nendo.argosy.data.emulator.BananaNative.PLATFORM_SLUG) return false
        return BiosPathRegistry.getEmulatorBiosPaths(emulatorId)?.supports(canonical) == true
    }

    /**
     * Stores [path] as [emulatorId]'s BIOS folder, or clears it when [path] is null or blank, and
     * removes the copies Argosy placed in the folder it used before when no emulator reads that
     * folder any more. Returns the folder now in effect.
     */
    suspend fun setEmulatorBiosFolder(emulatorId: String, path: String?): EffectiveBiosFolder? =
        withContext(Dispatchers.IO) {
            val config = BiosPathRegistry.getEmulatorBiosPaths(emulatorId) ?: return@withContext null
            val before = biosFolders.customFolders()
            val chosen = path?.trim()?.trimEnd('/')?.takeIf { it.isNotEmpty() }
            val after = if (chosen == null) before - emulatorId else before + (emulatorId to chosen)
            if (after != before) {
                val previousCustom = before[emulatorId]?.let { listOf(File(it)) }.orEmpty()
                biosFolders.setCustomFolder(emulatorId, chosen)
                removeCopiesLeftBehind(config, previousCustom, after)
            }
            biosFolders.resolve(emulatorId, after)
        }

    private suspend fun removeCopiesLeftBehind(
        config: BiosPathConfig,
        previousDirs: List<File>,
        customFolders: Map<String, String>
    ) {
        val configs = BiosPathRegistry.getAllBiosConfigs().values
        val stillRead = configs.flatMapTo(mutableSetOf()) { distributionDirs(it, customFolders) } +
            configs.flatMap { distributionDirs(it, emptyMap()) }
        val abandoned = previousDirs.filter { it !in stillRead && it.isDirectory }
        if (abandoned.isEmpty()) return
        val firmware = firmwareDao.getAllDownloaded()
        for (dir in abandoned) {
            for (entry in firmware) {
                val canonicalSlug = PlatformDefinitions.getCanonicalSlug(entry.platformSlug)
                if (!config.supports(canonicalSlug)) continue
                try {
                    distributedCopyCandidates(dir, config, entry, canonicalSlug).forEach { deleteDistributedCopy(it, entry) }
                } catch (e: Exception) {
                    Logger.debug(TAG, "Could not remove ${entry.fileName} from the previous BIOS folder $dir: ${e.message}")
                }
            }
        }
        Logger.info(TAG, "Removed Argosy's BIOS copies from the folder ${config.emulatorId} no longer reads | dirs=$abandoned")
    }

    enum class DistributeFailure {
        FILES_MISSING, KEYS_MISMATCH, EMULATOR_MISSING, INSTALL_FAILED,
        PICK_FIRMWARE_IN_EMULATOR, PICK_KEYS_AND_FIRMWARE_IN_EMULATOR,
        OPEN_EMULATOR_ONCE, FOLDER_NEEDS_ROOT
    }

    data class DetailedDistributeResult(
        val emulatorId: String,
        val platformResults: Map<String, Int>,
        val failedPlatforms: Map<String, DistributeFailure> = emptyMap()
    )

    suspend fun distributeAllBiosToEmulatorsDetailed(): List<DetailedDistributeResult> = withContext(Dispatchers.IO) {
        coroutineScope {
            val results = mutableMapOf<String, MutableMap<String, Int>>()
            val platformSlugs = firmwareDao.getPlatformSlugsWithDownloadedFirmware()

            val switchReady = isSwitchFirmwareReady()
            val switchJob = if (switchReady && isEdenInstalled()) {
                async { installSwitchFirmware() }
            } else null
            val peanutsJob = if (switchReady) {
                switchProdKeysPath()?.let { keys -> async { peanutsBios.install(keys) } }
            } else null

            val builtinEnabled = builtinEmulatorPreferencesRepository.isBuiltinLibretroEnabled().first()
            val customFolders = biosFolders.customFolders()
            val failures = mutableMapOf<String, MutableMap<String, DistributeFailure>>()
            val regularSlugs = platformSlugs.filter { it != "switch" }
            for (slug in regularSlugs) {
                for (emulatorId in distributionTargets(slug, builtinEnabled)) {
                    val copy = distributeOwnFirmware(slug, emulatorId, customFolders)
                    if (copy.copied > 0) {
                        val emulatorResults = results.getOrPut(emulatorId) { mutableMapOf() }
                        emulatorResults[slug] = copy.copied
                    }
                    copy.failure?.let { failures.getOrPut(emulatorId) { mutableMapOf() }[slug] = it }
                }
            }

            switchJob?.await()?.let { result ->
                val failure = switchDistributeFailure(result)
                if (failure == null) {
                    results.getOrPut(EDEN_EMULATOR_ID) { mutableMapOf() }[SWITCH_SLUG] = SWITCH_INSTALLED_FILES
                } else {
                    Logger.warn(TAG, "Switch firmware distribution to Eden did not complete | result=$result")
                    failures.getOrPut(EDEN_EMULATOR_ID) { mutableMapOf() }[SWITCH_SLUG] = failure
                }
            }
            when (val peanuts = peanutsJob?.await()) {
                null, PeanutsBiosResult.NOT_INSTALLED -> Unit
                PeanutsBiosResult.READY ->
                    results.getOrPut(PeanutsNative.EMULATOR_ID) { mutableMapOf() }[SWITCH_SLUG] = PEANUTS_INSTALLED_FILES
                else -> failures.getOrPut(PeanutsNative.EMULATOR_ID) { mutableMapOf() }[SWITCH_SLUG] = peanutsFailure(peanuts)
            }

            (results.keys + failures.keys).map { emulatorId ->
                DetailedDistributeResult(
                    emulatorId = emulatorId,
                    platformResults = results[emulatorId].orEmpty(),
                    failedPlatforms = failures[emulatorId].orEmpty()
                )
            }
        }
    }

    private fun peanutsFailure(result: PeanutsBiosResult): DistributeFailure = when (result) {
        PeanutsBiosResult.PICK_FIRMWARE -> DistributeFailure.PICK_FIRMWARE_IN_EMULATOR
        PeanutsBiosResult.PICK_KEYS_AND_FIRMWARE -> DistributeFailure.PICK_KEYS_AND_FIRMWARE_IN_EMULATOR
        else -> DistributeFailure.INSTALL_FAILED
    }

    private suspend fun switchProdKeysPath(): String? =
        SwitchFirmwareFiles.prodKeys(firmwareDao.getByPlatformSlug(SWITCH_SLUG))?.localPath

    private fun switchDistributeFailure(result: SwitchInstallResult): DistributeFailure? = when (result) {
        SwitchInstallResult.Success -> null
        SwitchInstallResult.MissingFiles -> DistributeFailure.FILES_MISSING
        SwitchInstallResult.EdenNotInstalled -> DistributeFailure.EMULATOR_MISSING
        is SwitchInstallResult.ValidationFailed -> DistributeFailure.KEYS_MISMATCH
        is SwitchInstallResult.Error -> DistributeFailure.INSTALL_FAILED
    }

    suspend fun getStatusByPlatform(): List<BiosPlatformStatus> = withContext(Dispatchers.IO) {
        val skipped = storagePreferencesRepository.getSkippedFirmwareIds()
        val allFirmware = firmwareDao.observeAll().first().filterNot { it.rommId in skipped }
        val grouped = allFirmware.groupBy { it.platformSlug }

        grouped.map { (slug, files) ->
            val downloaded = files.count { it.localPath != null }
            val platform = platformDao.getBySlug(slug)
            BiosPlatformStatus(
                platformSlug = slug,
                platformName = platform?.name ?: slug,
                totalFiles = files.size,
                downloadedFiles = downloaded,
                missingFiles = files.size - downloaded
            )
        }.sortedBy { it.platformName }
    }

    fun observeFirmware(): Flow<List<FirmwareEntity>> = firmwareDao.observeAll()

    fun observeFirmwareByPlatform(platformSlug: String): Flow<List<FirmwareEntity>> =
        firmwareDao.observeByPlatformSlug(platformSlug)

    suspend fun verifyBiosFiles(): Int = withContext(Dispatchers.IO) {
        val downloaded = firmwareDao.getDownloaded()
        var verifiedCount = 0

        for (firmware in downloaded) {
            val file = File(firmware.localPath!!)
            if (!file.exists()) {
                firmwareDao.updateLocalPath(firmware.id, null, null)
                continue
            }

            if (firmware.md5Hash != null) {
                val actualMd5 = calculateMd5(file)
                if (!actualMd5.equals(firmware.md5Hash, ignoreCase = true)) {
                    Logger.warn(TAG, "MD5 mismatch for ${firmware.fileName}")
                    file.delete()
                    firmwareDao.updateLocalPath(firmware.id, null, null)
                    continue
                }
            }

            firmwareDao.updateVerifiedAt(firmware.id, Instant.now())
            verifiedCount++
        }

        verifiedCount
    }

    suspend fun migrateToCustomPath(newPath: String?): Boolean = withContext(Dispatchers.IO) {
        val oldPath = storagePreferencesRepository.preferences.first().customBiosPath
        val internalDir = getInternalBiosDir()

        val oldBiosDir = if (oldPath != null) resolveBiosDir(oldPath) else null
        val sourceDir = oldBiosDir ?: internalDir

        if (newPath != null) {
            val newDir = resolveBiosDir(newPath)
            if (!newDir.exists() && !newDir.mkdirs()) {
                Logger.error(TAG, "Failed to create new BIOS directory: $newPath")
                return@withContext false
            }

            try {
                if (sourceDir.exists()) {
                    sourceDir.walkTopDown().filter { it.isFile }.forEach { file ->
                        val relativePath = file.relativeTo(sourceDir)
                        val targetFile = File(newDir, relativePath.path)
                        targetFile.parentFile?.mkdirs()
                        if (!file.renameTo(targetFile)) {
                            file.copyTo(targetFile, overwrite = true)
                        }
                    }
                    Logger.info(TAG, "Copied BIOS files from ${sourceDir.absolutePath} to ${newDir.absolutePath}")
                }

                val allFirmware = firmwareDao.getDownloaded()
                allFirmware.forEach { firmware ->
                    val oldLocalPath = firmware.localPath ?: return@forEach
                    val oldFile = File(oldLocalPath)
                    val relativePath = try {
                        oldFile.relativeTo(sourceDir)
                    } catch (e: IllegalArgumentException) {
                        return@forEach
                    }
                    val newLocalPath = File(newDir, relativePath.path).absolutePath
                    firmwareDao.updateLocalPath(firmware.id, newLocalPath, firmware.downloadedAt)
                }
                Logger.info(TAG, "Updated firmware database paths")
            } catch (e: Exception) {
                Logger.error(TAG, "Failed to copy BIOS files: ${e.message}", e)
                return@withContext false
            }
        } else {
            try {
                if (sourceDir.exists() && sourceDir != internalDir) {
                    sourceDir.walkTopDown().filter { it.isFile }.forEach { file ->
                        val relativePath = file.relativeTo(sourceDir)
                        val targetFile = File(internalDir, relativePath.path)
                        targetFile.parentFile?.mkdirs()
                        file.copyTo(targetFile, overwrite = true)
                    }
                    Logger.info(TAG, "Copied BIOS files back to internal directory")
                }

                val allFirmware = firmwareDao.getDownloaded()
                allFirmware.forEach { firmware ->
                    val oldLocalPath = firmware.localPath ?: return@forEach
                    val oldFile = File(oldLocalPath)
                    val relativePath = try {
                        oldFile.relativeTo(sourceDir)
                    } catch (e: IllegalArgumentException) {
                        return@forEach
                    }
                    val newLocalPath = File(internalDir, relativePath.path).absolutePath
                    firmwareDao.updateLocalPath(firmware.id, newLocalPath, firmware.downloadedAt)
                }
                Logger.info(TAG, "Updated firmware database paths to internal")
            } catch (e: Exception) {
                Logger.error(TAG, "Failed to migrate back to internal: ${e.message}", e)
                return@withContext false
            }
        }

        if (oldBiosDir != null && oldBiosDir.absolutePath != (if (newPath != null) resolveBiosDir(newPath).absolutePath else null)) {
            try {
                if (oldBiosDir.exists()) {
                    oldBiosDir.deleteRecursively()
                    Logger.info(TAG, "Deleted old BIOS directory: ${oldBiosDir.absolutePath}")
                }
            } catch (e: Exception) {
                Logger.warn(TAG, "Failed to delete old BIOS directory: ${e.message}")
            }
        }

        storagePreferencesRepository.setCustomBiosPath(newPath)
        attributionRepository.markDirty(StorageCategory.BIOS)
        true
    }

    sealed class SwitchInstallResult {
        data object Success : SwitchInstallResult()
        data class ValidationFailed(val message: String) : SwitchInstallResult()
        data class Error(val message: String) : SwitchInstallResult()
        data object EdenNotInstalled : SwitchInstallResult()
        data object MissingFiles : SwitchInstallResult()
    }

    fun findInstalledEdenPackage(): String? {
        val pm = context.packageManager
        return BiosPathRegistry.EDEN_PACKAGES.firstOrNull { pkg ->
            try {
                pm.getPackageInfo(pkg, 0)
                true
            } catch (e: Exception) {
                false
            }
        }
    }

    fun isEdenInstalled(): Boolean = findInstalledEdenPackage() != null

    suspend fun installSwitchFirmware(
        onProgress: ((current: Int, total: Int, fileName: String) -> Unit)? = null
    ): SwitchInstallResult = withContext(Dispatchers.IO) {
        val edenPackage = findInstalledEdenPackage()
        if (edenPackage == null) {
            Logger.info(TAG, "Switch firmware install skipped: Eden not installed")
            return@withContext SwitchInstallResult.EdenNotInstalled
        }
        val edenBasePath = BiosPathRegistry.getEdenDataPath(edenPackage)

        val switchFirmware = firmwareDao.getByPlatformSlug(SWITCH_SLUG)
        val prodKeysPath = SwitchFirmwareFiles.prodKeys(switchFirmware)?.localPath
        val source = SwitchFirmwareFiles.firmwareSource(switchFirmware)

        if (prodKeysPath == null || source == null) {
            Logger.warn(TAG, "Switch firmware install: missing required files | prodKeys=$prodKeysPath, firmware=$source")
            return@withContext SwitchInstallResult.MissingFiles
        }

        Logger.info(TAG, "Installing Switch firmware | prodKeys=$prodKeysPath, firmware=${firmwareLabel(source)}, eden=$edenBasePath")

        try {
            val isValid = when (source) {
                is SwitchFirmwareSource.Archive -> FileInputStream(source.path).use { firmwareStream ->
                    switchKeyManager.validateKeysForFirmware(prodKeysPath, firmwareStream)
                }
                is SwitchFirmwareSource.LooseNcas ->
                    switchKeyManager.validateKeysForNcaFiles(prodKeysPath, source.paths.map(::File))
            }
            if (!isValid) {
                Logger.warn(TAG, "Switch firmware validation failed: keys incompatible with firmware")
                return@withContext SwitchInstallResult.ValidationFailed("prod.keys incompatible with firmware")
            }

            val edenDirs = listOf(
                "amiibo", "cache", "config", "crash_dumps", "dump",
                "keys", "load", "log", "play_time", "screenshots",
                "sdmc", "shader", "tas", "icons"
            )
            edenDirs.forEach { dir -> requireEdenDir("$edenBasePath/$dir") }

            val keysDir = "$edenBasePath/keys"
            val targetProdKeys = "$keysDir/prod.keys"
            val prodKeys = File(prodKeysPath).readBytes()
            if (fal.readBytes(targetProdKeys)?.contentEquals(prodKeys) == true) {
                Logger.debug(TAG, "Eden already holds these prod.keys | path=$targetProdKeys")
            } else {
                if (!fal.writeBytes(targetProdKeys, prodKeys)) {
                    throw java.io.IOException("Cannot write $targetProdKeys")
                }
                requireCommitted(keysDir)
                Logger.info(TAG, "Copied prod.keys to $targetProdKeys")
            }

            val internalProdKeys = File(context.filesDir, "$BIOS_INTERNAL_DIR/$SWITCH_SLUG/prod.keys")
            if (internalProdKeys.canonicalFile != File(prodKeysPath).canonicalFile) {
                internalProdKeys.parentFile?.mkdirs()
                File(prodKeysPath).copyTo(internalProdKeys, overwrite = true)
                Logger.info(TAG, "Copied prod.keys to internal fallback | path=${internalProdKeys.absolutePath}")
            }

            val registeredDir = "$edenBasePath/nand/system/Contents/registered"
            val firmwareNcas = when (source) {
                is SwitchFirmwareSource.Archive -> ZipFile(source.path).use { zip ->
                    zip.entries().asSequence()
                        .filter { it.name.endsWith(".nca", ignoreCase = true) }
                        .associate { File(it.name).name to it.size }
                }
                is SwitchFirmwareSource.LooseNcas -> source.paths.map(::File).associate { it.name to it.length() }
            }

            if (firmwareAlreadyInstalled(registeredDir, firmwareNcas)) {
                Logger.info(TAG, "Eden already holds this firmware, skipping extraction | files=${firmwareNcas.size}")
                createDefaultEdenProfile(edenBasePath)
                return@withContext SwitchInstallResult.Success
            }

            if (fal.exists(registeredDir) && !fal.deleteRecursively(registeredDir)) {
                throw java.io.IOException("Cannot clear the firmware Eden already holds | path=$registeredDir")
            }
            requireEdenDir(registeredDir)

            val totalFiles = firmwareNcas.size
            var extractedCount = 0
            val writeNca = { ncaFileName: String, input: java.io.InputStream ->
                onProgress?.invoke(extractedCount + 1, totalFiles, ncaFileName)
                val outPath = "$registeredDir/$ncaFileName"
                val out = fal.getOutputStream(outPath)
                    ?: throw java.io.IOException("Cannot write $outPath")
                out.use { input.copyTo(it) }
                extractedCount++
            }

            when (source) {
                is SwitchFirmwareSource.Archive -> ZipInputStream(FileInputStream(source.path)).use { zip ->
                    var entry = zip.nextEntry
                    while (entry != null) {
                        if (entry.name.endsWith(".nca", ignoreCase = true)) writeNca(File(entry.name).name, zip)
                        entry = zip.nextEntry
                    }
                }
                is SwitchFirmwareSource.LooseNcas -> source.paths.map(::File).forEach { nca ->
                    nca.inputStream().use { writeNca(nca.name, it) }
                }
            }

            requireCommitted(registeredDir)
            Logger.info(TAG, "Extracted $extractedCount NCA files to $registeredDir")

            createDefaultEdenProfile(edenBasePath)

            SwitchInstallResult.Success
        } catch (e: Exception) {
            Logger.error(TAG, "Switch firmware install failed", e)
            SwitchInstallResult.Error(e.message ?: "Installation failed")
        }
    }

    private fun requireEdenDir(path: String) {
        if (!fal.mkdirs(path) && !fal.isDirectory(path)) {
            throw java.io.IOException("Cannot create $path")
        }
    }

    private fun requireCommitted(vararg paths: String) {
        if (!fal.commitSaveAccess(*paths)) {
            throw java.io.IOException("Cannot copy into Eden's folder | paths=${paths.joinToString()}")
        }
    }

    private fun firmwareAlreadyInstalled(registeredDir: String, firmwareNcas: Map<String, Long>): Boolean {
        if (firmwareNcas.isEmpty()) return false
        val installed = fal.fileSizes(registeredDir) ?: return false
        return installed == firmwareNcas
    }

    private fun createDefaultEdenProfile(edenBasePath: String) {
        val profileDir = "$edenBasePath/nand/system/save/8000000000000010/su/avators"
        val profileFile = "$profileDir/profiles.dat"

        if (fal.exists(profileFile)) {
            Logger.debug(TAG, "Eden profile already exists, skipping creation")
            return
        }

        requireEdenDir(profileDir)

        val uuid = UUID.randomUUID()
        val uuidBytes = ByteBuffer.allocate(16).order(ByteOrder.LITTLE_ENDIAN)
            .putLong(uuid.leastSignificantBits)
            .putLong(uuid.mostSignificantBits)
            .array()

        val timestamp = System.currentTimeMillis() / 1000
        val timestampBytes = ByteBuffer.allocate(8).order(ByteOrder.LITTLE_ENDIAN)
            .putLong(timestamp)
            .array()

        val username = "Argosy".toByteArray(Charsets.UTF_8)
        val usernameBytes = ByteArray(EdenProfileLayout.USERNAME_BYTES)
        System.arraycopy(username, 0, usernameBytes, 0, minOf(username.size, EdenProfileLayout.USERNAME_BYTES - 1))

        val profileData = ByteArray(EdenProfileLayout.FILE_BYTES)
        System.arraycopy(uuidBytes, 0, profileData, EdenProfileLayout.USER0_UUID, EdenProfileLayout.UUID_BYTES)
        System.arraycopy(uuidBytes, 0, profileData, EdenProfileLayout.USER0_UUID_COPY, EdenProfileLayout.UUID_BYTES)
        System.arraycopy(timestampBytes, 0, profileData, EdenProfileLayout.USER0_TIMESTAMP_LE, EdenProfileLayout.TIMESTAMP_BYTES)
        System.arraycopy(usernameBytes, 0, profileData, EdenProfileLayout.USER0_USERNAME_UTF8, EdenProfileLayout.USERNAME_BYTES)

        if (!fal.writeBytes(profileFile, profileData)) {
            throw java.io.IOException("Cannot write $profileFile")
        }

        val folderName = String.format("%016X%016X", uuid.mostSignificantBits, uuid.leastSignificantBits)
        Logger.info(TAG, "Created default Eden profile | uuid=$folderName, path=$profileFile")

        val userSaveDir = "$edenBasePath/nand/user/save/0000000000000000/$folderName"
        requireEdenDir(userSaveDir)
        requireCommitted(profileDir, userSaveDir)
        Logger.info(TAG, "Created Eden user save directory | path=$userSaveDir")
    }

    suspend fun isSwitchFirmwareReady(): Boolean = withContext(Dispatchers.IO) {
        val switchFirmware = firmwareDao.getByPlatformSlug(SWITCH_SLUG)
        SwitchFirmwareFiles.prodKeys(switchFirmware) != null &&
            SwitchFirmwareFiles.firmwareSource(switchFirmware) != null
    }

    private fun firmwareLabel(source: SwitchFirmwareSource): String = when (source) {
        is SwitchFirmwareSource.Archive -> source.path
        is SwitchFirmwareSource.LooseNcas -> "${source.paths.size} loose NCA files"
    }

    internal fun calculateMd5(file: File): String {
        val md = MessageDigest.getInstance("MD5")
        file.inputStream().use { input ->
            val buffer = ByteArray(8192)
            var bytesRead: Int
            while (input.read(buffer).also { bytesRead = it } != -1) {
                md.update(buffer, 0, bytesRead)
            }
        }
        return md.digest().joinToString("") { "%02x".format(it) }
    }

    private fun md5Of(bytes: ByteArray): String =
        MessageDigest.getInstance("MD5").digest(bytes).joinToString("") { "%02x".format(it) }
}

internal fun placeFirmwareCopy(source: File, target: File): Boolean {
    val current = target.isFile &&
        target.length() == source.length() &&
        target.lastModified() == source.lastModified()
    if (current) return false
    source.copyTo(target, overwrite = true)
    target.setLastModified(source.lastModified())
    return true
}

private object EdenProfileLayout {
    const val FILE_BYTES = 0x650
    const val USER0_UUID = 0x10
    const val USER0_UUID_COPY = 0x20
    const val USER0_TIMESTAMP_LE = 0x30
    const val USER0_USERNAME_UTF8 = 0x38
    const val UUID_BYTES = 16
    const val TIMESTAMP_BYTES = 8
    const val USERNAME_BYTES = 32
}
