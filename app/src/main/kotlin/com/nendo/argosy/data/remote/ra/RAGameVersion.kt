package com.nendo.argosy.data.remote.ra

/**
 * RetroAchievements answers the hash of a ROM version it doesn't support with the game's id plus a
 * base, one per reason, as `VirtualGameIdService` in its server code defines them.
 */
object RAGameVersion {
    private const val UNSUPPORTED_BASE = 1_000_000_000L
    private const val REASON_STEP = 100_000_000L
    private const val REASONS = 3

    fun isUnsupported(raGameId: Long): Boolean = raGameId > UNSUPPORTED_BASE

    /**
     * The id of the game itself, for a supported version and an unsupported one alike.
     */
    fun gameIdOf(raGameId: Long): Long =
        if (isUnsupported(raGameId)) raGameId.mod(REASON_STEP) else raGameId

    /**
     * [gameId] and the ids its unsupported versions go by.
     */
    fun idsOf(gameId: Long): List<Long> =
        listOf(gameId) + List(REASONS) { reason -> UNSUPPORTED_BASE + reason * REASON_STEP + gameId }
}
