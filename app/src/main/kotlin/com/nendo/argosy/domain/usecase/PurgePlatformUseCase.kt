package com.nendo.argosy.domain.usecase

import android.util.Log
import androidx.room.withTransaction
import com.nendo.argosy.data.local.ALauncherDatabase
import com.nendo.argosy.data.local.dao.GameDao
import com.nendo.argosy.data.local.dao.PlatformDao
import com.nendo.argosy.data.local.dao.SaveCacheDao
import com.nendo.argosy.data.local.dao.SaveSyncDao
import com.nendo.argosy.data.local.dao.StateCacheDao
import com.nendo.argosy.data.platform.PlatformDefinitions
import com.nendo.argosy.data.repository.GameRepository
import com.nendo.argosy.data.storage.RomPathOwners
import com.nendo.argosy.data.storage.StorageAttributionRepository
import com.nendo.argosy.data.storage.StorageCategory
import com.nendo.argosy.util.DiscSheets
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import javax.inject.Inject

private const val TAG = "PurgePlatformUseCase"

data class PurgeResult(
    val gamesDeleted: Int,
    val filesDeleted: Int,
    val bytesFree: Long
)

/**
 * Deletes a platform's downloaded files and library rows. Progress is reported through
 * onProgress so the caller can render it; this use case does not localize or display text.
 * [current] is 0 for the initial call before any file has been processed.
 */
class PurgePlatformUseCase @Inject constructor(
    private val gameDao: GameDao,
    private val platformDao: PlatformDao,
    private val gameRepository: GameRepository,
    private val saveCacheDao: SaveCacheDao,
    private val stateCacheDao: StateCacheDao,
    private val stateOwnershipDao: com.nendo.argosy.data.local.dao.StateOwnershipDao,
    private val stateTombstoneDao: com.nendo.argosy.data.local.dao.StateTombstoneDao,
    private val saveSyncDao: SaveSyncDao,
    private val attributionRepository: StorageAttributionRepository,
    private val syncPreferencesRepository: com.nendo.argosy.data.preferences.SyncPreferencesRepository,
    private val database: ALauncherDatabase
) {
    suspend operator fun invoke(
        platformId: Long,
        deleteLocalFiles: Boolean = true,
        onProgress: ((current: Int, total: Int, gameTitle: String) -> Unit)? = null
    ): PurgeResult = withContext(Dispatchers.IO) {
        val gamesWithPaths = gameRepository.getGamesWithLocalPathsForPlatform(platformId)
        val totalFiles = gamesWithPaths.size

        onProgress?.invoke(0, totalFiles, "")

        var filesDeleted = 0
        var bytesFreed = 0L

        if (deleteLocalFiles && totalFiles > 0) {
            Log.d(TAG, "Purge: deleting $totalFiles local files for $platformId")
            val owners = RomPathOwners.load(gameDao)
            val purgedIds = gamesWithPaths.map { it.id }.toSet()

            gamesWithPaths.forEachIndexed { index, game ->
                onProgress?.invoke(index + 1, totalFiles, game.title)

                try {
                    val localPath = game.localPath ?: return@forEachIndexed
                    if (game.source.isUserLibrary) {
                        Log.d(TAG, "Purge: kept ${File(localPath).name}, it belongs to the local library")
                        return@forEachIndexed
                    }
                    if (owners.ownersOf(localPath).any { it !in purgedIds }) {
                        Log.w(TAG, "Purge: kept ${File(localPath).name}, a game this purge keeps uses it")
                        return@forEachIndexed
                    }
                    val file = File(localPath)
                    if (file.exists()) {
                        if (DiscSheets.isLoader(file.name)) {
                            val romExtensions = PlatformDefinitions.definitionFor(game.platformSlug)?.extensions.orEmpty()
                            DiscSheets.companions(file, romExtensions).forEach { track ->
                                if (owners.ownersOf(track.path).any { it !in purgedIds }) return@forEach
                                val size = track.length()
                                if (track.delete()) bytesFreed += size
                            }
                        }
                        bytesFreed += file.length()
                        file.delete()
                        filesDeleted++
                        Log.d(TAG, "Purge: deleted ${file.name}")
                    }
                } catch (e: Exception) {
                    Log.e(TAG, "Purge: failed to delete file for ${game.title}", e)
                }
            }
        }

        val gamesCount = gameDao.countByPlatform(platformId, syncPreferencesRepository.getRommUserId())
        database.withTransaction {
            stateCacheDao.deleteByPlatform(platformId)
            stateOwnershipDao.deleteByPlatform(platformId)
            stateTombstoneDao.deleteByPlatform(platformId)
            saveCacheDao.deleteByPlatform(platformId)
            saveSyncDao.deleteByPlatform(platformId)
            gameDao.deleteByPlatform(platformId)
            platformDao.updateGameCount(platformId, 0)
            platformDao.updateSyncEnabled(platformId, false)
        }
        Log.d(TAG, "Purge: deleted $gamesCount game records for $platformId")
        Log.d(TAG, "Purge: disabled sync for $platformId")

        attributionRepository.markDirty(StorageCategory.GAMES)
        PurgeResult(gamesCount, filesDeleted, bytesFreed)
    }
}
