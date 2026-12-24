package com.nendo.argosy.data.emulator

import com.nendo.argosy.util.DiscSheets

/**
 * Tells the files of one game, a single file or the discs, sheets, tracks and playlist of one disc
 * set, from files that are different versions of a game.
 */
object DiscSets {
    private const val PLAYLIST_EXTENSION = "m3u"
    private val TRACK_EXTENSIONS = setOf("bin", "raw", "wav", "ogg", "img", "sub", "mdf", "sbi", "ecm")
    private val TRACK_MARK = Regex("[ _-]*[(\\[]track[ _-]?\\d+[)\\]]|^track[ _-]?\\d+$", RegexOption.IGNORE_CASE)

    fun isOneGame(fileNames: Collection<String>): Boolean {
        val names = openableNames(fileNames).map(::withoutTrack).distinct()
        if (names.size <= 1) return true
        val numbers = names.mapNotNull(DiscNames::numberOf)
        return numbers.size == names.size &&
            numbers.distinct().size == names.size &&
            names.map(DiscNames::titleBeforeNumber).distinct().size == 1
    }

    fun isPlaylist(fileName: String): Boolean = extensionOf(fileName) == PLAYLIST_EXTENSION

    private fun openableNames(fileNames: Collection<String>): Collection<String> {
        val images = fileNames.filterNot(::isPlaylist).ifEmpty { return fileNames }
        if (images.none(DiscSheets::isLoader)) return images
        return images.filterNot { extensionOf(it) in TRACK_EXTENSIONS }
    }

    private fun withoutTrack(fileName: String): String =
        fileName.substringBeforeLast('.').lowercase().replace(TRACK_MARK, "").trim()

    private fun extensionOf(fileName: String): String = fileName.substringAfterLast('.', "").lowercase()
}
