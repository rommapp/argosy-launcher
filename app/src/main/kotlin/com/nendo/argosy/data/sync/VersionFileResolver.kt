package com.nendo.argosy.data.sync

import com.nendo.argosy.data.emulator.ArchiveRomNaming
import com.nendo.argosy.data.emulator.VersionFileIds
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
        if (isMain(version, game)) return VersionFile.ofMain(game)
        val file = rowOf(version)?.takeIf { it.gameId == game.id } ?: return null
        val isMainPath = file.localPath != null && file.localPath == game.localPath
        return if (isMainPath) VersionFile.ofMain(game) else otherFile(game, file)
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

    private fun isMain(version: SaveVersion, game: GameEntity): Boolean =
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
}
