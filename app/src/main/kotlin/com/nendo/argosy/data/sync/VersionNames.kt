package com.nendo.argosy.data.sync

/**
 * A downloaded version of a game by the name its file gives it, such as "USA".
 */
data class NamedVersion(
    val version: SaveVersion,
    val variantFileId: Long?,
    val name: String,
    val fileName: String
)

interface VersionNames {
    /**
     * Every downloaded version of a game, the main one first, with names that tell them apart.
     */
    suspend fun of(gameId: Long): List<NamedVersion>

    /**
     * The name of [version], or null while the game has fewer than two downloaded versions.
     */
    suspend fun nameOf(version: SaveVersion): String?

    /**
     * [nameOf] for the version a session runs, null [variantFileId] being the main file.
     */
    suspend fun nameOfSession(gameId: Long, variantFileId: Long?): String?
}
