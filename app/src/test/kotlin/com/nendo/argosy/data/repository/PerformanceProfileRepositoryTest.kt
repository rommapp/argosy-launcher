package com.nendo.argosy.data.repository

import com.nendo.argosy.data.local.dao.PerformanceProfileDao
import com.nendo.argosy.data.local.entity.AutoTuningGameEntity
import com.nendo.argosy.data.local.entity.PerformanceProfileAssignmentEntity
import com.nendo.argosy.data.model.AutoTuningGame
import com.nendo.argosy.data.local.entity.PerformanceProfileEntity
import com.nendo.argosy.data.model.PerformanceProfile
import com.nendo.argosy.data.model.ProfileScope
import com.nendo.argosy.data.model.ProfileTier
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PerformanceProfileRepositoryTest {

    private val dao = FakePerformanceProfileDao()
    private val repository = PerformanceProfileRepository(dao) { 1_000L }
    private val scope = ProfileScope(gameId = 7, platformSlug = "psx", coreId = "swanstation", emulatorId = null)

    private fun profile(id: String, board: String = "kalama") = PerformanceProfile(
        id = id,
        name = id,
        board = board,
        deviceModel = "Retroid Pocket 6",
        cpuMaxKhz = listOf(1_459_200, 2_054_400, 2_342_400),
        gpuMaxHz = 401_000_000
    )

    private suspend fun saveAll(vararg ids: String) = ids.forEach { repository.saveProfile(profile(it)) }

    @Test
    fun `each tier outranks every tier below it`() = runTest {
        saveAll("game", "core", "platform", "default")
        repository.assign(ProfileTier.DEFAULT, PerformanceProfileRepository.DEFAULT_SCOPE_KEY, "default")
        repository.assign(ProfileTier.PLATFORM, "psx", "platform")
        repository.assign(ProfileTier.CORE, "swanstation", "core")
        repository.assign(ProfileTier.GAME, "7", "game")

        val order = mutableListOf<ProfileTier?>()
        listOf(ProfileTier.GAME to "7", ProfileTier.CORE to "swanstation", ProfileTier.PLATFORM to "psx").forEach { (tier, key) ->
            order += repository.resolve(scope) { true }!!.tier
            repository.assign(tier, key, null)
        }
        order += repository.resolve(scope) { true }!!.tier

        assertEquals(listOf(ProfileTier.GAME, ProfileTier.CORE, ProfileTier.PLATFORM, ProfileTier.DEFAULT), order)
    }

    @Test
    fun `below game resolves what the game would inherit without its own assignment`() = runTest {
        saveAll("game", "platform")
        repository.assign(ProfileTier.PLATFORM, "psx", "platform")
        repository.assign(ProfileTier.GAME, "7", "game")

        val below = repository.resolveBelowGame(scope) { true }

        assertEquals(ProfileTier.PLATFORM to "platform", below!!.tier to below.profileId)
        assertEquals("game", repository.getAssignment(ProfileTier.GAME, "7"))
        assertEquals(ProfileTier.GAME, repository.resolve(scope) { true }!!.tier)
    }

    @Test
    fun `a standalone emulator resolves through the emulator tier`() = runTest {
        saveAll("emu")
        repository.assign(ProfileTier.EMULATOR, "duckstation", "emu")

        val resolved = repository.resolve(scope.copy(coreId = null, emulatorId = "duckstation")) { true }

        assertEquals(ProfileTier.EMULATOR to "emu", resolved!!.tier to resolved.profileId)
        assertNull(repository.resolve(scope) { true })
    }

    @Test
    fun `an unusable or deleted profile falls through to the next tier`() = runTest {
        repository.saveProfile(profile("other", board = "sun"))
        saveAll("gone", "platform")
        repository.assign(ProfileTier.GAME, "7", "other")
        repository.assign(ProfileTier.CORE, "swanstation", "gone")
        repository.assign(ProfileTier.PLATFORM, "psx", "platform")
        repository.deleteProfile("gone")

        val resolved = repository.resolve(scope) { it.board == "kalama" }

        assertEquals("platform", resolved!!.profileId)
        assertNull(dao.assignments.value.firstOrNull { it.profileId == "gone" })
    }

    @Test
    fun `stock resolves without stored values`() = runTest {
        repository.assign(ProfileTier.PLATFORM, "psx", PerformanceProfile.STOCK_ID)

        val resolved = repository.resolve(scope) { false }

        assertEquals(PerformanceProfile.STOCK_ID, resolved!!.profileId)
        assertNull(resolved.profile)
    }

    @Test
    fun `a saved profile round-trips and keeps its first creation time`() = runTest {
        val original = profile("p").copy(
            performanceMode = "HIGH",
            fanMode = 2,
            fanDuty = 25_000,
            refreshRateHz = 60,
            autoTargetFps = 45
        )
        repository.saveProfile(original)
        val laterRepository = PerformanceProfileRepository(dao) { 9_000L }
        laterRepository.saveProfile(original.copy(name = "renamed"))

        assertEquals(original.copy(name = "renamed"), repository.getProfile("p"))
        assertEquals(1_000L, dao.profiles.value.single().createdAt)
    }

    @Test
    fun `a game's Auto tuning round-trips`() = runTest {
        val state = AutoTuningGame(7, enabled = true, targetFps = 60, board = "kalama", fingerprint = "fw", ceilingKey = "stock", memory = "m")
        repository.saveAutoTuning(state)

        assertEquals(state, repository.getAutoTuning(7))
        assertNull(repository.getAutoTuning(8))
    }
}

internal class FakePerformanceProfileDao : PerformanceProfileDao {
    val profiles = MutableStateFlow<List<PerformanceProfileEntity>>(emptyList())
    val assignments = MutableStateFlow<List<PerformanceProfileAssignmentEntity>>(emptyList())

    override fun observeProfiles(): Flow<List<PerformanceProfileEntity>> = profiles.map { it.sortedBy { p -> p.createdAt } }

    override suspend fun getProfile(id: String) = profiles.value.firstOrNull { it.id == id }

    override suspend fun upsertProfile(profile: PerformanceProfileEntity) {
        profiles.value = profiles.value.filterNot { it.id == profile.id } + profile
    }

    override suspend fun deleteProfileRow(id: String) {
        profiles.value = profiles.value.filterNot { it.id == id }
    }

    override suspend fun deleteAssignmentsTo(profileId: String) {
        assignments.value = assignments.value.filterNot { it.profileId == profileId }
    }

    override fun observeAssignments(): Flow<List<PerformanceProfileAssignmentEntity>> = assignments

    override suspend fun getAssignment(tier: String, scopeKey: String) =
        assignments.value.firstOrNull { it.tier == tier && it.scopeKey == scopeKey }

    override suspend fun upsertAssignment(assignment: PerformanceProfileAssignmentEntity) {
        deleteAssignment(assignment.tier, assignment.scopeKey)
        assignments.value = assignments.value + assignment
    }

    override suspend fun deleteAssignment(tier: String, scopeKey: String) {
        assignments.value = assignments.value.filterNot { it.tier == tier && it.scopeKey == scopeKey }
    }

    val autoTuning = mutableMapOf<Long, AutoTuningGameEntity>()

    override suspend fun getAutoTuning(gameId: Long) = autoTuning[gameId]

    override suspend fun upsertAutoTuning(state: AutoTuningGameEntity) {
        autoTuning[state.gameId] = state
    }
}
