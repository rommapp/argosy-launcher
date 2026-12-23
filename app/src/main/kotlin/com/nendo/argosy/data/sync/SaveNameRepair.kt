package com.nendo.argosy.data.sync

import com.nendo.argosy.data.emulator.BuiltinSaveBase
import com.nendo.argosy.data.emulator.EmulatorRegistry
import com.nendo.argosy.data.emulator.EmulatorResolver
import com.nendo.argosy.data.local.dao.GameDao
import com.nendo.argosy.data.local.dao.SaveSyncDao
import com.nendo.argosy.data.local.dao.SnapshotChannelDao
import com.nendo.argosy.data.local.dao.getByIdsChunked
import com.nendo.argosy.data.local.entity.GameEntity
import com.nendo.argosy.data.preferences.SyncPreferencesRepository
import com.nendo.argosy.data.repository.ActiveSaveRepository
import com.nendo.argosy.data.repository.SaveCacheManager
import com.nendo.argosy.data.storage.FileAccessLayer
import com.nendo.argosy.util.Logger
import com.nendo.argosy.util.runCatchingCancellable
import dagger.Lazy
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Settles built-in saves that sync kept under the name of a zip or playlist while the player
 * wrote them under the file it opened from it. A save only sync had is copied to the player's
 * name. Where both exist and differ, the player's becomes the active save and the game forgets
 * what it last synced, so the next sync asks which to keep. No save file is changed or removed.
 */
@Singleton
class SaveNameRepair @Inject constructor(
    private val gameDao: GameDao,
    private val emulatorResolver: EmulatorResolver,
    private val builtinSaveBase: BuiltinSaveBase,
    private val saveUnitResolver: SaveUnitResolver,
    private val saveCacheManager: Lazy<SaveCacheManager>,
    private val activeSaveRepository: ActiveSaveRepository,
    private val saveSyncDao: SaveSyncDao,
    private val snapshotChannelDao: SnapshotChannelDao,
    private val syncPreferencesRepository: SyncPreferencesRepository,
    private val fal: FileAccessLayer
) {
    private val mutex = Mutex()
    private var hasRun = false

    /**
     * Settles every downloaded game, once per app start. Later callers wait for the first.
     */
    suspend fun repairOnce(): Unit = withContext(Dispatchers.IO) {
        mutex.withLock {
            if (hasRun) return@withLock
            val settled = syncPreferencesRepository.saveNamesSettled()
            val listings = HashMap<String, List<String>>()
            gameDao.getByIdsChunked(gameDao.getDownloadedRommGameIds())
                .filter { it.id !in settled }
                .forEach { game -> repairSafely(game, listings) }
            hasRun = true
        }
    }

    suspend fun repair(gameId: Long): Unit = withContext(Dispatchers.IO) {
        mutex.withLock {
            if (gameId in syncPreferencesRepository.saveNamesSettled()) return@withLock
            gameDao.getById(gameId)?.let { repairSafely(it, HashMap()) }
        }
    }

    private suspend fun repairSafely(game: GameEntity, listings: MutableMap<String, List<String>>) {
        runCatchingCancellable { repair(game, listings) }
            .onFailure { Logger.warn(TAG, "[SaveSync] MIGRATE | gameId=${game.id} save name not settled: ${it.message}") }
    }

    private suspend fun repair(game: GameEntity, listings: MutableMap<String, List<String>>) {
        val rom = game.localPath?.let(::File) ?: return
        if (rom.extension.lowercase() !in CONTAINER_EXTENSIONS) return
        val root = builtinSaveBase.forGame(game)
        val names = listings.getOrPut(root) { fal.listFiles(root).orEmpty().filter { it.isFile }.map { it.name } }
        val syncedPrefix = "${rom.nameWithoutExtension}."
        if (names.none { it.startsWith(syncedPrefix) }) return
        val content = saveUnitResolver.contentNameOf(game, EmulatorRegistry.BUILTIN_ID)?.takeIf { it != rom.name } ?: return
        val playerPrefix = "${File(content).nameWithoutExtension}."
        if (playerPrefix == syncedPrefix || !isBuiltinGame(game) || isNameOfAnotherGame(rom, game)) return

        val layout = saveUnitResolver.layoutFor(game, EmulatorRegistry.BUILTIN_ID, null) ?: return
        val synced = saveUnitResolver.resolve(root, layout, game.platformSlug, rom.name, game, hash = false)
            ?.memberPaths.orEmpty().filter { File(it).name.startsWith(syncedPrefix) }
        if (synced.isEmpty()) return
        val played = saveUnitResolver.resolve(root, layout, game.platformSlug, content, game, hash = false)
            ?.memberPaths.orEmpty().filter { File(it).name.startsWith(playerPrefix) }
        val targets = synced.associateWith { "${File(it).parent}/$playerPrefix${File(it).name.removePrefix(syncedPrefix)}" }

        when {
            played.isEmpty() -> {
                val copied = targets.all { (from, to) -> fal.copyFile(from, to) }
                check(copied) { "could not copy $synced" }
                Logger.info(TAG, "[SaveSync] MIGRATE | gameId=${game.id} copied the synced save to the name the player reads | $targets")
            }
            targets.values.toSet() == played.toSet() && targets.all { (from, to) -> holdSameBytes(from, to) } -> Unit
            else -> {
                Logger.info(TAG, "[SaveSync] MIGRATE | gameId=${game.id} played and synced saves differ, asking at the next sync | played=$played synced=$synced")
                activatePlayed(game, played.first())
                snapshotChannelDao.deleteAllForGame(game.id)
            }
        }
        saveSyncDao.clearLocalPathsForGame(game.id)
        syncPreferencesRepository.markSaveNameSettled(game.id)
    }

    private suspend fun activatePlayed(game: GameEntity, path: String) {
        val active = activeSaveRepository.getActiveRow(game.id)
        if (active?.isHardcore == true) return
        val cached = saveCacheManager.get().cacheCurrentSave(
            gameId = game.id,
            emulatorId = EmulatorRegistry.BUILTIN_ID,
            savePath = path,
            channelName = activeSaveRepository.getActiveChannel(game.id)
        )
        val cacheId = when (cached) {
            is SaveCacheManager.CacheResult.Created -> cached.cacheId
            is SaveCacheManager.CacheResult.Duplicate -> cached.cacheId
            else -> error("could not cache the save at $path")
        }
        activeSaveRepository.activateCache(game.id, cacheId)
    }

    private suspend fun isBuiltinGame(game: GameEntity): Boolean =
        emulatorResolver.getEmulatorIdForGame(game.id, game.platformId, game.platformSlug) == EmulatorRegistry.BUILTIN_ID

    private suspend fun isNameOfAnotherGame(rom: File, game: GameEntity): Boolean =
        gameDao.getAllRomPathOwners().any { it.gameId != game.id && File(it.path).nameWithoutExtension == rom.nameWithoutExtension }

    private fun holdSameBytes(first: String, second: String): Boolean {
        val bytes = fal.readBytes(first) ?: return false
        return fal.readBytes(second)?.contentEquals(bytes) == true
    }

    private companion object {
        const val TAG = "SaveNameRepair"
        val CONTAINER_EXTENSIONS = setOf("zip", "7z", "m3u")
    }
}
