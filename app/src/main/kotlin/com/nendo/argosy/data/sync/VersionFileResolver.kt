package com.nendo.argosy.data.sync

import com.nendo.argosy.data.emulator.ArchiveRomNaming
import com.nendo.argosy.data.emulator.VersionFileIds
import com.nendo.argosy.data.emulator.VersionFolders
import com.nendo.argosy.data.emulator.isLaunchableVariantOf
import com.nendo.argosy.data.local.dao.GameDao
import com.nendo.argosy.data.local.dao.GameFileDao
import com.nendo.argosy.data.local.entity.GameEntity
import com.nendo.argosy.data.local.entity.GameFileEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

/**
 * The only answer to which file a [SaveVersion] runs and which IDs that file has.
 */
@Singleton
class VersionFileResolver @Inject constructor(
    private val gameDao: GameDao,
    private val gameFileDao: GameFileDao,
    private val versionFileIds: VersionFileIds
) {
    /**
     * The file of [version], with no path or IDs when it isn't on the device. Null when the game or
     * the file is not known.
     */
    suspend fun resolve(version: SaveVersion): VersionFile? {
        val game = gameDao.getById(version.gameId) ?: return null
        if (isMainOf(game, version)) return VersionFile.ofMain(game)
        val file = rowOf(version)?.takeIf { it.gameId == game.id } ?: return null
        val isMainPath = file.localPath != null && file.localPath == game.localPath
        return if (isMainPath) VersionFile.ofMain(game) else otherFile(game, file)
    }

    /**
     * The file of [version] as it was when its save was held here, at [romPath]. Answers for a file
     * that has left the device or the game since. Null when the game is not known.
     */
    suspend fun resolveHeld(version: SaveVersion, romPath: String?): VersionFile? {
        val game = gameDao.getById(version.gameId) ?: return null
        if (isMainOf(game, version)) return VersionFile.ofMain(game.copy(localPath = romPath ?: game.localPath))
        rowOf(version)?.takeIf { it.gameId == game.id }?.let { return otherFile(game, it) }
        return VersionFile(version, game.copy(localPath = romPath, titleId = null, saveId = null), variantFileId = NO_ROW)
    }

    suspend fun isMain(version: SaveVersion): Boolean =
        version.romFileId == SaveVersionKeys.MAIN_FILE || resolve(version)?.isMain == true

    /**
     * Whether [first] and [second] are one file of one game, however each names the main file.
     */
    suspend fun areSame(first: SaveVersion, second: SaveVersion): Boolean {
        if (first == second) return true
        if (first.gameId != second.gameId) return false
        val mainFileId = SaveVersionKeys.ofMainFile(gameDao.getById(first.gameId))
        return first.fileIdWhen(mainFileId) == second.fileIdWhen(mainFileId)
    }

    /**
     * [version] by the ID RomM has given its file since, or [version] itself while there is none.
     */
    suspend fun withKnownId(version: SaveVersion): SaveVersion {
        if (!version.isUnknownToRomM) return version
        val rommFileId = rowOf(version)?.takeIf { it.gameId == version.gameId }?.rommFileId ?: return version
        return SaveVersion(version.gameId, rommFileId)
    }

    suspend fun hasOtherVersions(gameId: Long): Boolean {
        val game = gameDao.getById(gameId) ?: return false
        return gameFileDao.getVariantsForGame(gameId).any { it.isLaunchableVariantOf(game) }
    }

    /**
     * The RomM IDs of the files that are [game]'s other versions.
     */
    suspend fun otherRomFileIds(game: GameEntity): List<Long> =
        gameFileDao.getVariantsForGame(game.id).filter { it.isLaunchableVariantOf(game) }.mapNotNull { it.rommFileId }

    /**
     * Whether RomM's save endpoints from before snapshots may carry [version]. They name a game and
     * not a file, so they stand for the main file only.
     */
    suspend fun olderEndpointsCarry(version: SaveVersion): Boolean = isMain(version)

    /**
     * The folder of [version]'s cached saves and states, below the folder of its account or platform.
     */
    suspend fun cacheFolderOf(version: SaveVersion): String =
        VersionFolders.of(File("${version.gameId}"), version.romFileId.takeUnless { isMain(version) }).path

    /**
     * The versions of a game whose file is on the device, the main one first.
     */
    suspend fun downloadedVersions(gameId: Long): List<VersionFile> = withContext(Dispatchers.IO) {
        val game = gameDao.getById(gameId) ?: return@withContext emptyList()
        val main = VersionFile.ofMain(game).takeIf { file -> file.romPath?.let { File(it).exists() } == true }
        val others = gameFileDao.getVariantsForGame(gameId)
            .filter { row -> row.isLaunchableVariantOf(game) && row.localPath?.let { File(it).exists() } == true }
            .map { otherFile(game, it) }
        listOfNotNull(main) + others
    }

    /**
     * Every file name [game]'s other versions give a save, lower case and without extension, that
     * its main file does not give too.
     */
    suspend fun namesOfOtherVersions(game: GameEntity): Set<String> = withContext(Dispatchers.IO) {
        val others = gameFileDao.getVariantsForGame(game.id).filter { it.isLaunchableVariantOf(game) }
        if (others.isEmpty()) return@withContext emptySet()
        val own = listOfNotNull(game.rommFileName?.let(::File), game.localPath?.let(::File)).flatMap(::namesOf).toSet()
        others.flatMap { row -> listOfNotNull(File(row.fileName), row.localPath?.let(::File)).flatMap(::namesOf) }.toSet() - own
    }

    private fun namesOf(rom: File): List<String> =
        listOfNotNull(rom.nameWithoutExtension, ArchiveRomNaming.launchBaseName(rom)).map { it.lowercase() }

    private fun isMainOf(game: GameEntity, version: SaveVersion): Boolean =
        version.romFileId == SaveVersionKeys.MAIN_FILE || version.romFileId == game.mainRomFileId

    private suspend fun rowOf(version: SaveVersion): GameFileEntity? =
        if (version.romFileId < 0) gameFileDao.getById(-version.romFileId) else gameFileDao.getByRommFileId(version.romFileId)

    private suspend fun otherFile(game: GameEntity, file: GameFileEntity): VersionFile = withContext(Dispatchers.IO) {
        val playlist = file.m3uPath?.takeIf { file.isMultiDisc && File(it).exists() }
        val path = playlist ?: file.localPath
        val ids = path?.let { versionFileIds.of(game, File(it)) } ?: VersionFileIds.NONE
        VersionFile(
            version = SaveVersion(game.id, SaveVersionKeys.ofFile(file)),
            game = game.copy(
                rommFileName = file.fileName,
                localPath = path,
                isMultiDisc = file.isMultiDisc,
                m3uPath = playlist,
                titleId = ids.titleId,
                titleIdLocked = ids.fromBinary,
                titleIdCandidates = null,
                saveId = ids.saveId,
                saveFeatures = ids.features
            ),
            variantFileId = file.id
        )
    }

    private companion object {
        const val NO_ROW = 0L
    }
}
