package com.nendo.argosy.data.emulator

import android.content.Context
import com.nendo.argosy.data.local.dao.GameDao
import com.nendo.argosy.data.local.dao.GameFileDao
import com.nendo.argosy.data.local.dao.StateOwnershipDao
import com.nendo.argosy.data.local.entity.GameEntity
import com.nendo.argosy.util.AppPaths
import com.nendo.argosy.util.Logger
import com.nendo.argosy.util.runCatchingCancellable
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

/**
 * The built-in player's default state folders, one per platform under the libretro states root.
 */
@Singleton
class BuiltinStateFolders @Inject constructor(
    @ApplicationContext private val context: Context,
    private val gameDao: GameDao,
    private val gameFileDao: GameFileDao,
    private val stateOwnershipDao: StateOwnershipDao
) {
    private val mutex = Mutex()
    private val settledGames = mutableSetOf<Long>()

    private val root: File get() = AppPaths.libretroStatesDir(context.filesDir)

    /**
     * [game]'s platform folder, holding any of its states that were still loose in the root. A loose
     * state stays where it is when it is recorded as another game's, when it has no record and a
     * game on another platform shares its name, or when the platform folder already has that slot.
     */
    suspend fun folderFor(game: GameEntity): File = withContext(Dispatchers.IO) {
        val folder = AppPaths.libretroStatesDir(context.filesDir, game.platformSlug)
        mutex.withLock {
            if (settledGames.add(game.id)) {
                runCatchingCancellable {
                    moveLooseStates(game, folder)
                    moveVariantStates(game, folder)
                }.onFailure {
                    settledGames.remove(game.id)
                    Logger.warn(TAG, "Could not settle the state folder of gameId=${game.id}", it)
                }
            }
        }
        folder
    }

    /**
     * Moves every platform's states into [destination], which has no platform folders. When two
     * platforms hold a game of the same name, only the first one's states move.
     */
    suspend fun moveAllInto(destination: File) = withContext(Dispatchers.IO) {
        mutex.withLock {
            val platformOfName = mutableMapOf<String, String>()
            root.walkTopDown().filter { it.isFile }.sortedBy { it.path }.toList().forEach { file ->
                val relative = file.relativeTo(root).path
                val topFolder = relative.substringBefore('/', "")
                val platform = topFolder.takeUnless { it in SHARED_FOLDERS }.orEmpty()
                val target = File(destination, relative.removePrefix("$platform/"))
                val name = "${target.parent}/${baseNameOf(file.name)}".lowercase()
                if (platformOfName.getOrPut(name) { platform } == platform) {
                    place(file, target, replace = true)
                } else {
                    Logger.info(TAG, "Left $relative in place: another platform's game has its name in $destination")
                }
            }
        }
    }

    /**
     * Makes every game look in the root again, for states that were just put there.
     */
    suspend fun forgetSettled() = mutex.withLock { settledGames.clear() }

    private suspend fun moveLooseStates(game: GameEntity, folder: File) {
        val rom = game.localPath?.let(::File) ?: return
        val loose = listOf(root, File(root, LEGACY_CHANNEL_FOLDER)).flatMap { dir ->
            dir.listFiles().orEmpty().filter { it.isFile && STATE_NAME.matches(it.name) }
        }
        if (loose.isEmpty()) return
        val names = ArchiveRomNaming.candidateBaseNames(rom, game.platformSlug, game.isMultiDisc).map { it.lowercase() }
        val named = loose.filter { baseNameOf(it.name).lowercase() in names }
        if (named.isEmpty()) return
        val sharedNames = namesOnOtherPlatforms(game, names)

        for (state in named) {
            val owner = recordedGame(state)
            val isOwn = if (owner != null) owner == game.id else baseNameOf(state.name).lowercase() !in sharedNames
            if (!isOwn) {
                Logger.info(TAG, "Left ${state.name} in the root: not proven to be gameId=${game.id}'s | recorded=$owner")
                continue
            }
            val target = File(folder, state.relativeTo(root).path)
            if (!place(state, target, replace = false)) continue
            SIDE_FILE_EXTENSIONS.forEach { extension ->
                val side = File("${state.path}$extension")
                if (side.isFile) place(side, File("${target.path}$extension"), replace = false)
            }
        }
    }

    private suspend fun moveVariantStates(game: GameEntity, folder: File) {
        val variants = File(root, VARIANTS_FOLDER)
        if (!variants.isDirectory) return
        gameFileDao.getFilesForGame(game.id).forEach { variant ->
            val source = File(variants, variant.id.toString())
            if (source.isDirectory) place(source, File(folder, "$VARIANTS_FOLDER/${variant.id}"), replace = false)
        }
    }

    private suspend fun recordedGame(state: File): Long? =
        stateOwnershipDao.get(state.absolutePath, EmulatorRegistry.BUILTIN_ID)?.gameId

    private suspend fun namesOnOtherPlatforms(game: GameEntity, names: List<String>): Set<String> =
        gameDao.getAllRomPathOwners()
            .filter { it.gameId != game.id }
            .map { it.gameId to File(it.path).nameWithoutExtension.lowercase() }
            .filter { (gameId, name) -> name in names && gameDao.getById(gameId)?.platformSlug != game.platformSlug }
            .map { (_, name) -> name }
            .toSet()

    private suspend fun place(source: File, target: File, replace: Boolean): Boolean {
        if (target.exists() && !replace) {
            Logger.info(TAG, "Left ${source.path} in place: ${target.path} already exists")
            return false
        }
        target.parentFile?.mkdirs()
        val modified = source.lastModified()
        if (!source.renameTo(target)) {
            if (source.isDirectory) return false
            source.copyTo(target, overwrite = replace)
            target.setLastModified(modified)
            source.delete()
        }
        stateOwnershipDao.delete(target.absolutePath, EmulatorRegistry.BUILTIN_ID)
        stateOwnershipDao.relocateStatePaths(source.absolutePath, target.absolutePath)
        return true
    }

    private fun baseNameOf(fileName: String): String =
        STATE_NAME.matchEntire(fileName.removeSideFileExtensions())?.groupValues?.get(1) ?: fileName

    private fun String.removeSideFileExtensions(): String =
        SIDE_FILE_EXTENSIONS.fold(this) { name, extension -> name.removeSuffix(extension) }

    private companion object {
        const val TAG = "BuiltinStateFolders"
        const val VARIANTS_FOLDER = "variants"
        const val LEGACY_CHANNEL_FOLDER = "default"
        val SHARED_FOLDERS = setOf("", VARIANTS_FOLDER, LEGACY_CHANNEL_FOLDER)
        val SIDE_FILE_EXTENSIONS = listOf(".png", ".sram")
        val STATE_NAME = Regex("""^(.+)\.state(?:\d+|\.auto|\.resume|\.q\d+)?$""", RegexOption.IGNORE_CASE)
    }
}
