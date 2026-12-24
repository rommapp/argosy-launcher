package com.nendo.argosy.domain.usecase.game

import com.nendo.argosy.data.download.DownloadManager
import com.nendo.argosy.data.download.ZipExtractor
import com.nendo.argosy.data.emulator.PeanutsBuilds
import com.nendo.argosy.data.emulator.isLaunchableVariantOf
import com.nendo.argosy.data.emulator.isNativeBuildFile
import com.nendo.argosy.data.local.dao.GameDao
import com.nendo.argosy.data.local.dao.GameDiscDao
import com.nendo.argosy.data.local.dao.GameFileDao
import com.nendo.argosy.data.local.dao.OrphanedFileDao
import com.nendo.argosy.data.local.dao.PendingSyncQueueDao
import com.nendo.argosy.data.local.dao.SaveSyncDao
import com.nendo.argosy.data.local.entity.OrphanedFileEntity
import com.nendo.argosy.data.local.entity.SyncType
import com.nendo.argosy.data.model.GameSource
import com.nendo.argosy.data.music.MusicDirectoryManager
import com.nendo.argosy.data.platform.PlatformDefinitions
import com.nendo.argosy.data.repository.GameRepository
import com.nendo.argosy.data.repository.LocalGameRemover
import com.nendo.argosy.data.repository.SaveCacheManager
import com.nendo.argosy.data.repository.SteamRepository
import com.nendo.argosy.data.repository.SteamResult
import com.nendo.argosy.data.storage.StorageAttributionRepository
import com.nendo.argosy.data.storage.RomPathOwners
import com.nendo.argosy.data.storage.StorageCategory
import com.nendo.argosy.data.sync.SyncPayloadCodec
import com.nendo.argosy.data.sync.snapshot.HeldSnapshots
import com.nendo.argosy.util.DiscSheets
import com.nendo.argosy.util.FileNames
import com.nendo.argosy.util.Logger
import com.nendo.argosy.util.deleteRomTree
import com.nendo.argosy.util.isPeanutsBuildFile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import javax.inject.Inject

private const val TAG = "DeleteGameUseCase"

class DeleteGameUseCase @Inject constructor(
    private val gameDao: GameDao,
    private val gameRepository: GameRepository,
    private val downloadManager: dagger.Lazy<DownloadManager>,
    private val gameFileDao: GameFileDao,
    private val gameDiscDao: GameDiscDao,
    private val saveCacheManager: SaveCacheManager,
    private val stateCacheManager: com.nendo.argosy.data.repository.StateCacheManager,
    private val saveSyncDao: SaveSyncDao,
    private val pendingSyncQueueDao: PendingSyncQueueDao,
    private val orphanedFileDao: OrphanedFileDao,
    private val steamRepository: SteamRepository,
    private val payloadCodec: SyncPayloadCodec,
    private val musicDirectoryManager: MusicDirectoryManager,
    private val attributionRepository: StorageAttributionRepository,
    private val localGameRemover: LocalGameRemover,
    private val peanutsBuilds: PeanutsBuilds,
    private val heldSnapshots: HeldSnapshots
) {
    suspend operator fun invoke(gameId: Long): Boolean {
        val game = gameDao.getById(gameId) ?: return false

        if (game.source == GameSource.STEAM) {
            return deleteSteamGame(game.steamAppId)
        }

        val path = game.localPath
            ?: gameFileDao.getFilesForGame(gameId).firstOrNull { it.localPath != null && it.isLaunchableVariantOf(game) }?.localPath
            ?: return false
        val leavesLibrary = game.source.isUserLibrary
        val platformFolder = gameRepository.getDownloadDirForPlatformId(game.platformId)
        if (platformFolder == null && !leavesLibrary) {
            Logger.warn(TAG, "Kept game $gameId: no game folder to check its files against")
            return false
        }

        val deletesBuilds = leavesLibrary && (game.playableInPeanuts || isNativeBuildFile(File(path)))
        val keepBuilds = !deletesBuilds && peanutsBuilds.keepsBuildsOnDelete(game)
        val ownBuilds = if (deletesBuilds) peanutsBuilds.buildFilesFor(game) else emptyList()

        heldSnapshots.hold(game)
        gameRepository.clearLocalPath(gameId)
        downloadManager.get().discardForGame(gameId)
        val musicDirPrefix = musicDirectoryManager.resolveMusicDir().absolutePath + File.separator
        val fileRowPaths = gameFileDao.getFilesForGame(gameId)
            .mapNotNull { it.localPath }
            .filterNot { it.startsWith(musicDirPrefix) }
        val sharedAddonPaths = fileRowPaths
            .filter { File(it).parentFile?.name?.lowercase() == ZipExtractor.EXTCONTENT_FOLDER }
        gameFileDao.clearLocalPathsByGameIdExcludingPrefix(gameId, musicDirPrefix)
        gameDao.markChanged(gameId)
        val discPaths = gameDiscDao.getDiscsForGame(gameId).mapNotNull { disc ->
            disc.localPath?.also { gameDiscDao.clearLocalPath(disc.id) }
        }

        if (!leavesLibrary) {
            val keptSaves = saveCacheManager.deleteServerHeldCachesForGame(gameId)
            val keptStates = stateCacheManager.deleteServerHeldStatesForGame(gameId)
            if (keptSaves + keptStates > 0) {
                Logger.info(TAG, "Kept $keptSaves saves and $keptStates states with no server copy for game $gameId")
            }
        }
        saveSyncDao.deleteByGame(gameId)
        deleteQueuedScreenshotFiles(gameId)
        pendingSyncQueueDao.deleteByGameId(gameId)

        withContext(Dispatchers.IO) {
            val owners = RomPathOwners.load(gameDao)
            val own = GameFiles(
                launchPath = path,
                recordedPaths = fileRowPaths + discPaths + listOfNotNull(game.m3uPath),
                deletableWithin = platformFolder.takeUnless { leavesLibrary },
                keepBuilds = keepBuilds
            )
            deleteRecordedFiles(sharedAddonPaths, own, game.platformSlug, owners, gameId)
            deleteRecordedFiles(discPaths, own, game.platformSlug, owners, gameId)
            deleteLaunchPath(own, platformFolder, game.platformSlug, owners, gameId)
            deleteOwnBuilds(ownBuilds, owners, gameId)
        }
        if (ownBuilds.isNotEmpty()) peanutsBuilds.refresh()

        if (leavesLibrary && !localGameRemover.removeLocalOnly(gameId)) {
            Logger.warn(TAG, "Deleted the files of local game $gameId but its row was not removed")
        }

        attributionRepository.markDirty(StorageCategory.GAMES)
        attributionRepository.markDirty(StorageCategory.SAVE_STATE_CACHE)
        Logger.debug(TAG, "Deleted game $gameId")
        heldSnapshots.pushInBackground(gameId)
        return true
    }

    private class GameFiles(
        val launchPath: String,
        val recordedPaths: List<String>,
        val deletableWithin: File?,
        val keepBuilds: Boolean
    )

    private suspend fun deleteOwnBuilds(builds: List<File>, owners: RomPathOwners, gameId: Long) {
        for (build in builds) {
            if (!build.isFile) continue
            if (owners.isOwnedByOtherThan(build.path, gameId)) {
                Logger.warn(TAG, "Kept ${build.name}: another game uses it")
                continue
            }
            if (!build.delete()) {
                Logger.warn(TAG, "Failed to delete build ${build.name}, adding to orphan index")
                orphanedFileDao.insert(OrphanedFileEntity(path = build.absolutePath))
            }
        }
    }

    private suspend fun deleteLaunchPath(
        own: GameFiles,
        platformFolder: File?,
        platformSlug: String,
        owners: RomPathOwners,
        gameId: Long
    ) {
        val path = own.launchPath
        try {
            val file = File(path)
            if (!file.exists()) return
            if (owners.isOwnedByOtherThan(file.path, gameId)) {
                Logger.warn(TAG, "Kept $path: another game uses it")
                return
            }

            val deleted = if (file.isDirectory) {
                if (platformFolder == null || !FileNames.isWithin(platformFolder, file)) {
                    file.deleteRomTree(platformSlug, own.keepBuilds)
                } else {
                    Logger.warn(TAG, "Refusing to delete folder $path: it holds the platform folder ${platformFolder.path}")
                    false
                }
            } else {
                val parent = file.parentFile
                val companions = discCompanionsOf(file, platformSlug)
                if (parent != null && platformFolder != null && FileNames.isInside(parent, platformFolder) &&
                    !owners.isOwnedByOtherThan(parent.path, gameId) &&
                    holdsOnlyGameFiles(parent, own, companions)
                ) {
                    parent.deleteRomTree(platformSlug, own.keepBuilds)
                } else {
                    deleteDiscCompanions(companions, owners, gameId)
                    deleteRecordedFiles(own.recordedPaths, own, platformSlug, owners, gameId)
                    file.deleteRomTree(platformSlug, own.keepBuilds)
                }
            }

            if (!deleted) {
                Logger.warn(TAG, "Failed to delete $path, adding to orphan index")
                orphanedFileDao.insert(OrphanedFileEntity(path = path))
            }
        } catch (e: Exception) {
            Logger.warn(TAG, "Error deleting file $path: ${e.message}")
            orphanedFileDao.insert(OrphanedFileEntity(path = path))
        }
    }

    private fun deleteRecordedFiles(
        paths: List<String>,
        own: GameFiles,
        platformSlug: String,
        owners: RomPathOwners,
        gameId: Long
    ) {
        if (paths.isEmpty()) return
        val deletableWithin = own.deletableWithin
        for (path in paths) {
            val file = File(path)
            val parent = file.parentFile ?: continue
            val outside = deletableWithin != null &&
                !runCatching { FileNames.isWithin(parent, deletableWithin) }.getOrDefault(false)
            if (outside) continue
            if (owners.isOwnedByOtherThan(file.path, gameId)) {
                Logger.warn(TAG, "Kept ${file.name}: another game uses it")
                continue
            }
            if (file.isFile && !file.deleteRomTree(platformSlug, own.keepBuilds)) {
                Logger.warn(TAG, "Failed to delete ${file.name}")
            }
        }
    }

    private fun holdsOnlyGameFiles(folder: File, own: GameFiles, companions: List<File>): Boolean {
        val known = (own.recordedPaths + own.launchPath + companions.map { it.path })
            .map { File(it).absolutePath }
            .toSet()
        return folder.walkTopDown()
            .filter { it.isFile }
            .all { it.absolutePath in known || isArgosyLeftover(it) }
    }

    private fun isArgosyLeftover(file: File): Boolean =
        file.name.startsWith("._") || file.name.endsWith(".tmp") || isPeanutsBuildFile(file)

    private fun discCompanionsOf(launchFile: File, platformSlug: String): List<File> {
        if (!DiscSheets.isLoader(launchFile.name)) return emptyList()
        val romExtensions = PlatformDefinitions.definitionFor(platformSlug)?.extensions ?: return emptyList()
        return DiscSheets.companions(launchFile, romExtensions).toList()
    }

    private suspend fun deleteDiscCompanions(
        companions: List<File>,
        owners: RomPathOwners,
        gameId: Long
    ) {
        for (companion in companions) {
            if (owners.isOwnedByOtherThan(companion.path, gameId)) continue
            if (!companion.delete()) {
                Logger.warn(TAG, "Failed to delete disc track ${companion.name}, adding to orphan index")
                orphanedFileDao.insert(OrphanedFileEntity(path = companion.absolutePath))
            }
        }
    }

    private suspend fun deleteQueuedScreenshotFiles(gameId: Long) {
        val rows = pendingSyncQueueDao.getByGameId(gameId)
            .filter { it.syncType == SyncType.SCREENSHOT }
        if (rows.isEmpty()) return
        withContext(Dispatchers.IO) {
            rows.forEach { row ->
                payloadCodec.decodeScreenshot(row.payloadJson)?.let { File(it.localPath).delete() }
            }
        }
    }

    /**
     * Drops a Steam game from the library, files included. Deleting a download is [invoke], which
     * discards the row only for a local-library game.
     */
    suspend fun removeFromLibrary(gameId: Long): Boolean {
        val game = gameDao.getById(gameId) ?: return false
        if (game.source != GameSource.STEAM) return false
        val steamAppId = game.steamAppId ?: run {
            Logger.warn(TAG, "Cannot remove Steam game without steamAppId")
            return false
        }
        return when (val result = steamRepository.removeGame(steamAppId)) {
            is SteamResult.Success -> {
                Logger.debug(TAG, "Removed Steam game $steamAppId from library")
                true
            }
            is SteamResult.Error -> {
                Logger.warn(TAG, "Failed to remove Steam game: ${result.message}")
                false
            }
        }
    }

    private suspend fun deleteSteamGame(steamAppId: Long?): Boolean {
        if (steamAppId == null) {
            Logger.warn(TAG, "Cannot uninstall Steam game without steamAppId")
            return false
        }
        val result = steamRepository.uninstallGame(steamAppId)
        return when (result) {
            is SteamResult.Success -> {
                Logger.debug(TAG, "Uninstalled Steam game $steamAppId")
                true
            }
            is SteamResult.Error -> {
                Logger.warn(TAG, "Failed to uninstall Steam game: ${result.message}")
                false
            }
        }
    }
}
