package com.nendo.argosy.data.download

import android.content.Context
import android.os.Build
import android.os.StatFs
import android.os.storage.StorageManager
import com.nendo.argosy.data.storage.StoragePathUtils
import com.nendo.argosy.util.AppPaths
import com.nendo.argosy.util.Logger
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.util.Properties
import javax.inject.Inject
import javax.inject.Singleton

private const val TAG = "RomStagingManager"
private const val MANIFEST_NAME = "staging.manifest"
private const val ARCHIVE_SUBDIR = "archive"
private const val OUTPUT_SUBDIR = "out"
private const val PARTIAL_SUFFIX = ".partial"
private const val PROGRESS_REPORT_INTERVAL_BYTES = 4L * 1024 * 1024

enum class StagingPhase { DOWNLOADING, EXTRACTING, MOVING }

/**
 * Self-description of one staging directory. [unpacksInStaging] is true when the download unpacks
 * into [StagingArea.outputDir] and is deployed from there, and false when the staging directory
 * only holds the transfer and the verified file is carried straight into [destinationDir].
 */
data class StagingManifest(
    val downloadId: Long,
    val gameId: Long,
    val gameTitle: String,
    val fileName: String,
    val destinationDir: String,
    val phase: StagingPhase,
    val launchRelPath: String? = null,
    val unpacksInStaging: Boolean = true
)

class StagingArea(val root: File, val manifest: StagingManifest) {
    val archiveDir: File get() = File(root, ARCHIVE_SUBDIR)
    val outputDir: File get() = File(root, OUTPUT_SUBDIR)
    val destinationDir: File get() = File(manifest.destinationDir)
}

/**
 * App-owned workspace per rom download, in the app folder on the destination's volume (internal
 * storage when that volume has none), described by a manifest beside its files. One download
 * unpacks in staging at a time, guarded by [claim]; transfer-only areas take no claim.
 */
@Singleton
class RomStagingManager internal constructor(
    private val context: Context,
    private val mover: StagedFileMover
) {
    @Inject constructor(@ApplicationContext context: Context) : this(context, StagedFileMover())

    private val lock = Any()
    private var holderId: Long? = null

    fun claim(downloadId: Long): Boolean = synchronized(lock) {
        val current = holderId
        if (current != null && current != downloadId) return false
        holderId = downloadId
        true
    }

    fun release(downloadId: Long) = synchronized(lock) {
        if (holderId == downloadId) holderId = null
    }

    fun stagingRoots(): List<File> =
        (listOf(context.filesDir) + appDirsByVolumeRoot().values)
            .map(AppPaths::romStagingRoot)
            .distinctBy { it.absolutePath }

    fun stagingRootFor(destination: File): File = AppPaths.romStagingRoot(appDirFor(destination))

    fun isStagingPath(file: File): Boolean =
        stagingRoots().any { file.toPath().startsWith(it.toPath()) }

    fun isInternal(area: StagingArea): Boolean =
        area.root.toPath().startsWith(AppPaths.romStagingRoot(context.filesDir).toPath())

    fun stagingAvailableBytes(destination: File): Long? = availableBytes(stagingRootFor(destination))

    /**
     * Free bytes on the volume holding [dir], or null when no ancestor of it can be stat'ed.
     *
     * A path Argosy cannot stat is a path whose free space is unknown, never a full one - rom
     * folders inside another app's `Android/data` raise on the directory itself and answer on a
     * parent, so the walk is what keeps the check from throwing on the devices it matters for.
     */
    fun availableBytes(dir: File): Long? {
        var probe: File? = dir
        while (probe != null) {
            val candidate: File = probe
            val result = runCatching { StatFs(candidate.absolutePath).availableBytes }.getOrNull()
            if (result != null) return result
            probe = candidate.parentFile
        }
        return null
    }

    fun open(manifest: StagingManifest): StagingArea {
        val root = list().firstOrNull { it.manifest.downloadId == manifest.downloadId }?.root
            ?: AppPaths.romStagingDir(appDirFor(File(manifest.destinationDir)), manifest.downloadId)
        val area = StagingArea(root, manifest)
        area.archiveDir.mkdirs()
        area.outputDir.mkdirs()
        writeManifest(area)
        return area
    }

    fun advance(area: StagingArea, phase: StagingPhase, launchRelPath: String? = null): StagingArea {
        val next = StagingArea(
            area.root,
            area.manifest.copy(phase = phase, launchRelPath = launchRelPath ?: area.manifest.launchRelPath)
        )
        writeManifest(next)
        return next
    }

    /**
     * Drops a staging area and the half-written destination files it had already started.
     *
     * Only the `.partial` names this area's own output would produce are removed, so a discard can
     * never reach a finished rom or another download's work in the same folder.
     */
    fun discard(area: StagingArea) {
        removeOwnPartials(area)
        area.root.deleteRecursively()
        release(area.manifest.downloadId)
    }

    fun list(): List<StagingArea> =
        stagingDirectories().mapNotNull { root -> readManifest(root)?.let { StagingArea(root, it) } }

    /**
     * Removes every staging directory, on every volume, whose download id is outside
     * [liveDownloadIds] or that has no readable manifest. Returns the bytes reclaimed.
     */
    fun cleanAbandoned(liveDownloadIds: Set<Long>): Long {
        var freed = 0L
        for (root in stagingDirectories()) {
            val manifest = readManifest(root)
            if (manifest != null && manifest.downloadId in liveDownloadIds) continue
            val bytes = directoryBytes(root)
            manifest?.let { removeOwnPartials(StagingArea(root, it)) }
            if (root.deleteRecursively()) {
                freed += bytes
                Logger.info(TAG, "Cleared abandoned staging | dir=${root.absolutePath} bytes=$bytes")
            } else {
                Logger.warn(TAG, "Could not clear abandoned staging | dir=${root.absolutePath}")
            }
        }
        return freed
    }

    fun stagedBytes(): Long = stagingRoots().sumOf { directoryBytes(it) }

    fun outputBytes(area: StagingArea): Long = directoryBytes(area.outputDir)

    /**
     * Moves the tree in [StagingArea.outputDir] into [StagingArea.destinationDir], launch file last:
     * rename per file, or an append-only copy to a sibling `.partial` promoted after every copy
     * lands. True when the launch file is in place.
     */
    suspend fun deploy(
        area: StagingArea,
        onProgress: (copiedBytes: Long, totalBytes: Long) -> Unit
    ): Boolean {
        val prefixLength = area.outputDir.absolutePath.length + 1
        val launchRelPath = area.manifest.launchRelPath
        val sources = area.outputDir.walkTopDown().filter { it.isFile }
            .sortedBy { it.absolutePath.substring(prefixLength) == launchRelPath }
            .toList()
        val destination = area.destinationDir
        if (sources.isEmpty()) {
            if (launchRelPath != null && File(destination, launchRelPath).exists()) return true
            Logger.warn(TAG, "Deploy skipped | game=${area.manifest.gameTitle} staging output empty")
            return false
        }
        if (!destination.isDirectory && !destination.mkdirs()) {
            Logger.warn(TAG, "Deploy failed | cannot create ${destination.absolutePath}")
            return false
        }

        val startedAt = System.nanoTime()
        val totalBytes = sources.sumOf { it.length() }
        val partials = mutableListOf<Pair<File, File>>()
        var moved = 0L
        var lastReported = 0L
        var renamedFiles = 0

        for (source in sources) {
            val target = File(destination, source.absolutePath.substring(prefixLength))
            target.parentFile?.mkdirs()
            val sourceBytes = source.length()
            if (mover.rename(source, target)) {
                partialOf(target).takeIf { it.isFile }?.delete()
                renamedFiles += 1
                moved += sourceBytes
                if (moved - lastReported >= PROGRESS_REPORT_INTERVAL_BYTES) {
                    lastReported = moved
                    onProgress(moved, totalBytes)
                }
                continue
            }
            val partial = partialOf(target)
            val fileBytes = mover.copyToPartial(source, partial) { bytesInFile ->
                val done = moved + bytesInFile
                if (done - lastReported >= PROGRESS_REPORT_INTERVAL_BYTES) {
                    lastReported = done
                    onProgress(done, totalBytes)
                }
            } ?: return false
            moved += fileBytes
            partials += partial to target
        }

        for ((partial, target) in partials) {
            if (!mover.promote(partial, target)) {
                Logger.warn(TAG, "Deploy failed | could not promote ${target.name}")
                return false
            }
        }
        logDeploy(deployMode(renamedFiles, partials.size), totalBytes, startedAt)
        onProgress(totalBytes, totalBytes)
        return true
    }

    /**
     * Moves [source] to [target] by rename, or by an append-only copy through a sibling `.partial`
     * when the rename fails. [source] is gone once this returns true.
     */
    suspend fun carry(source: File, target: File): Boolean {
        val startedAt = System.nanoTime()
        val bytes = source.length()
        target.parentFile?.mkdirs()
        val partial = partialOf(target)
        if (mover.rename(source, target)) {
            partial.takeIf { it.isFile }?.delete()
            logDeploy(deployMode(1, 0), bytes, startedAt)
            return true
        }
        if (mover.copyToPartial(source, partial) {} == null) return false
        if (!mover.promote(partial, target)) {
            Logger.warn(TAG, "Carry failed | could not promote ${target.name}")
            return false
        }
        source.delete()
        logDeploy(deployMode(0, 1), bytes, startedAt)
        return true
    }

    private fun deployMode(renamedFiles: Int, copiedFiles: Int): String = when {
        copiedFiles == 0 -> "rename"
        renamedFiles == 0 -> "copy"
        else -> "mixed"
    }

    private fun logDeploy(mode: String, bytes: Long, startedAt: Long) {
        val elapsedMs = (System.nanoTime() - startedAt) / 1_000_000
        Logger.info(TAG, "Deploy | mode=$mode bytes=$bytes ms=$elapsedMs")
    }

    private fun partialOf(target: File): File = File(target.parentFile, target.name + PARTIAL_SUFFIX)

    private fun appDirFor(destination: File): File {
        val destinationPath = StoragePathUtils.canonicalize(destination.absolutePath)
        return StagingVolumes.appDirFor(destinationPath, appDirsByVolumeRoot()) ?: context.filesDir
    }

    private fun appDirsByVolumeRoot(): Map<String, File> {
        val appDirs = runCatching { context.getExternalFilesDirs(null).filterNotNull() }.getOrDefault(emptyList())
        return appDirs.mapNotNull { appDir ->
            volumeRootOf(appDir)?.let { StoragePathUtils.canonicalize(it).trimEnd('/') to appDir }
        }.toMap()
    }

    private fun volumeRootOf(appDir: File): String? {
        val reported = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            runCatching {
                context.getSystemService(StorageManager::class.java)
                    ?.getStorageVolume(appDir)?.directory?.absolutePath
            }.getOrNull()
        } else {
            null
        }
        return reported ?: StagingVolumes.volumeRootOf(appDir.absolutePath)
    }

    private fun stagingDirectories(): List<File> =
        stagingRoots().flatMap { root -> root.listFiles()?.filter { it.isDirectory }.orEmpty() }

    private fun removeOwnPartials(area: StagingArea) {
        if (!area.manifest.unpacksInStaging) {
            partialOf(File(area.destinationDir, area.manifest.fileName)).takeIf { it.isFile }?.delete()
            return
        }
        val outputDir = area.outputDir
        if (!outputDir.isDirectory) return
        val destination = area.destinationDir
        if (!destination.isDirectory) return
        val prefixLength = outputDir.absolutePath.length + 1
        outputDir.walkTopDown().filter { it.isFile }.forEach { source ->
            val relative = source.absolutePath.substring(prefixLength)
            File(destination, relative + PARTIAL_SUFFIX).takeIf { it.isFile }?.delete()
        }
    }

    private fun directoryBytes(dir: File): Long {
        if (!dir.isDirectory) return 0L
        return dir.walkTopDown().filter { it.isFile }.sumOf { it.length() }
    }

    private fun writeManifest(area: StagingArea) {
        val properties = Properties().apply {
            setProperty("downloadId", area.manifest.downloadId.toString())
            setProperty("gameId", area.manifest.gameId.toString())
            setProperty("gameTitle", area.manifest.gameTitle)
            setProperty("fileName", area.manifest.fileName)
            setProperty("destinationDir", area.manifest.destinationDir)
            setProperty("phase", area.manifest.phase.name)
            setProperty("unpacksInStaging", area.manifest.unpacksInStaging.toString())
            area.manifest.launchRelPath?.let { setProperty("launchRelPath", it) }
        }
        runCatching {
            area.root.mkdirs()
            File(area.root, MANIFEST_NAME).outputStream().use { properties.store(it, null) }
        }.onFailure {
            Logger.warn(TAG, "Could not write staging manifest | dir=${area.root.name}", it)
        }
    }

    private fun readManifest(root: File): StagingManifest? {
        val file = File(root, MANIFEST_NAME)
        if (!file.isFile) return null
        return runCatching {
            val properties = Properties().apply { file.inputStream().use { load(it) } }
            StagingManifest(
                downloadId = properties.getProperty("downloadId").toLong(),
                gameId = properties.getProperty("gameId").toLong(),
                gameTitle = properties.getProperty("gameTitle").orEmpty(),
                fileName = properties.getProperty("fileName").orEmpty(),
                destinationDir = properties.getProperty("destinationDir") ?: return null,
                phase = StagingPhase.valueOf(properties.getProperty("phase")),
                launchRelPath = properties.getProperty("launchRelPath"),
                unpacksInStaging = properties.getProperty("unpacksInStaging")?.toBooleanStrictOrNull() ?: true
            )
        }.getOrNull()
    }
}
