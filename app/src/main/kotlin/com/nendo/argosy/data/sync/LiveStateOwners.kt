package com.nendo.argosy.data.sync

import com.nendo.argosy.data.local.dao.GameDao
import com.nendo.argosy.data.local.entity.GameEntity
import com.nendo.argosy.data.local.entity.othersNamed
import com.nendo.argosy.data.repository.StateCacheManager
import dagger.Lazy
import java.io.File
import javax.inject.Inject

/**
 * Tells which game a live save state named after a rom belongs to, in a folder several games share.
 */
class LiveStateOwners @Inject constructor(
    private val gameDao: GameDao,
    private val tracker: StateOwnershipTracker,
    private val stateCacheManager: Lazy<StateCacheManager>
) {
    /**
     * The [files] in [folder], all named [romBaseName], that aren't proven to be [game]'s: recorded
     * as another game's, or not recorded as this one's while another game that may use the folder
     * has a rom of the same name. A folder named after the platform is only used by its games.
     */
    suspend fun notProvenOwn(
        game: GameEntity,
        emulatorId: String,
        romBaseName: String,
        folder: File,
        files: Collection<File>
    ): Set<File> {
        if (files.isEmpty()) return emptySet()
        val isNameShared = gameDao.getAllRomPathOwners().othersNamed(game.id, romBaseName).any { other ->
            folder.name != game.platformSlug || gameDao.getById(other)?.platformSlug == game.platformSlug
        }
        return files.filterTo(mutableSetOf()) { file ->
            val record = tracker.recordOf(file.absolutePath, emulatorId)
            when (record?.gameId) {
                game.id -> false
                null -> isNameShared
                else -> isNameShared || record.describes(stateCacheManager.get().calculateLiveStateHash(file.absolutePath))
            }
        }
    }
}
