package com.nendo.argosy.data.remote.romm

import com.nendo.argosy.data.local.entity.GameEntity
import com.nendo.argosy.data.platform.PlatformDefinitions
import java.io.File

/**
 * The on-disk local game a RomM rom describes. Keys run in [Key] order and the first key that hits
 * decides. Several hits narrow to the one whose file name equals the rom's, or match nothing.
 */
class LocalGameMatcher(localGames: List<GameEntity>) {

    sealed interface Match {
        data class Found(val game: GameEntity, val key: Key) : Match
        data class Ambiguous(val key: Key, val candidates: Int) : Match
        data object None : Match
    }

    enum class Key { SHA1, MD5, CRC, TITLE_ID, FILE_NAME }

    private val byPlatform: Map<String, List<GameEntity>> =
        localGames.filter { it.localPath != null }.groupBy { canonical(it.platformSlug) }

    fun match(rom: RomMRom, platformSlug: String): Match {
        val games = byPlatform[canonical(platformSlug)] ?: return Match.None
        for (key in Key.entries) {
            val hits = games.filter { key.matches(it, rom) }
            if (hits.isEmpty()) continue
            val pick = hits.singleOrNull() ?: hits.filter { Key.FILE_NAME.matches(it, rom) }.singleOrNull()
            return if (pick != null) Match.Found(pick, key) else Match.Ambiguous(key, hits.size)
        }
        return Match.None
    }

    private fun Key.matches(game: GameEntity, rom: RomMRom): Boolean = when (this) {
        Key.SHA1 -> sameText(game.sha1Hash, rom.sha1Hash)
        Key.MD5 -> sameText(game.md5Hash, rom.md5Hash)
        Key.CRC -> sameText(game.crcHash, rom.crcHash) && rom.fileSize > 0 && game.fileSizeBytes == rom.fileSize
        Key.TITLE_ID -> sameText(game.titleId, rom.titleId)
        Key.FILE_NAME -> sameFileName(game.localPath, rom.fileName)
    }

    private fun sameFileName(localPath: String?, romFileName: String?): Boolean {
        if (localPath.isNullOrBlank() || romFileName.isNullOrBlank()) return false
        val file = File(localPath)
        if (file.name == romFileName) return true
        val romIsFolder = romFileName.substringAfterLast('.', "").isEmpty()
        return romIsFolder && file.parentFile?.name == romFileName
    }

    private fun sameText(local: String?, remote: String?): Boolean =
        !local.isNullOrBlank() && !remote.isNullOrBlank() && local.equals(remote, ignoreCase = true)

    private fun canonical(slug: String): String = PlatformDefinitions.getCanonicalSlug(slug)
}
