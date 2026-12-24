package com.nendo.argosy.data.emulator

import com.nendo.argosy.data.sync.VersionFile
import java.io.File

/**
 * Where the built-in player keeps each version's saves and states inside a game's folder: the main
 * file in the folder itself, any other file in `variants/<game_files.id>`.
 */
object VersionFolders {
    const val FOLDER = "variants"

    fun of(base: File, variantFileId: Long?): File =
        if (variantFileId == null) base else File(base, "$FOLDER/$variantFileId")
}

/**
 * The folder the built-in player saves [file] into.
 */
suspend fun BuiltinSaveBase.forVersion(file: VersionFile): String {
    val base = forGame(file.game)
    return if (file.isMain) base else VersionFolders.of(File(base), file.variantFileId).path
}

/**
 * The folder the built-in player keeps the live states of [file] in.
 */
suspend fun LibretroStatePathResolver.liveStateDir(file: VersionFile): File =
    VersionFolders.of(liveStateBaseDir(file.game.id), file.variantFileId)
