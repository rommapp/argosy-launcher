package com.nendo.argosy.data.sync.snapshot

import com.nendo.argosy.data.emulator.DiscNames
import com.nendo.argosy.data.emulator.DiscSets
import com.nendo.argosy.data.emulator.M3uManager
import com.nendo.argosy.data.local.dao.GameFileDao
import com.nendo.argosy.data.local.entity.GameEntity
import com.nendo.argosy.data.local.entity.GameFileEntity
import com.nendo.argosy.data.remote.romm.RomMApi
import com.nendo.argosy.data.remote.romm.RomMRom
import com.nendo.argosy.data.remote.romm.RomMRomFile
import com.nendo.argosy.data.sync.SaveVersionKeys
import com.nendo.argosy.data.sync.VersionFile
import com.nendo.argosy.util.DiscSheets
import com.nendo.argosy.util.Logger
import com.nendo.argosy.util.runCatchingCancellable
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

/**
 * The RomM file a version's channels key to. A version that is not the main file is only ever the
 * file its own record names. The main one is the file Argosy launches, or for a game that is one
 * version only, the file RomM keys by. Null when no file on RomM is known to be the version's.
 */
@Singleton
class SnapshotFileResolver @Inject constructor(
    private val gameFileDao: GameFileDao,
    private val saveVersionKeys: SaveVersionKeys
) {
    suspend fun fileOf(api: RomMApi, version: VersionFile): RomMRomFile? {
        val game = version.game
        val rommId = game.rommId ?: return null
        val rom = runCatchingCancellable { api.getRom(rommId) }.getOrNull()?.body() ?: return null
        val files = rom.files.orEmpty()
        if (files.isEmpty()) return null
        saveVersionKeys.adoptListedFiles(game.id, rommId, files.associate { it.id to it.fileName }, isComplete = true)
        val variantFileId = version.variantFileId ?: return mainFileOf(game, rom, files)
        val recordedId = gameFileDao.getById(variantFileId)?.rommFileId ?: version.version.romFileId
        return files.firstOrNull { it.id == recordedId }
    }

    /**
     * Whether RomM answers for [version]'s game and none of the files it lists is known to be
     * [version]'s own.
     */
    suspend fun isMissingOnServer(api: RomMApi, version: VersionFile): Boolean {
        val rommId = version.game.rommId ?: return false
        val rom = runCatchingCancellable { api.getRom(rommId) }.getOrNull()?.body() ?: return false
        val files = rom.files.orEmpty()
        val variantFileId = version.variantFileId ?: return files.isEmpty() || mainFileOf(version.game, rom, files) == null
        val recordedId = gameFileDao.getById(variantFileId)?.rommFileId ?: version.version.romFileId
        return files.none { it.id == recordedId }
    }

    private suspend fun mainFileOf(game: GameEntity, rom: RomMRom, files: List<RomMRomFile>): RomMRomFile? {
        val local = game.localPath?.let(::File)
        if (local == null) files.firstOrNull { it.id == game.mainRomFileId }?.let { return it }
        files.firstOrNull { it.fileName == local?.name }?.let { return certain(game, it) }

        val rows = gameFileDao.getFilesForGame(game.id)
        val recorded = recordedFile(files, rows, game.localPath)
        val isPlaylist = local != null && DiscSets.isPlaylist(local.name)
        if (recorded != null && !isPlaylist) return certain(game, recorded)

        val games = gameFilesOf(files)
        val launchable = if (isRomFolder(local, rom)) games else topLevelOf(games, files)
        val found = if (isRomFolder(local, rom) || DiscSets.isOneGame(launchable.map { it.fileName })) {
            val isSingle = !isPlaylist && launchable.count { DiscSheets.isLoader(it.fileName) || launchable.size == 1 } == 1
            keyFileOf(launchable)?.takeUnless { isSingle && isOtherDownload(it, rows, local) }
        } else if (isPlaylist) {
            firstDiscOf(local, games) ?: recorded
        } else {
            sameNamedFile(local, games)
        }
        if (found == null) {
            Logger.warn(
                TAG,
                "[SaveSync] SNAPSHOT gameId=${game.id} | '${game.title}' has ${games.size} game files on RomM and " +
                    "none is known to be ${local?.name}, its save is not matched to any of them"
            )
            return null
        }
        return if (isPlaylist && (games.size > 1 || found == recorded)) certain(game, found) else found
    }

    private suspend fun certain(game: GameEntity, file: RomMRomFile): RomMRomFile {
        saveVersionKeys.recordMainFile(game.id, game.localPath, file.id)
        return file
    }

    private fun gameFilesOf(files: List<RomMRomFile>): List<RomMRomFile> = files
        .filter { it.isGameContent && (it.category == null || it.category.equals(GAME_FILE_CATEGORY, ignoreCase = true)) }
        .sortedBy { it.fileName.lowercase() }

    private fun keyFileOf(games: List<RomMRomFile>): RomMRomFile? =
        games.firstOrNull { DiscSheets.isLoader(it.fileName) } ?: games.firstOrNull()

    private fun recordedFile(files: List<RomMRomFile>, rows: List<GameFileEntity>, localPath: String?): RomMRomFile? {
        val rommFileId = rows.firstOrNull { localPath != null && it.localPath == localPath && it.rommFileId != null }
            ?.rommFileId ?: return null
        return files.firstOrNull { it.id == rommFileId }
    }

    private fun isRomFolder(local: File?, rom: RomMRom): Boolean =
        local != null && (local.isDirectory || local.name == rom.fileName)

    private fun topLevelOf(games: List<RomMRomFile>, files: List<RomMRomFile>): List<RomMRomFile> {
        val rootLength = files.filter { it.isGameContent }.minOfOrNull { it.filePath.length } ?: 0
        return games.filterNot { it.filePath.length > rootLength }.ifEmpty { games }
    }

    private fun isOtherDownload(file: RomMRomFile, rows: List<GameFileEntity>, local: File?): Boolean {
        if (local == null || local.isDirectory) return false
        val download = rows.firstOrNull { it.rommFileId == file.id }?.localPath?.let(::File) ?: return false
        return download.isFile && !download.nameWithoutExtension.equals(local.nameWithoutExtension, ignoreCase = true)
    }

    private fun firstDiscOf(playlist: File?, games: List<RomMRomFile>): RomMRomFile? {
        val discs = playlist?.let { M3uManager.parseAllDiscs(it) }.orEmpty().map { it.name }.toSet()
        return keyFileOf(games.filter { it.fileName in discs })?.takeIf { DiscNames.numberOf(it.fileName) == 1 }
    }

    private fun sameNamedFile(local: File?, games: List<RomMRomFile>): RomMRomFile? = games.singleOrNull {
        it.fileName.substringBeforeLast('.').equals(local?.nameWithoutExtension, ignoreCase = true)
    }

    private companion object {
        const val TAG = "SnapshotFileResolver"
        const val GAME_FILE_CATEGORY = "game"
    }
}
