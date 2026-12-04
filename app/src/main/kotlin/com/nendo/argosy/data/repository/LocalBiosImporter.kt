package com.nendo.argosy.data.repository

import com.nendo.argosy.data.emulator.EmulatorRegistry
import com.nendo.argosy.data.emulator.LocalBiosCatalog
import com.nendo.argosy.data.emulator.LocalBiosPlacement
import com.nendo.argosy.data.emulator.LocalBiosVerdict
import com.nendo.argosy.data.local.dao.PlatformDao
import com.nendo.argosy.data.local.entity.PlatformEntity
import com.nendo.argosy.data.platform.LocalPlatformIds
import com.nendo.argosy.data.platform.PlatformDefinitions
import com.nendo.argosy.data.platform.PlatformFolderResolver
import com.nendo.argosy.util.Logger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

private const val TAG = "LocalBiosImporter"
private const val MAX_HASHED_BYTES = 64L * 1024 * 1024

data class LocalBiosCandidate(
    val file: File,
    val placement: LocalBiosPlacement,
    val platformSlug: String?
)

sealed interface LocalBiosImportResult {
    data object NoGameFolder : LocalBiosImportResult
    data class Completed(val added: Int, val wrongVersion: List<String>) : LocalBiosImportResult
}

/**
 * Where firmware is looked for under the game folder: its `bios` folder, the `bios` folder of each
 * platform folder, and the files sitting directly in each platform folder.
 */
object LocalBiosSources {
    const val BIOS_FOLDER = "bios"

    fun isBiosFolder(dir: File): Boolean = dir.name.equals(BIOS_FOLDER, ignoreCase = true)

    fun platformFoldersIn(root: File): Map<File, String> =
        root.listFiles().orEmpty()
            .filter { it.isDirectory && !isBiosFolder(it) }
            .mapNotNull { dir ->
                PlatformDefinitions.getBySlug(dir.name)?.let { dir to PlatformDefinitions.getCanonicalSlug(it.slug) }
            }
            .toMap()

    fun candidates(root: File, platformFolders: Map<File, String>): List<LocalBiosCandidate> = buildList {
        biosFolderIn(root)?.let { dir ->
            filesIn(dir).forEach { add(LocalBiosCandidate(it, LocalBiosPlacement.LIBRARY_BIOS_FOLDER, null)) }
        }
        for ((folder, slug) in platformFolders) {
            biosFolderIn(folder)?.let { dir ->
                filesIn(dir).forEach { add(LocalBiosCandidate(it, LocalBiosPlacement.PLATFORM_BIOS_FOLDER, slug)) }
            }
            filesIn(folder).forEach { add(LocalBiosCandidate(it, LocalBiosPlacement.LOOSE_IN_PLATFORM_FOLDER, slug)) }
        }
    }

    private fun biosFolderIn(dir: File): File? =
        dir.listFiles()?.firstOrNull { it.isDirectory && isBiosFolder(it) }

    private fun filesIn(dir: File): List<File> =
        dir.listFiles().orEmpty().filter { it.isFile && !it.name.startsWith(".") }
}

/**
 * Finds firmware the built-in cores read under the game folder, copies each match into Argosy's
 * BIOS folder as a local row, and places it in the built-in system directory.
 */
@Singleton
class LocalBiosImporter @Inject constructor(
    private val biosRepository: BiosRepository,
    private val platformDao: PlatformDao,
    private val folderResolver: PlatformFolderResolver
) {
    private val catalog by lazy { LocalBiosCatalog.fromRegistry() }
    private val importLock = Mutex()

    suspend fun importFromGameFolder(): LocalBiosImportResult {
        val root = folderResolver.storageBase() ?: return LocalBiosImportResult.NoGameFolder
        return importFrom(root)
    }

    suspend fun importFrom(root: File): LocalBiosImportResult = withContext(Dispatchers.IO) {
        importLock.withLock { runImport(root) }
    }

    private suspend fun runImport(root: File): LocalBiosImportResult {
        if (!root.isDirectory) return LocalBiosImportResult.Completed(0, emptyList())
        val skipped = biosRepository.getSkippedFirmwareIds()
        val targets = targetPlatforms(platformDao.getAllPlatforms())
        val folders = LocalBiosSources.platformFoldersIn(root) + configuredFolders(targets)
        val candidates = LocalBiosSources.candidates(root, folders)

        var added = 0
        val wrongVersion = linkedSetOf<String>()
        val touched = mutableSetOf<PlatformEntity>()
        for (candidate in candidates) {
            val md5 = lazy { hashOf(candidate.file) }
            val slugs = candidate.platformSlug?.let { setOf(it) }
                ?: catalog.candidatePlatforms(candidate.file.name) { md5.value }
            for (slug in slugs) {
                val platform = targets[slug] ?: continue
                val name = when (val verdict = catalog.verdict(slug, candidate.file.name, candidate.placement) { md5.value }) {
                    is LocalBiosVerdict.Verified -> verdict.fileName
                    is LocalBiosVerdict.Unverified -> verdict.fileName
                    is LocalBiosVerdict.WrongVersion -> {
                        wrongVersion += candidate.file.name
                        null
                    }
                    LocalBiosVerdict.NoMatch -> null
                } ?: continue
                val digest = md5.value ?: continue
                if (adopt(platform, name, candidate.file, digest, skipped)) {
                    added++
                    touched += platform
                }
            }
        }

        touched.forEach { platform ->
            biosRepository.distributeBiosToEmulator(platform.slug, EmulatorRegistry.BUILTIN_PACKAGE)
        }
        Logger.info(TAG, "Local BIOS import | root=$root, candidates=${candidates.size}, added=$added, wrongVersion=${wrongVersion.size}")
        return LocalBiosImportResult.Completed(added, wrongVersion.toList())
    }

    private suspend fun adopt(
        platform: PlatformEntity,
        name: String,
        source: File,
        md5: String,
        skipped: Set<Long>
    ): Boolean = try {
        biosRepository.adoptLocalFirmware(platform, name, source, md5, skipped)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Logger.warn(TAG, "Could not copy $name from $source", e)
        false
    }

    private fun hashOf(file: File): String? =
        try {
            file.takeIf { it.length() <= MAX_HASHED_BYTES }?.let { biosRepository.calculateMd5(it) }
        } catch (e: java.io.IOException) {
            Logger.warn(TAG, "Could not read $file", e)
            null
        }

    private fun targetPlatforms(platforms: List<PlatformEntity>): Map<String, PlatformEntity> =
        platforms
            .groupBy { PlatformDefinitions.getCanonicalSlug(it.slug) }
            .filterKeys { it in catalog.platforms }
            .mapValues { (_, rows) -> rows.firstOrNull { !LocalPlatformIds.isLocalRomPlatform(it.id) } ?: rows.first() }

    private suspend fun configuredFolders(targets: Map<String, PlatformEntity>): Map<File, String> =
        targets.flatMap { (slug, platform) ->
            folderResolver.romRootsForPlatform(platform.id, platform.slug)
                .filter { it.isDirectory }
                .map { it to slug }
        }.toMap()
}
