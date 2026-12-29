package com.nendo.argosy.data.netplay

import com.nendo.argosy.data.emulator.isLaunchableVariantOf
import com.nendo.argosy.data.emulator.mainFileName
import com.nendo.argosy.data.local.dao.GameFileDao
import com.nendo.argosy.data.local.entity.GameEntity
import com.nendo.argosy.data.local.entity.GameFileEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TimeSource

/**
 * The ROM a room is played with. [size] is that of the unpacked ROM, null when the room doesn't say.
 */
data class WantedRom(val hash: String, val title: String, val igdbId: Long?, val size: Long? = null)

sealed interface RomSearchResult {
    /**
     * [variantFileId] is the `game_files` row to launch, null for the game's main file.
     */
    data class Found(val game: GameEntity, val path: String, val variantFileId: Long?) : RomSearchResult
    data object OtherVersion : RomSearchResult
    data object NotFound : RomSearchResult
}

/**
 * The `game_files` row a launch of [game] names to play this file, null for the main file.
 */
fun GameFileEntity.launchIdIn(game: GameEntity): Long? = id.takeIf { isLaunchableVariantOf(game) }

/**
 * Finds a ROM on this device by its content. Files whose hash isn't stored yet are read in the order
 * of how likely they are, for at most [longestReading], and what was learned is kept for the next search.
 * The hash of an arcade set covers one of its files, which related sets share, so there the game has to
 * be the room's by IGDB id too, or by title when one side has no id.
 */
class NetplayRomSearch(
    private val gameFileDao: GameFileDao,
    private val hasher: RomHashProvider,
    private val clock: TimeSource = TimeSource.Monotonic,
    private val longestReading: Duration = 8.seconds
) {
    private class LocalRom(val game: GameEntity, val file: GameFileEntity?, val path: String) {
        var hash: String? = file?.romHashPrefix
        val name = File(path)

        fun found() = RomSearchResult.Found(game, path, file?.launchIdIn(game))
    }

    private data class FileState(val path: String, val size: Long, val changedAt: Long)

    private val hashesWithoutRow = ConcurrentHashMap<FileState, String>()

    suspend fun find(wanted: WantedRom, isPlayable: (platformSlug: String) -> Boolean): RomSearchResult = withContext(Dispatchers.IO) {
        if (wanted.hash.isEmpty()) return@withContext RomSearchResult.NotFound
        val roms = localRoms(isPlayable).filter { it.game.platformSlug !in ROM_SET_PLATFORMS || it.game.isNamedBy(wanted) }
            .map { it to distance(it, wanted) }.sortedBy { it.second }
        roms.map { it.first }.filter { it.hash.equals(wanted.hash, ignoreCase = true) && it.hasSizeOf(wanted) }
            .let { matches -> matches.firstOrNull { it.name.isFile } ?: matches.firstOrNull() }
            ?.let { return@withContext it.found() }

        val startedAt = clock.markNow()
        for ((rom, _) in roms) {
            if (rom.hash != null) continue
            currentCoroutineContext().ensureActive()
            if (startedAt.elapsedNow() >= longestReading) break
            if (!rom.hasSizeOf(wanted)) continue
            rom.hash = read(rom)
            if (rom.hash.equals(wanted.hash, ignoreCase = true)) return@withContext rom.found()
        }
        val hasOtherVersion = roms.any { (rom, distance) -> distance <= SAME_TITLE && (rom.hash != null || wanted.size != null) }
        if (hasOtherVersion) RomSearchResult.OtherVersion else RomSearchResult.NotFound
    }

    private suspend fun localRoms(isPlayable: (String) -> Boolean): List<LocalRom> {
        val slugs = gameFileDao.getPlatformSlugsInUse().filter { it.isEmpty() || isPlayable(it) }
        if (slugs.isEmpty()) return emptyList()
        val files = gameFileDao.getLocalFilesOfPlatforms(slugs).groupBy { it.gameId }
        return gameFileDao.getGamesWithLocalFiles(slugs).flatMap { game ->
            val rows = files[game.id].orEmpty().filter { it.canRunAs(game) }
                .mapNotNull { row -> row.localPath?.let { LocalRom(game, row, it) } }
            val main = game.localPath?.takeIf { path -> path.isNotEmpty() && rows.none { it.path == path } }
            rows + listOfNotNull(main?.let { LocalRom(game, null, it) })
        }
    }

    private fun GameFileEntity.canRunAs(game: GameEntity): Boolean =
        game.localPath == null || game.isMultiDisc || localPath == game.localPath ||
            fileName == game.mainFileName || isLaunchableVariantOf(game)

    private suspend fun read(rom: LocalRom): String? {
        val row = rom.file ?: return readWithoutRow(rom.name)
        return hasher.computeRomHashPrefix(rom.name)?.also { gameFileDao.updateRomHashPrefix(row.id, it) }
    }

    private fun readWithoutRow(file: File): String? {
        val state = FileState(file.path, file.length(), file.lastModified())
        return hashesWithoutRow[state] ?: hasher.computeRomHashPrefix(file)?.also { hashesWithoutRow[state] = it }
    }

    private fun LocalRom.hasSizeOf(wanted: WantedRom): Boolean = wanted.size == null || hasher.romSize(name) == wanted.size

    private fun GameEntity.isNamedBy(wanted: WantedRom): Boolean =
        if (wanted.igdbId != null && igdbId != null) igdbId == wanted.igdbId else title.plain() == wanted.title.plain()

    private fun distance(rom: LocalRom, wanted: WantedRom): Int {
        val title = wanted.title.plain()
        val names = listOf(rom.game.title.plain(), rom.name.nameWithoutExtension.plain())
        return when {
            wanted.igdbId != null && rom.game.igdbId == wanted.igdbId -> SAME_IGDB_ID
            title.isNotEmpty() && names.first() == title -> SAME_TITLE
            names.any { it.isPartOf(title) || title.isPartOf(it) } -> SIMILAR_TITLE
            else -> OTHER_TITLE
        }
    }

    private fun String.plain(): String = lowercase().filter { it.isLetterOrDigit() }

    private fun String.isPartOf(other: String): Boolean = length >= SHORTEST_PART && this in other

    private companion object {
        const val SAME_IGDB_ID = 0
        const val SAME_TITLE = 1
        const val SIMILAR_TITLE = 2
        const val OTHER_TITLE = 3
        const val SHORTEST_PART = 4
        val ROM_SET_PLATFORMS = setOf("arcade", "fbneo", "mame", "neogeo", "cps1", "cps2", "cps3")
    }
}
