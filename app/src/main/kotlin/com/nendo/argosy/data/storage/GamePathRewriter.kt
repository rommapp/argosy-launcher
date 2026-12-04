package com.nendo.argosy.data.storage

import androidx.room.withTransaction
import com.nendo.argosy.data.local.ALauncherDatabase
import com.nendo.argosy.data.local.dao.DownloadQueueDao
import com.nendo.argosy.data.local.dao.EmulatorConfigDao
import com.nendo.argosy.data.local.dao.GameDao
import com.nendo.argosy.data.local.dao.GameDiscDao
import com.nendo.argosy.data.local.dao.GameFileDao
import com.nendo.argosy.data.local.dao.SaveOwnershipDao
import com.nendo.argosy.data.local.dao.SaveSyncDao
import com.nendo.argosy.data.local.dao.StateOwnershipDao
import javax.inject.Inject

class GamePathRewriter @Inject constructor(
    private val database: ALauncherDatabase,
    private val gameDao: GameDao,
    private val gameDiscDao: GameDiscDao,
    private val gameFileDao: GameFileDao,
    private val saveSyncDao: SaveSyncDao,
    private val saveOwnershipDao: SaveOwnershipDao,
    private val stateOwnershipDao: StateOwnershipDao,
    private val downloadQueueDao: DownloadQueueDao,
    private val emulatorConfigDao: EmulatorConfigDao
) {
    /**
     * Repoints every stored game, disc, add-on and m3u path at or below each old path to the
     * matching new path, in one transaction.
     */
    suspend fun rewrite(moves: List<Pair<String, String>>) = database.withTransaction {
        for ((old, new) in moves) rewriteRomPaths(old, new)
    }

    /**
     * [rewrite] for a folder that holds only [gameId]'s files, in one transaction that also
     * repoints the save-sync, save- and state-ownership, download-queue and [gameId]'s own
     * emulator-config paths at or below each old path. Moves apply in order.
     */
    suspend fun rewriteGameFolder(gameId: Long, moves: List<Pair<String, String>>) = database.withTransaction {
        for ((old, new) in moves) {
            rewriteRomPaths(old, new)
            saveSyncDao.relocateLocalSavePaths(old, new)
            saveOwnershipDao.relocateSavePaths(old, new)
            stateOwnershipDao.relocateStatePaths(old, new)
            downloadQueueDao.relocateTempFilePaths(old, new)
            emulatorConfigDao.relocateSavePathsForGame(gameId, old, new)
            emulatorConfigDao.relocateMemcardPathsForGame(gameId, old, new)
        }
    }

    private suspend fun rewriteRomPaths(old: String, new: String) {
        gameDao.relocateLocalPaths(old, new)
        gameDao.relocateM3uPaths(old, new)
        gameDiscDao.relocateLocalPaths(old, new)
        gameFileDao.relocateLocalPaths(old, new)
        gameFileDao.relocateM3uPaths(old, new)
    }
}
