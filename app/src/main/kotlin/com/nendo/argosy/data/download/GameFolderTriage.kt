package com.nendo.argosy.data.download

import com.nendo.argosy.data.emulator.isNativeBuildFile
import com.nendo.argosy.data.local.dao.DownloadQueueDao
import com.nendo.argosy.data.local.dao.GameDao
import com.nendo.argosy.data.local.dao.GameFileDao
import com.nendo.argosy.data.local.entity.GameEntity
import com.nendo.argosy.data.model.FileOrigin
import com.nendo.argosy.data.platform.PlatformFolderResolver
import com.nendo.argosy.data.storage.GamePathRewriter
import com.nendo.argosy.data.storage.RomPathOwners
import com.nendo.argosy.util.FileNames
import com.nendo.argosy.util.Logger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

private const val TAG = "GameFolderTriage"
private const val NATIVE_BUILD_SEARCH_DEPTH = 2

enum class FolderTriageOutcome { UNCHANGED, RENAMED, MERGED, SKIPPED }

/**
 * Renames one downloaded game's own folder to its [FileNames.gameFolderName] name, or merges it
 * into a native-build folder already carrying that name, and repoints every stored path inside it
 * through [GamePathRewriter.rewriteGameFolder]. A refusal or failure returns
 * [FolderTriageOutcome.SKIPPED] with the folder and every stored path as they were.
 */
@Singleton
class GameFolderTriage @Inject constructor(
    private val gameDao: GameDao,
    private val gameFileDao: GameFileDao,
    private val downloadQueueDao: DownloadQueueDao,
    private val platformFolderResolver: PlatformFolderResolver,
    private val pathRewriter: GamePathRewriter
) {
    /**
     * Conforms every RomM-downloaded game's folder except [running], whose emulator may hold its
     * files open, and returns how many folders were renamed or merged.
     */
    suspend fun conformAll(running: Set<Long>): Int = withContext(Dispatchers.IO) {
        val (held, free) = gameDao.getRommDownloadedGameIds().partition { it in running }
        if (held.isNotEmpty()) Logger.info(TAG, "Leaving the folders of running games $held for a later start")
        free
            .map { conform(it) }
            .count { it == FolderTriageOutcome.RENAMED || it == FolderTriageOutcome.MERGED }
    }

    suspend fun conform(gameId: Long): FolderTriageOutcome = withContext(Dispatchers.IO) {
        try {
            conformOnIo(gameId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Logger.warn(TAG, "Folder triage failed for game $gameId", e)
            FolderTriageOutcome.SKIPPED
        }
    }

    private suspend fun conformOnIo(gameId: Long): FolderTriageOutcome {
        val game = gameDao.getById(gameId) ?: return FolderTriageOutcome.UNCHANGED
        if (game.source.isUserLibrary || game.fileOrigin != FileOrigin.ROMM_DOWNLOAD) {
            return FolderTriageOutcome.UNCHANGED
        }
        val launchPath = game.localPath ?: return FolderTriageOutcome.UNCHANGED
        val sources = sourceNames(game)
        val folder = generateSequence(File(launchPath).parentFile) { it.parentFile }
            .firstOrNull { matchesAnySource(it.name, sources) }
            ?: return FolderTriageOutcome.UNCHANGED
        val conformedName = conformedNameFor(folder.name, sources) ?: return FolderTriageOutcome.UNCHANGED
        val platformDir = folder.parentFile ?: return FolderTriageOutcome.UNCHANGED
        val target = File(platformDir, conformedName)

        refusal(game, folder, platformDir)?.let { reason ->
            Logger.info(TAG, "Leaving ${folder.name} for game $gameId: $reason")
            return FolderTriageOutcome.SKIPPED
        }
        val owners = RomPathOwners.load(gameDao)
        if (owners.isOwnedByOtherThan(folder.absolutePath, gameId)) {
            Logger.info(TAG, "Leaving ${folder.name} for game $gameId: another game's files are inside")
            return FolderTriageOutcome.SKIPPED
        }

        return when {
            !target.exists() -> rename(gameId, folder, target)
            target.isDirectory && holdsNativeBuild(target) && !owners.isOwnedByOtherThan(target.absolutePath, gameId) ->
                merge(gameId, folder, target)
            else -> {
                Logger.info(TAG, "Leaving ${folder.name} for game $gameId: ${target.name} is already taken")
                FolderTriageOutcome.SKIPPED
            }
        }
    }

    private suspend fun sourceNames(game: GameEntity): List<String> {
        val launchTargetName = gameFileDao.getFilesForGame(game.id)
            .firstOrNull { it.isLaunchTarget && it.fileName.contains('.') }
            ?.fileName
        val rommFileName = game.rommFileName?.takeIf { it.isNotBlank() }
        return listOfNotNull(
            launchTargetName,
            rommFileName,
            rommFileName?.substringBeforeLast('.')?.takeIf { it.isNotBlank() },
            game.title,
            game.localPath?.let { File(it).name }
        ).distinct()
    }

    private fun matchesAnySource(folderName: String, sources: List<String>): Boolean {
        val stem = folderName.removeSuffix(GameFolders.PLAYLIST_SUFFIX)
        return sources.any { stem == FileNames.gameFolderName(it) || stem == FileNames.legacyGameFolderName(it) }
    }

    private fun conformedNameFor(folderName: String, sources: List<String>): String? {
        val suffix = if (folderName.endsWith(GameFolders.PLAYLIST_SUFFIX)) GameFolders.PLAYLIST_SUFFIX else ""
        val stem = folderName.removeSuffix(suffix)
        if (sources.any { FileNames.gameFolderName(it) == stem }) return null
        val source = sources.firstOrNull { FileNames.legacyGameFolderName(it) == stem } ?: return null
        return FileNames.gameFolderName(source) + suffix
    }

    private suspend fun refusal(game: GameEntity, folder: File, platformDir: File): String? = when {
        !folder.isDirectory -> "not a folder"
        !platformFolderResolver.isPlatformRoot(platformDir, game.platformId, game.platformSlug) ->
            "not directly inside a platform folder"
        hasDownloadInFlight(game.id) -> "a download for it is in progress"
        holdsNativeBuild(folder) -> "it holds a native build"
        else -> null
    }

    private suspend fun hasDownloadInFlight(gameId: Long): Boolean =
        downloadQueueDao.getAllByGameId(gameId).any { it.state !in SETTLED_DOWNLOAD_STATES }

    private fun holdsNativeBuild(dir: File): Boolean =
        dir.walkTopDown().maxDepth(NATIVE_BUILD_SEARCH_DEPTH).any { it.isFile && isNativeBuildFile(it) }

    private suspend fun rename(gameId: Long, folder: File, target: File): FolderTriageOutcome {
        if (!folder.renameTo(target)) {
            Logger.warn(TAG, "Could not rename ${folder.name} to ${target.name} for game $gameId")
            return FolderTriageOutcome.SKIPPED
        }
        val moves = mutableListOf(folder to target)
        playlistMoveAfterRename(folder, target)?.let { (from, to) ->
            if (from.renameTo(to)) {
                moves += from to to
            } else {
                Logger.warn(TAG, "Could not rename playlist ${from.name} to ${to.name} for game $gameId")
            }
        }
        try {
            pathRewriter.rewriteGameFolder(gameId, moves.map { (from, to) -> from.absolutePath to to.absolutePath })
        } catch (e: CancellationException) {
            undoRenames(moves)
            throw e
        } catch (e: Exception) {
            Logger.warn(TAG, "Path rewrite failed for game $gameId, moving ${target.name} back", e)
            undoRenames(moves)
            return FolderTriageOutcome.SKIPPED
        }
        Logger.info(TAG, "Renamed ${folder.name} to ${target.name} for game $gameId")
        return FolderTriageOutcome.RENAMED
    }

    private fun playlistMoveAfterRename(folder: File, target: File): Pair<File, File>? {
        if (!target.name.endsWith(GameFolders.PLAYLIST_SUFFIX)) return null
        val playlist = File(target, folder.name).takeIf { it.isFile } ?: return null
        val renamed = File(target, target.name)
        return if (renamed.exists()) null else playlist to renamed
    }

    private fun undoRenames(moves: List<Pair<File, File>>) {
        for ((from, to) in moves.asReversed()) {
            if (!to.renameTo(from)) Logger.warn(TAG, "Could not move ${to.absolutePath} back to ${from.absolutePath}")
        }
    }

    private suspend fun merge(gameId: Long, folder: File, target: File): FolderTriageOutcome {
        val plan = folder.walkTopDown()
            .filter { it.isFile }
            .map { it to File(target, it.relativeTo(folder).path) }
            .toList()
        plan.firstOrNull { (_, to) -> to.exists() }?.let { (_, to) ->
            Logger.info(TAG, "Leaving ${folder.name} for game $gameId: ${to.name} already exists in ${target.name}")
            return FolderTriageOutcome.SKIPPED
        }

        val createdDirs = mutableListOf<File>()
        val moved = mutableListOf<Pair<File, File>>()
        for ((from, to) in plan) {
            val parent = to.parentFile
            if (parent != null && !parent.exists()) {
                createdDirs += generateSequence(parent) { it.parentFile }.takeWhile { !it.exists() }.toList().asReversed()
                parent.mkdirs()
            }
            if (!from.renameTo(to)) {
                Logger.warn(TAG, "Could not move ${from.name} into ${target.name} for game $gameId, undoing the merge")
                undoMerge(moved, createdDirs)
                return FolderTriageOutcome.SKIPPED
            }
            moved += from to to
        }

        try {
            pathRewriter.rewriteGameFolder(gameId, listOf(folder.absolutePath to target.absolutePath))
        } catch (e: CancellationException) {
            undoMerge(moved, createdDirs)
            throw e
        } catch (e: Exception) {
            Logger.warn(TAG, "Path rewrite failed for game $gameId, undoing the merge into ${target.name}", e)
            undoMerge(moved, createdDirs)
            return FolderTriageOutcome.SKIPPED
        }
        removeEmptyTree(folder)
        Logger.info(TAG, "Merged ${folder.name} into ${target.name} for game $gameId")
        return FolderTriageOutcome.MERGED
    }

    private fun undoMerge(moved: List<Pair<File, File>>, createdDirs: List<File>) {
        for ((from, to) in moved.asReversed()) {
            from.parentFile?.mkdirs()
            if (!to.renameTo(from)) Logger.warn(TAG, "Could not move ${to.absolutePath} back to ${from.absolutePath}")
        }
        createdDirs.asReversed().forEach { dir -> if (dir.list()?.isEmpty() == true) dir.delete() }
    }

    private fun removeEmptyTree(folder: File) {
        folder.walkBottomUp()
            .filter { it.isDirectory && it.list()?.isEmpty() == true }
            .forEach { it.delete() }
        if (folder.exists()) Logger.warn(TAG, "${folder.absolutePath} kept after the merge; it is not empty")
    }

    private companion object {
        val SETTLED_DOWNLOAD_STATES = setOf(
            DownloadState.COMPLETED.name,
            DownloadState.FAILED.name,
            DownloadState.CANCELLED.name
        )
    }
}
