package com.nendo.argosy.data.emulator

import com.nendo.argosy.data.download.ZipExtractor
import com.nendo.argosy.data.local.dao.GameDao
import com.nendo.argosy.data.local.entity.GameEntity
import com.nendo.argosy.data.model.VariantCategory
import com.nendo.argosy.data.platform.PlatformFolderResolver
import com.nendo.argosy.data.storage.RomPathOwners
import com.nendo.argosy.util.Logger
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

private const val TAG = "BaseRomFileResolver"

/**
 * Resolves the file that is the game itself from the path the library recorded for it.
 *
 * A game's local path can land on an update, a dlc or a file inside a content subfolder, and on
 * title id platforms the largest file in the game's folder is the game. Launching and title id
 * extraction share this so they can never read different files for the same game.
 */
@Singleton
class BaseRomFileResolver @Inject constructor(
    private val gameDao: GameDao,
    private val platformFolderResolver: PlatformFolderResolver
) {
    /**
     * The base rom to launch in place of an update or DLC file. The base is stored as the game's
     * path except for a local-library game, whose path is never rewritten. A file another game
     * references is never elected.
     *
     * Title id platforms always re-elect the base, other platforms only when the target is
     * provably update/dlc content, preferring an m3u so multi-disc folders keep their playlist.
     */
    suspend fun resolve(game: GameEntity, romFile: File): File {
        val excluded = game.platformSlug in VariantCategory.TITLE_ID_PLATFORMS
        val parent = romFile.parentFile ?: return romFile
        val inContentSubfolder = parent.name.lowercase() in ZipExtractor.ADDON_FOLDERS
        if (!excluded && !inContentSubfolder && !isUpdateOrDlc(romFile.name)) return romFile
        val gameFolder = if (inContentSubfolder) {
            parent.parentFile ?: return romFile
        } else {
            parent
        }
        if (platformFolderResolver.isPlatformRoot(gameFolder, game.platformId, game.platformSlug)) return romFile
        val owners = RomPathOwners.load(gameDao)
        val candidates = (gameFolder.listFiles()?.filter { it.isFile } ?: return romFile)
            .filterNot { isUpdateOrDlc(it.name) }
            .filterNot { owners.isOwnedByOtherThan(it.absolutePath, game.id) }
        val base = if (excluded) {
            candidates.maxByOrNull { it.length() }
        } else {
            candidates.firstOrNull { it.extension.equals("m3u", ignoreCase = true) }
                ?: candidates.maxByOrNull { it.length() }
        } ?: return romFile
        if (base.absolutePath == romFile.absolutePath) return romFile
        if (game.source.isUserLibrary) {
            Logger.info(TAG, "launching ${base.name} for ${game.title}; its recorded ${romFile.name} stays as chosen")
            return base
        }
        Logger.info(TAG, "redirecting ${romFile.name} -> ${base.name} for ${game.title}")
        gameDao.updateLocalPath(game.id, base.absolutePath, game.source, game.fileOrigin)
        return base
    }

    private fun isUpdateOrDlc(fileName: String): Boolean {
        val stem = fileName.substringBeforeLast('.')
        return UPDATE_DLC_TAG.containsMatchIn(stem) || UPDATE_DLC_SUFFIX.containsMatchIn(stem)
    }

    private companion object {
        val UPDATE_DLC_SUFFIX = Regex("(?i)[ _-]+(update|dlc)([ _-]?\\d+)?$")
        val UPDATE_DLC_TAG = Regex("(?i)\\[(upd|update|dlc)]")
    }
}
