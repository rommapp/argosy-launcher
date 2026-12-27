package com.nendo.argosy.hardware

import com.nendo.argosy.data.model.PerformanceProfile
import com.nendo.argosy.data.model.ProfileTier
import com.nendo.argosy.data.model.ResolvedProfile
import com.nendo.argosy.data.model.TuningScope
import com.nendo.argosy.data.repository.PerformanceProfileRepository

/**
 * The settings behind All Games and This Game. A game uses its own while it is assigned any, and
 * keeps them stored while it is switched to the shared ones. [SaveTargets] is null outside a game,
 * where only the ones for all games are read and written.
 */
class TuningScopeStore(
    private val profiles: PerformanceProfileRepository,
    private val device: TuningDevice
) {
    suspend fun resolve(targets: SaveTargets?): ResolvedProfile? =
        if (targets == null) profiles.resolveDefault(device::usable) else profiles.resolve(targets.scope, device::usable)

    suspend fun scopeOf(targets: SaveTargets, resolved: ResolvedProfile?): TuningScope {
        val shared = profiles.resolveBelowGame(targets.scope, device::usable)?.tier ?: ProfileTier.DEFAULT
        return TuningScope(
            thisGame = resolved?.tier == ProfileTier.GAME,
            sharedTier = shared,
            sharedName = when (shared) {
                ProfileTier.CORE -> targets.coreName
                ProfileTier.EMULATOR -> targets.emulatorName
                ProfileTier.PLATFORM -> targets.platformName
                ProfileTier.GAME, ProfileTier.DEFAULT -> null
            }
        )
    }

    /**
     * Saves [current] with [change] as [tier]'s own settings and makes them the ones it uses. A
     * preset in use is copied, never changed.
     */
    suspend fun edit(
        targets: SaveTargets?,
        tier: ProfileTier,
        current: ResolvedProfile?,
        change: (PerformanceProfile) -> PerformanceProfile
    ): ResolvedProfile? {
        val key = keyOf(targets, tier) ?: return null
        val own = ownCopy(PerformanceProfile.ownId(tier, key), change(current?.profile ?: stockProfile() ?: return null))
        profiles.saveProfile(own)
        if (profiles.getAssignment(tier, key) != own.id) profiles.assign(tier, key, own.id)
        return ResolvedProfile(tier, own.id, own)
    }

    suspend fun use(targets: SaveTargets?, tier: ProfileTier, profileId: String): Boolean {
        val key = keyOf(targets, tier) ?: return false
        profiles.assign(tier, key, profileId)
        return true
    }

    /**
     * Gives the game back what it had of its own, or a copy of [current] the first time.
     */
    suspend fun switchToGame(targets: SaveTargets, current: ResolvedProfile?) {
        val key = targets.scope.gameId.toString()
        val kept = profiles.getProfile(PerformanceProfile.ownId(ProfileTier.GAME, key))?.takeIf(device::usable)
        if (kept == null) {
            edit(targets, ProfileTier.GAME, current) { it }
            return
        }
        val preset = kept.name.takeIf { name ->
            name == PerformanceProfile.STOCK_ID || profiles.getProfile(name)?.let(device::usable) == true
        }
        profiles.assign(ProfileTier.GAME, key, preset ?: kept.id)
    }

    /**
     * Puts the game on the shared settings, keeping its own for the next [switchToGame].
     */
    suspend fun switchToShared(targets: SaveTargets) {
        val key = targets.scope.gameId.toString()
        val used = profiles.getAssignment(ProfileTier.GAME, key) ?: return
        val ownId = PerformanceProfile.ownId(ProfileTier.GAME, key)
        if (used != ownId) {
            val preset = if (used == PerformanceProfile.STOCK_ID) stockProfile() else profiles.getProfile(used)
            preset?.let { profiles.saveProfile(ownCopy(ownId, it, presetId = used)) }
        }
        profiles.assign(ProfileTier.GAME, key, null)
    }

    suspend fun hasOwn(targets: SaveTargets): Boolean =
        profiles.getProfile(PerformanceProfile.ownId(ProfileTier.GAME, targets.scope.gameId.toString())) != null

    private fun keyOf(targets: SaveTargets?, tier: ProfileTier): String? = when {
        targets != null -> targets.scope.keyOf(tier)
        tier == ProfileTier.DEFAULT -> PerformanceProfileRepository.DEFAULT_SCOPE_KEY
        else -> null
    }

    private fun ownCopy(id: String, profile: PerformanceProfile, presetId: String = "") =
        profile.copy(id = id, name = presetId, board = device.board, deviceModel = device.deviceModel)

    private fun stockProfile(): PerformanceProfile? = device.stock?.let { stock ->
        PerformanceProfile("", "", device.board, device.deviceModel, stock.cpuMaxKhz, stock.gpuMaxHz)
    }
}
