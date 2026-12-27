package com.nendo.argosy.data.model

enum class ProfileTier(val token: String) {
    GAME("game"),
    CORE("core"),
    EMULATOR("emulator"),
    PLATFORM("platform"),
    DEFAULT("default")
}

data class PerformanceProfile(
    val id: String,
    val name: String,
    val board: String,
    val deviceModel: String,
    val cpuMaxKhz: List<Int>,
    val gpuMaxHz: Int,
    val performanceMode: String? = null,
    val fanMode: Int? = null,
    val fanDuty: Int? = null,
    val refreshRateHz: Int? = null,
    val autoTargetFps: Int? = null
) {
    val isOwn: Boolean get() = isOwnId(id)

    companion object {
        const val STOCK_ID = "builtin:stock"

        /**
         * A [refreshRateHz] that lets the system choose, where null leaves the rate as it is.
         */
        const val REFRESH_SYSTEM = 0
        private const val USER_ID_PREFIX = "user:"
        private const val OWN_ID_PREFIX = "own:"

        fun newUserId(): String = USER_ID_PREFIX + java.util.UUID.randomUUID()

        /**
         * The id of the unnamed settings kept for one game, core, emulator, platform or all games.
         * No list offers them, and their name is the preset they stand in for or blank.
         */
        fun ownId(tier: ProfileTier, scopeKey: String): String = OWN_ID_PREFIX + tier.token + ":" + scopeKey

        fun isOwnId(id: String): Boolean = id.startsWith(OWN_ID_PREFIX)
    }
}

/**
 * Which settings a running game uses and edits: its own when [thisGame], else the ones it shares.
 * [sharedTier] supplies the shared ones and [sharedName] names it, null for all games.
 */
data class TuningScope(
    val thisGame: Boolean,
    val sharedTier: ProfileTier = ProfileTier.DEFAULT,
    val sharedName: String? = null
) {
    val tier: ProfileTier get() = if (thisGame) ProfileTier.GAME else sharedTier
}

/**
 * A game's Auto tuning. [memory] is the loop's learned state, encoded; it is valid only for the
 * [board], [fingerprint] and [ceilingKey] it was learned under.
 */
data class AutoTuningGame(
    val gameId: Long,
    val enabled: Boolean,
    val targetFps: Int,
    val board: String,
    val fingerprint: String,
    val ceilingKey: String?,
    val memory: String?
)

data class ProfileScope(
    val gameId: Long,
    val platformSlug: String?,
    val coreId: String?,
    val emulatorId: String?
) {
    /**
     * What [tier]'s assignment is keyed by, or null when the tier doesn't apply here.
     */
    fun keyOf(tier: ProfileTier): String? = when (tier) {
        ProfileTier.GAME -> gameId.toString()
        ProfileTier.CORE -> coreId
        ProfileTier.EMULATOR -> emulatorId
        ProfileTier.PLATFORM -> platformSlug
        ProfileTier.DEFAULT -> DEFAULT_KEY
    }

    companion object {
        const val DEFAULT_KEY = ""
    }
}

/**
 * The profile in effect and the tier that supplied it; a null [tier] means it was picked by hand.
 * [profile] is null for the built-in Stock profile, which holds no values of its own.
 */
data class ResolvedProfile(val tier: ProfileTier?, val profileId: String, val profile: PerformanceProfile?)
