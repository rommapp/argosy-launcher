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
    companion object {
        const val STOCK_ID = "builtin:stock"
        private const val USER_ID_PREFIX = "user:"

        fun newUserId(): String = USER_ID_PREFIX + java.util.UUID.randomUUID()
    }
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
)

/**
 * The profile in effect and the tier that supplied it; a null [tier] means it was picked by hand.
 * [profile] is null for the built-in Stock profile, which holds no values of its own.
 */
data class ResolvedProfile(val tier: ProfileTier?, val profileId: String, val profile: PerformanceProfile?)
