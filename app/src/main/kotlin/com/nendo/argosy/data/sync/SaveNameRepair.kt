package com.nendo.argosy.data.sync

import com.nendo.argosy.data.emulator.BuiltinSaveBase
import com.nendo.argosy.data.emulator.EmulatorRegistry
import com.nendo.argosy.data.emulator.EmulatorResolver
import com.nendo.argosy.data.local.dao.GameDao
import com.nendo.argosy.data.local.dao.SaveSyncDao
import com.nendo.argosy.data.local.dao.getByIdsChunked
import com.nendo.argosy.data.local.entity.GameEntity
import com.nendo.argosy.data.local.entity.othersNamed
import com.nendo.argosy.data.preferences.SyncPreferencesRepository
import com.nendo.argosy.data.storage.FileAccessLayer
import com.nendo.argosy.util.Logger
import com.nendo.argosy.util.runCatchingCancellable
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
 * Disc sets [PlaylistSaveMove] knows go the other way, to the playlist's name.
 */
@Singleton
class SaveNameRepair @Inject constructor(
    private val gameDao: GameDao,
    private val emulatorResolver: EmulatorResolver,
    private val builtinSaveBase: BuiltinSaveBase,
    private val saveUnitResolver: SaveUnitResolver,
    private val playedSaveKeeper: PlayedSaveKeeper,
    private val playlistSaveMove: PlaylistSaveMove,
    private val saveSyncDao: SaveSyncDao,
    private val syncPreferencesRepository: SyncPreferencesRepository,
    private val fal: FileAccessLayer
) {
    private val runMutex = Mutex()
    private val gameMutex = Mutex()
    private var hasRun = false

    /**
     * Settles every downloaded game, once per app start. Later callers wait for the first.
     */
    suspend fun repairOnce(): Unit = withContext(Dispatchers.IO) {
        runMutex.withLock {
            if (hasRun) return@withLock
            val listings = HashMap<String, List<String>>()
            val settled = syncPreferencesRepository.saveNamesSettled()
            gameDao.getByIdsChunked(gameDao.getDownloadedRommGameIds()).filter { it.id !in settled }.forEach { game ->
                gameMutex.withLock {
                    if (game.id !in syncPreferencesRepository.saveNamesSettled()) repairSafely(game, listings)
                }
            }
            hasRun = true
        }
    }

    /**
     * Settles one game. While [repairOnce] runs, this waits for the game it is on, not for the rest.
     */
    suspend fun repair(gameId: Long): Unit = withContext(Dispatchers.IO) {
        gameMutex.withLock {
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
        playlistSaveMove.firstDiscOf(rom)?.let { disc ->
            if (!isBuiltinGame(game) || isNameOfAnotherGame(rom, game)) return
            playlistSaveMove.carry(game, rom, disc, root)
            return settle(game)
        }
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
                playedSaveKeeper.activate(game, played.first())
                playedSaveKeeper.forgetSynced(game)
            }
        }
        settle(game)
    }

    private suspend fun settle(game: GameEntity) {
        saveSyncDao.clearLocalPathsForGame(game.id)
        syncPreferencesRepository.markSaveNameSettled(game.id)
    }

    private suspend fun isBuiltinGame(game: GameEntity): Boolean =
        emulatorResolver.getEmulatorIdForGame(game.id, game.platformId, game.platformSlug) == EmulatorRegistry.BUILTIN_ID

    private suspend fun isNameOfAnotherGame(rom: File, game: GameEntity): Boolean =
        gameDao.getAllRomPathOwners().othersNamed(game.id, rom.nameWithoutExtension).isNotEmpty()

    private fun holdSameBytes(first: String, second: String): Boolean {
        val bytes = fal.readBytes(first) ?: return false
        return fal.readBytes(second)?.contentEquals(bytes) == true
    }

    private companion object {
        const val TAG = "SaveNameRepair"
        val CONTAINER_EXTENSIONS = setOf("zip", "7z", "m3u")
    }
}
