package com.nendo.argosy.data.scanner

import com.nendo.argosy.data.local.dao.GameFileDao
import com.nendo.argosy.data.local.entity.GameEntity
import com.nendo.argosy.data.local.entity.GameFileEntity
import com.nendo.argosy.data.model.VariantCategory
import com.nendo.argosy.data.platform.PlatformDefinitions
import com.nendo.argosy.data.sync.VersionFileRows
import com.nendo.argosy.util.Logger
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

private const val TAG = "VariantScanner"

private val PATCH_EXTENSIONS = setOf("ips", "bps", "ups", "xdelta", "ppf")
private val DISC_COMPONENT_EXTENSIONS = setOf("bin", "raw", "wav", "ogg", "img", "sub")

@Singleton
class VariantScanner @Inject constructor(
    private val gameFileDao: GameFileDao,
    private val versionRows: VersionFileRows
) {
    suspend fun scanForVariants(game: GameEntity): Int {
        if (game.platformSlug in VariantCategory.VARIANT_EXCLUDED_PLATFORMS) return 0

        val primaryPath = game.localPath ?: return 0
        val primaryFile = File(primaryPath)
        val parentDir = primaryFile.parentFile ?: return 0
        if (!parentDir.exists() || !parentDir.isDirectory) return 0
        if (PlatformDefinitions.definitionFor(parentDir.name) != null) return 0

        val platformDef = PlatformDefinitions.definitionFor(game.platformSlug) ?: return 0
        val validExtensions = platformDef.extensions + setOf("m3u")

        val parentEntries = parentDir.listFiles() ?: run {
            Logger.warn(TAG, "Skipping variant scan for ${game.title}: ${parentDir.absolutePath} would not list")
            return 0
        }

        val categoryDirs = parentEntries
            .filter { it.isDirectory }
            .mapNotNull { dir ->
                val category = VariantCategory.fromKey(dir.name.lowercase())
                if (category.isLaunchTarget && category != VariantCategory.GAME && category != VariantCategory.UNKNOWN) {
                    dir to category
                } else null
            }

        val categoryListings = categoryDirs.map { (dir, category) -> Triple(dir, category, dir.listFiles()) }
        val everyCategoryListed = categoryListings.all { it.third != null }

        val candidates = categoryListings.flatMap { (_, category, entries) ->
            (entries ?: emptyArray()).filter { file ->
                val ext = file.extension.lowercase()
                file.isFile &&
                    !file.name.startsWith("._") &&
                    ext !in PATCH_EXTENSIONS &&
                    ext !in DISC_COMPONENT_EXTENSIONS &&
                    ext in validExtensions
            }.map { it to category }
        }.sortedBy { it.first.name }

        if (everyCategoryListed) {
            val existingVariants = gameFileDao.getVariantsForGame(game.id)
            val launchTargetPaths = candidates.map { it.first.absolutePath }.toSet()
            for (variant in existingVariants) {
                if (variant.rommFileId != null) continue
                val path = variant.localPath
                if (path == null || path !in launchTargetPaths) {
                    versionRows.remove(variant)
                    Logger.debug(TAG, "Removed stale local variant: ${variant.fileName} for game ${game.title}")
                }
            }
        } else {
            Logger.warn(TAG, "Keeping local variant rows for ${game.title}: a category folder would not list")
        }

        var added = 0
        for ((file, category) in candidates) {
            val matches = gameFileDao.getByGameIdAndFileName(game.id, file.name)
            val synced = matches.firstOrNull { it.rommFileId != null }
            val localRows = matches.filter { it.rommFileId == null }

            if (synced != null) {
                val syncedPathLive = synced.localPath != null && File(synced.localPath).exists()
                if (!syncedPathLive) {
                    gameFileDao.updateLocalPath(synced.id, file.absolutePath, synced.downloadedAt ?: java.time.Instant.now())
                    Logger.debug(TAG, "Adopted local file into synced variant: ${file.name} for game ${game.title}")
                }
                var kept: GameFileEntity = synced
                for (orphan in localRows) {
                    kept = versionRows.fold(orphan.copy(localPath = file.absolutePath), kept)
                    Logger.debug(TAG, "Folded duplicate local variant into synced row: ${orphan.fileName} for game ${game.title}")
                }
                continue
            }

            if (localRows.isNotEmpty()) {
                val keeper = localRows.first()
                if (keeper.localPath != file.absolutePath) {
                    gameFileDao.updateLocalPath(keeper.id, file.absolutePath, keeper.downloadedAt ?: java.time.Instant.now())
                }
                for (extra in localRows.drop(1)) {
                    versionRows.fold(extra, keeper)
                }
                continue
            }

            val isM3u = file.extension.equals("m3u", ignoreCase = true)
            versionRows.insert(
                GameFileEntity(
                    gameId = game.id,
                    fileName = file.name,
                    filePath = file.absolutePath,
                    category = category.key,
                    fileSize = file.length(),
                    localPath = file.absolutePath,
                    downloadedAt = java.time.Instant.now(),
                    isLaunchTarget = true,
                    isMultiDisc = isM3u,
                    m3uPath = if (isM3u) file.absolutePath else null
                )
            )
            added++
            Logger.debug(TAG, "Found local variant: ${file.name} (${category.key}) in ${file.parentFile?.name} for game ${game.title}")
        }

        return added
    }
}
