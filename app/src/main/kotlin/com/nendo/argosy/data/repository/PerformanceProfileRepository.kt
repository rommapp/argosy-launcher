package com.nendo.argosy.data.repository

import com.nendo.argosy.data.local.dao.PerformanceProfileDao
import com.nendo.argosy.data.local.entity.AutoTuningGameEntity
import com.nendo.argosy.data.local.entity.PerformanceProfileAssignmentEntity
import com.nendo.argosy.data.model.AutoTuningGame
import com.nendo.argosy.data.local.entity.PerformanceProfileEntity
import com.nendo.argosy.data.model.PerformanceProfile
import com.nendo.argosy.data.model.ProfileScope
import com.nendo.argosy.data.model.ProfileTier
import com.nendo.argosy.data.model.ResolvedProfile
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class PerformanceProfileRepository internal constructor(
    private val dao: PerformanceProfileDao,
    private val clock: () -> Long
) {
    @Inject
    constructor(dao: PerformanceProfileDao) : this(dao, System::currentTimeMillis)

    /**
     * The named profiles. Settings kept for one game or scope are left out.
     */
    val profiles: Flow<List<PerformanceProfile>> =
        dao.observeProfiles().map { rows -> rows.map { it.toModel() }.filterNot { it.isOwn } }

    /**
     * What games with nothing more specific use, or null when nothing is set for all games.
     */
    fun observeDefault(usable: (PerformanceProfile) -> Boolean): Flow<ResolvedProfile?> =
        combine(dao.observeProfiles(), dao.observeAssignments()) { _, _ -> resolveDefault(usable) }

    fun observeAssignment(tier: ProfileTier, scopeKey: String): Flow<String?> =
        dao.observeAssignments().map { rows ->
            rows.firstOrNull { it.tier == tier.token && it.scopeKey == scopeKey }?.profileId
        }

    fun observeTier(tier: ProfileTier): Flow<Map<String, String>> =
        dao.observeAssignments().map { rows ->
            rows.filter { it.tier == tier.token }.associate { it.scopeKey to it.profileId }
        }

    suspend fun getProfile(id: String): PerformanceProfile? = dao.getProfile(id)?.toModel()

    suspend fun saveProfile(profile: PerformanceProfile) {
        val createdAt = dao.getProfile(profile.id)?.createdAt ?: clock()
        dao.upsertProfile(profile.toEntity(createdAt))
    }

    suspend fun deleteProfile(id: String) = dao.deleteProfile(id)

    suspend fun getAutoTuning(gameId: Long): AutoTuningGame? = dao.getAutoTuning(gameId)?.let {
        AutoTuningGame(it.gameId, it.enabled, it.targetFps, it.board, it.fingerprint, it.ceilingKey, it.memory)
    }

    suspend fun saveAutoTuning(state: AutoTuningGame) = dao.upsertAutoTuning(
        AutoTuningGameEntity(
            gameId = state.gameId,
            enabled = state.enabled,
            targetFps = state.targetFps,
            board = state.board,
            fingerprint = state.fingerprint,
            ceilingKey = state.ceilingKey,
            memory = state.memory,
            updatedAt = clock()
        )
    )

    suspend fun assign(tier: ProfileTier, scopeKey: String, profileId: String?) {
        if (profileId == null) {
            dao.deleteAssignment(tier.token, scopeKey)
        } else {
            dao.upsertAssignment(PerformanceProfileAssignmentEntity(tier.token, scopeKey, profileId))
        }
    }

    suspend fun getAssignment(tier: ProfileTier, scopeKey: String): String? =
        dao.getAssignment(tier.token, scopeKey)?.profileId

    /**
     * The most specific assignment for [scope] whose profile still exists and passes [usable]. An
     * assignment to a deleted or unusable profile falls through to the next tier.
     */
    suspend fun resolve(scope: ProfileScope, usable: (PerformanceProfile) -> Boolean): ResolvedProfile? =
        resolveFrom(scopeKeys(scope), usable)

    /**
     * What [scope]'s game would run without its own assignment: [resolve] from the tier below Game.
     */
    suspend fun resolveBelowGame(scope: ProfileScope, usable: (PerformanceProfile) -> Boolean): ResolvedProfile? =
        resolveFrom(scopeKeys(scope).filterNot { it.first == ProfileTier.GAME }, usable)

    suspend fun resolveDefault(usable: (PerformanceProfile) -> Boolean): ResolvedProfile? =
        resolveFrom(listOf(ProfileTier.DEFAULT to DEFAULT_SCOPE_KEY), usable)

    private suspend fun resolveFrom(
        keys: List<Pair<ProfileTier, String>>,
        usable: (PerformanceProfile) -> Boolean
    ): ResolvedProfile? {
        for ((tier, key) in keys) {
            val assignment = dao.getAssignment(tier.token, key) ?: continue
            if (assignment.profileId == PerformanceProfile.STOCK_ID) {
                return ResolvedProfile(tier, assignment.profileId, null)
            }
            val profile = getProfile(assignment.profileId)?.takeIf(usable) ?: continue
            return ResolvedProfile(tier, profile.id, profile)
        }
        return null
    }

    private fun scopeKeys(scope: ProfileScope): List<Pair<ProfileTier, String>> =
        ProfileTier.entries.mapNotNull { tier -> scope.keyOf(tier)?.let { tier to it } }

    companion object {
        const val DEFAULT_SCOPE_KEY = ProfileScope.DEFAULT_KEY
        private const val LIST_SEPARATOR = " "

        private fun PerformanceProfileEntity.toModel() = PerformanceProfile(
            id = id,
            name = name,
            board = board,
            deviceModel = deviceModel,
            cpuMaxKhz = cpuMaxKhz.split(LIST_SEPARATOR).mapNotNull { it.toIntOrNull() },
            gpuMaxHz = gpuMaxHz,
            performanceMode = performanceMode,
            fanMode = fanMode,
            fanDuty = fanDuty,
            refreshRateHz = refreshRateHz,
            autoTargetFps = autoTargetFps
        )

        private fun PerformanceProfile.toEntity(createdAt: Long) = PerformanceProfileEntity(
            id = id,
            name = name,
            board = board,
            deviceModel = deviceModel,
            cpuMaxKhz = cpuMaxKhz.joinToString(LIST_SEPARATOR),
            gpuMaxHz = gpuMaxHz,
            performanceMode = performanceMode,
            fanMode = fanMode,
            fanDuty = fanDuty,
            refreshRateHz = refreshRateHz,
            autoTargetFps = autoTargetFps,
            createdAt = createdAt
        )
    }
}
