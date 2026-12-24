package com.nendo.argosy.data.sync

import com.nendo.argosy.data.emulator.EmulatorRegistry
import com.nendo.argosy.data.local.dao.GameDao
import com.nendo.argosy.data.local.entity.othersNamed
import com.nendo.argosy.data.repository.StateCacheManager
import dagger.Lazy
import java.io.File
import javax.inject.Inject

/**
 * Tells which game and version a live save state named after a rom belongs to, in a folder several
 * of them share.
 */
class LiveStateOwners @Inject constructor(
    private val gameDao: GameDao,
    private val tracker: StateOwnershipTracker,
    private val stateCacheManager: Lazy<StateCacheManager>
) {
    /**
     * The [files] in [folder], all named [romBaseName], that aren't proven to be [version]'s:
     * recorded as another game's or version's, or not recorded as its own while a rom of the same
     * name may use the folder. A folder named after the platform is only used by its games.
     */
    suspend fun notProvenOwn(
        version: VersionFile,
        emulatorId: String,
        romBaseName: String,
        folder: File,
        files: Collection<File>
    ): Set<File> {
        if (files.isEmpty()) return emptySet()
        val game = version.game
        val isNameShared = gameDao.getAllRomPathOwners().othersNamed(game.id, romBaseName).any { other ->
            folder.name != game.platformSlug || gameDao.getById(other)?.platformSlug == game.platformSlug
        }
        val isMainFilesName = !version.isMain && emulatorId != EmulatorRegistry.BUILTIN_ID &&
            gameDao.getById(game.id)?.localPath?.let { File(it).nameWithoutExtension.equals(romBaseName, ignoreCase = true) } == true
        return files.filterTo(mutableSetOf()) { file ->
            val record = tracker.recordOf(file.absolutePath, emulatorId)
            when {
                record?.gameId == null -> isNameShared || isMainFilesName
                record.gameId == game.id && isRecordOf(record.romFileId, version) -> false
                else -> isNameShared || record.describes(stateCacheManager.get().calculateLiveStateHash(file.absolutePath))
            }
        }
    }

    private fun isRecordOf(romFileId: Long, version: VersionFile): Boolean =
        romFileId == version.version.romFileId ||
            (version.isMain && (romFileId == SaveVersionKeys.MAIN_FILE || romFileId == version.game.mainRomFileId))
}
