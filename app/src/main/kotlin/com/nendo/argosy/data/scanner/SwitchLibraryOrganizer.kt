package com.nendo.argosy.data.scanner

import com.nendo.argosy.data.emulator.NativeBuildApp
import com.nendo.argosy.data.emulator.PeanutsBuilds
import com.nendo.argosy.data.emulator.SwitchContentReader
import com.nendo.argosy.data.emulator.SwitchPackage
import com.nendo.argosy.data.emulator.isNativeBuildFile
import com.nendo.argosy.data.local.dao.GameDao
import com.nendo.argosy.data.local.dao.GameFileDao
import com.nendo.argosy.data.local.dao.GameUserOverlayDao
import com.nendo.argosy.data.local.dao.PlatformDao
import com.nendo.argosy.data.local.dao.PlaySessionDao
import com.nendo.argosy.data.local.dao.SaveCacheDao
import com.nendo.argosy.data.local.dao.SaveSyncDao
import com.nendo.argosy.data.local.dao.StateCacheDao
import com.nendo.argosy.data.local.entity.GameEntity
import com.nendo.argosy.data.local.entity.GameFileEntity
import com.nendo.argosy.data.model.GameSource
import com.nendo.argosy.data.model.VariantCategory
import com.nendo.argosy.data.repository.LocalGameRemover
import com.nendo.argosy.util.Logger
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.time.Instant
import javax.inject.Inject
import javax.inject.Singleton

private const val TAG = "SwitchLibraryOrganizer"

/**
 * Keeps Switch and Switch 2 games one row per title: reads title ids from local files, attaches
 * update and add-on content to its base game, and folds rows an earlier scan created for a `.nup`
 * build or add-on content into the game they belong to. A row holding saves, states or save sync
 * history is never folded.
 */
@Singleton
class SwitchLibraryOrganizer @Inject constructor(
    private val reader: SwitchContentReader,
    private val gameDao: GameDao,
    private val gameFileDao: GameFileDao,
    private val platformDao: PlatformDao,
    private val playSessionDao: PlaySessionDao,
    private val gameUserOverlayDao: GameUserOverlayDao,
    private val saveCacheDao: SaveCacheDao,
    private val stateCacheDao: StateCacheDao,
    private val saveSyncDao: SaveSyncDao,
    private val localGameRemover: LocalGameRemover,
    private val peanutsBuilds: dagger.Lazy<PeanutsBuilds>
) {
    fun read(file: File): SwitchPackage? = reader.read(file)

    suspend fun plan(files: List<SwitchScanFile>): List<SwitchScanEntry> =
        SwitchScanPlanner.plan(files, libraryBases().keys)

    suspend fun recordTitleId(gameId: Long, pkg: SwitchPackage) {
        if (gameDao.isTitleIdLocked(gameId)) return
        gameDao.setTitleAndSaveIdWithLock(gameId, pkg.applicationId, pkg.applicationId, pkg.fromBinary)
    }

    /**
     * Records each add-on as a file of its base game: one this scan created ([gameIdsByFile]) or
     * one already in the library. An add-on with no base is left out of the library.
     */
    suspend fun attachAddOns(addOns: List<SwitchScanEntry.AddOn>, gameIdsByFile: Map<File, Long>) {
        if (addOns.isEmpty()) return
        val bases = libraryBases()
        for (addOn in addOns) {
            if (gameFileDao.getByLocalPath(addOn.file.absolutePath) != null) continue
            if (gameDao.getByPath(addOn.file.absolutePath) != null) continue
            val baseId = addOn.applicationId?.let { id ->
                gameIdsByFile.entries.firstOrNull { (file, _) -> read(file)?.applicationId == id }?.value ?: bases[id]
            } ?: addOn.ownerFolder?.let { folder ->
                gameIdsByFile.entries.singleOrNull { (file, _) -> file.parentFile == folder }?.value
            }
            if (baseId == null) {
                Logger.info(TAG, "No base game for ${addOn.file.name}; left out of the library")
                continue
            }
            gameFileDao.insert(addOn.toFileRow(baseId))
        }
    }

    /**
     * Reads the title id of every local Switch-family game that has none, then folds redundant
     * rows into the game they belong to. Safe to repeat.
     */
    suspend fun repairLibrary(): Int = withContext(Dispatchers.IO) {
        val platformIds = switchFamilyPlatformIds()
        if (platformIds.isEmpty()) return@withContext 0
        gameDao.getLocalWithoutTitleIdOnPlatforms(platformIds).forEach { game ->
            val file = game.localPath?.let(::File)?.takeIf { it.isFile } ?: return@forEach
            read(file)?.let { recordTitleId(game.id, it) }
        }
        val folded = foldRedundantRows(gameDao.getWithTitleIdOnPlatforms(platformIds))
        peanutsBuilds.get().refresh()
        folded
    }

    private suspend fun foldRedundantRows(games: List<GameEntity>): Int {
        var folded = 0
        val groups = games.groupBy { game -> applicationIdOf(game) }.filterKeys { it != null }
        for ((_, rows) in groups) {
            if (rows.size < 2) continue
            val (redundant, keepers) = rows.partition { isRedundant(it) }
            val keeper = keepers.sortedWith(compareBy({ it.localPath == null }, { it.id })).firstOrNull() ?: continue
            for (row in redundant) {
                if (fold(row, keeper)) folded++
            }
        }
        if (folded > 0) Logger.info(TAG, "Folded $folded redundant Switch rows")
        return folded
    }

    private fun isRedundant(game: GameEntity): Boolean {
        if (game.source != GameSource.LOCAL_ONLY) return false
        val file = game.localPath?.let(::File) ?: return false
        if (isNativeBuildFile(file)) return true
        val pkg = file.takeIf { it.isFile }?.let(::read)
        return pkg?.isAddOn == true || SwitchScanPlanner.inAddOnFolder(file)
    }

    private suspend fun fold(row: GameEntity, keeper: GameEntity): Boolean {
        if (holdsSaveData(row.id)) {
            Logger.warn(TAG, "Kept ${row.title} (${row.id}): it holds saves or states; ${keeper.title} (${keeper.id}) is its game")
            return false
        }
        gameUserOverlayDao.movePlayTotals(fromGameId = row.id, toGameId = keeper.id)
        playSessionDao.moveToGame(row.id, keeper.id)
        val file = row.localPath?.let(::File)
        if (file != null && !isNativeBuildFile(file) && gameFileDao.getByLocalPath(file.absolutePath) == null) {
            val category = if (read(file)?.kind == SwitchPackage.Kind.ADD_ON) VariantCategory.DLC else VariantCategory.UPDATE
            gameFileDao.insert(addOnRow(keeper.id, file, category))
        }
        val removed = localGameRemover.removeLocalOnly(row.id)
        Logger.info(TAG, "Folded ${row.title} (${row.id}) into ${keeper.title} (${keeper.id}), removed=$removed")
        return removed
    }

    private suspend fun holdsSaveData(gameId: Long): Boolean =
        saveCacheDao.countByGame(gameId) > 0 ||
            saveSyncDao.countForGame(gameId) > 0 ||
            stateCacheDao.getAllByGameForTeardown(gameId).isNotEmpty()

    private suspend fun libraryBases(): Map<String, Long> {
        val platformIds = switchFamilyPlatformIds()
        if (platformIds.isEmpty()) return emptyMap()
        return gameDao.getWithTitleIdOnPlatforms(platformIds)
            .filterNot { game -> game.localPath?.let { isNativeBuildFile(File(it)) } == true }
            .filterNot { game -> game.localPath?.let { SwitchScanPlanner.inAddOnFolder(File(it)) } == true }
            .sortedWith(compareBy({ it.localPath == null }, { it.id }))
            .mapNotNull { game -> applicationIdOf(game)?.let { it to game.id } }
            .distinctBy { it.first }
            .toMap()
    }

    private fun applicationIdOf(game: GameEntity): String? {
        val titleId = game.titleId ?: return null
        return NativeBuildApp.forPlatform(game.platformSlug)?.applicationId(titleId)
            ?: NativeBuildApp.forTitleId(titleId)?.applicationId(titleId)
    }

    private suspend fun switchFamilyPlatformIds(): List<Long> =
        platformDao.getAllPlatforms().filter { NativeBuildApp.isSwitchFamily(it.slug) }.map { it.id }

    private fun SwitchScanEntry.AddOn.toFileRow(gameId: Long): GameFileEntity = addOnRow(gameId, file, category)

    private fun addOnRow(gameId: Long, file: File, category: VariantCategory) = GameFileEntity(
        gameId = gameId,
        fileName = file.name,
        filePath = file.absolutePath,
        category = category.key,
        fileSize = file.length(),
        localPath = file.absolutePath,
        downloadedAt = Instant.ofEpochMilli(file.lastModified())
    )
}
