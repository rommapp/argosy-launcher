package com.nendo.argosy.data.emulator

import com.nendo.argosy.data.local.dao.GameDao
import com.nendo.argosy.data.local.dao.GameDiscDao
import com.nendo.argosy.data.local.entity.GameEntity
import com.nendo.argosy.data.platform.PlatformDefinitions
import com.nendo.argosy.util.Logger
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

private const val TAG = "TitleIdReader"

/**
 * Reads a game's title id and save id off its own file and stores them on the game.
 */
@Singleton
class TitleIdReader @Inject constructor(
    private val gameDao: GameDao,
    private val gameDiscDao: GameDiscDao,
    private val titleIdExtractor: TitleIdExtractor,
    private val emulatorResolver: EmulatorResolver,
    private val baseRomFileResolver: BaseRomFileResolver
) {
    private val withoutSaveId = ConcurrentHashMap.newKeySet<Pair<Long, String>>()

    /**
     * The file on this device [game]'s ids are read from: the base rom, or the first disc of a
     * multi-disc game. Null when it is not there.
     */
    suspend fun gameFile(game: GameEntity): File? {
        if (game.isMultiDisc) return firstDiscOnDisk(game.id)
        val recorded = File(game.localPath ?: return null)
        if (!recorded.exists()) return null
        return baseRomFileResolver.resolve(game, recorded).takeIf { it.exists() }
    }

    /**
     * Reads the ids from [romFile] and stores them over the ones [game] has. Returns the title id,
     * or null when the file gives none and nothing was stored.
     */
    suspend fun readInto(game: GameEntity, romFile: File): String? {
        val result = read(game, romFile) ?: return null
        Logger.info(TAG, "Extracted title ID for game ${game.id}: ${result.titleId} (saveId=${result.saveId}, fromBinary=${result.fromBinary})")
        gameDao.setTitleAndSaveIdWithLock(game.id, result.titleId, result.saveId, result.fromBinary)
        return result.titleId
    }

    /**
     * [game] with its save id read from its file when none is stored or the stored one lacks its
     * category folder, else [game] unchanged. A title id already stored keeps its value and its
     * lock. A file that gave no better save id is not read again while the process lives.
     */
    suspend fun withSaveId(game: GameEntity): GameEntity {
        val stored = game.saveId.orEmpty()
        if (stored.isNotBlank() && !lacksCategory(game.platformSlug, stored)) return game
        if (!PlatformDefinitions.hasTitleId(game.platformSlug)) return game
        val romFile = gameFile(game) ?: return game
        val attempt = game.id to romFile.path
        if (attempt in withoutSaveId) return game
        val result = read(game, romFile)?.takeIf { it.saveId.isNotBlank() && isFullFormOf(it.saveId, stored) }
        if (result == null) {
            withoutSaveId += attempt
            return game
        }
        Logger.info(TAG, "Filled in the missing save ID for game ${game.id}: ${result.saveId}")
        if (game.titleId.isNullOrBlank()) {
            gameDao.setTitleAndSaveIdWithLock(game.id, result.titleId, result.saveId, result.fromBinary)
            return game.copy(titleId = result.titleId, saveId = result.saveId, titleIdLocked = result.fromBinary)
        }
        gameDao.setSaveId(game.id, result.saveId)
        return game.copy(saveId = result.saveId)
    }

    private fun isFullFormOf(saveId: String, stored: String): Boolean =
        stored.isBlank() || ('/' in saveId && saveId.replace("/", "").endsWith(stored, ignoreCase = true))

    private suspend fun read(game: GameEntity, romFile: File): TitleIdResult? {
        val emulatorPackage = emulatorResolver.getEmulatorPackageForGame(game.id, game.platformId, game.platformSlug)
        val result = titleIdExtractor.extractTitleIdWithSource(romFile, game.platformSlug, emulatorPackage)
        if (result == null) Logger.debug(TAG, "No title ID extracted for game ${game.id} from ${romFile.name}")
        return result
    }

    private suspend fun firstDiscOnDisk(gameId: Long): File? {
        val firstDisc = gameDiscDao.getDiscsForGame(gameId).minByOrNull { it.discNumber } ?: return null
        return firstDisc.localPath?.let(::File)
            ?.takeIf { it.isFile && !it.extension.equals("m3u", ignoreCase = true) }
    }

    companion object {
        private val CATEGORY_PLATFORMS = setOf("wii", "wiiu", "3ds", "n3ds")

        /**
         * Whether [saveId] is missing the category folder that comes before the title on
         * [platformSlug], as in 00010000/524d4345.
         */
        fun lacksCategory(platformSlug: String, saveId: String): Boolean =
            '/' !in saveId && PlatformDefinitions.getCanonicalSlug(platformSlug) in CATEGORY_PLATFORMS
    }
}
