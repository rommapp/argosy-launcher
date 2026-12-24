package com.nendo.argosy.data.sync

/**
 * One version of a game: the game and the file of it whose saves and states are meant. Built by
 * [SaveVersionKeys]. A [romFileId] of [SaveVersionKeys.MAIN_FILE] is the main file, and the
 * queries look up its ID when they run.
 */
data class SaveVersion(
    val gameId: Long,
    val romFileId: Long
) {
    /**
     * What this version is called in file names and preferences. [SaveVersionKeys.mainOf] goes by the
     * game's ID alone, the name everything stored before versions had their own.
     */
    val storageName: String
        get() = if (romFileId == SaveVersionKeys.MAIN_FILE) "$gameId" else "${gameId}_$romFileId"

    companion object {
        /**
         * The version a [storageName] stands for, or null when [name] is not one.
         */
        fun ofStorageName(name: String): SaveVersion? {
            val gameId = name.substringBefore('_').toLongOrNull() ?: return null
            if ('_' !in name) return SaveVersion(gameId, SaveVersionKeys.MAIN_FILE)
            return name.substringAfter('_').toLongOrNull()?.let { SaveVersion(gameId, it) }
        }
    }
}
