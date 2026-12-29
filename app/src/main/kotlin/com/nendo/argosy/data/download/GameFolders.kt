package com.nendo.argosy.data.download

import com.nendo.argosy.util.FileNames
import java.io.File

object GameFolders {

    const val PLAYLIST_SUFFIX = ".m3u"

    /**
     * The existing directory under [platformDir] named for the first of [names] that has one,
     * under the current or legacy rule, with or without [PLAYLIST_SUFFIX]. With none on disk, the
     * current rule's folder for the first of [names], which must not be empty.
     */
    fun resolve(platformDir: File, names: List<String>): File {
        val candidates = names
            .flatMap { listOf(FileNames.gameFolderName(it), FileNames.legacyGameFolderName(it)) }
            .distinct()
        candidates.forEach { name ->
            File(platformDir, "$name$PLAYLIST_SUFFIX").takeIf(File::isDirectory)?.let { return it }
            File(platformDir, name).takeIf(File::isDirectory)?.let { return it }
        }
        return File(platformDir, FileNames.gameFolderName(names.first()))
    }

    /**
     * The folder the discs of one game share, as [resolve] finds it. A new one drops [disc]'s
     * extension from its name, so it never takes the path of a disc file beside it.
     */
    fun resolveForDisc(platformDir: File, names: List<String>, disc: File): File {
        val existing = resolve(platformDir, names)
        if (existing.isDirectory) return existing
        val extension = ".${disc.extension}"
        return resolve(platformDir, names.map { if (it.endsWith(extension, ignoreCase = true)) it.dropLast(extension.length) else it })
    }
}
