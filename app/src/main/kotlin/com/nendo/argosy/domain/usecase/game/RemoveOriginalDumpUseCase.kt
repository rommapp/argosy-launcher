package com.nendo.argosy.domain.usecase.game

import com.nendo.argosy.data.emulator.PeanutsBuilds
import com.nendo.argosy.data.emulator.hasRemovableOriginal
import com.nendo.argosy.data.local.dao.GameDao
import com.nendo.argosy.data.local.dao.GameFileDao
import com.nendo.argosy.data.local.dao.OrphanedFileDao
import com.nendo.argosy.data.local.entity.OrphanedFileEntity
import com.nendo.argosy.data.storage.RomPathOwners
import com.nendo.argosy.data.storage.StorageAttributionRepository
import com.nendo.argosy.data.storage.StorageCategory
import com.nendo.argosy.util.Logger
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import javax.inject.Inject

private const val TAG = "RemoveOriginalDump"

enum class RemoveOriginalResult { REMOVED, NOT_BUILT, SHARED, FAILED }

/**
 * Deletes the original dump of a game that plays from its native build, and nothing else: never a
 * `.nup`, never a file another game points at. The game stays installed: a local game points at
 * its build afterwards, a RomM game drops its file pointer and stays playable through the build.
 */
class RemoveOriginalDumpUseCase @Inject constructor(
    private val gameDao: GameDao,
    private val gameFileDao: GameFileDao,
    private val orphanedFileDao: OrphanedFileDao,
    private val peanutsBuilds: PeanutsBuilds,
    private val attributionRepository: StorageAttributionRepository
) {
    suspend operator fun invoke(gameId: Long): RemoveOriginalResult = withContext(Dispatchers.IO) {
        val game = gameDao.getById(gameId) ?: return@withContext RemoveOriginalResult.NOT_BUILT
        val dumpPath = game.localPath
        if (!hasRemovableOriginal(game.playableInPeanuts, dumpPath) || dumpPath == null) {
            return@withContext RemoveOriginalResult.NOT_BUILT
        }
        val build = peanutsBuilds.buildFilesFor(game).firstOrNull()
            ?: return@withContext RemoveOriginalResult.NOT_BUILT
        val dump = File(dumpPath)
        if (RomPathOwners.load(gameDao).isOwnedByOtherThan(dump.path, gameId)) {
            Logger.warn(TAG, "Kept ${dump.name}: another game uses it")
            return@withContext RemoveOriginalResult.SHARED
        }
        if (dump.exists() && !dump.delete()) {
            Logger.warn(TAG, "Failed to delete ${dump.name}, adding to orphan index")
            orphanedFileDao.insert(OrphanedFileEntity(path = dump.absolutePath))
            return@withContext RemoveOriginalResult.FAILED
        }

        gameFileDao.getFilesForGame(gameId)
            .filter { it.localPath == dumpPath }
            .forEach { gameFileDao.clearLocalPath(it.id) }
        if (game.source.isUserLibrary) {
            gameDao.relocateLocalPath(gameId, build.absolutePath)
        } else {
            gameDao.clearLocalPath(gameId)
        }
        attributionRepository.markDirty(StorageCategory.GAMES)
        Logger.info(TAG, "Removed ${dump.name} of game $gameId; it plays from ${build.name}")
        RemoveOriginalResult.REMOVED
    }
}
