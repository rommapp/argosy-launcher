package com.nendo.argosy.hardware

import com.nendo.argosy.data.emulator.ActiveSession
import com.nendo.argosy.data.emulator.EmulatorRegistry
import com.nendo.argosy.data.emulator.PlaySessionTracker
import com.nendo.argosy.data.local.dao.GameDao
import com.nendo.argosy.data.local.dao.PlatformDao
import com.nendo.argosy.data.model.PerformanceProfile
import com.nendo.argosy.data.model.ProfileScope
import com.nendo.argosy.data.model.ProfileTier
import com.nendo.argosy.libretro.LibretroCoreRegistry
import kotlinx.coroutines.flow.update
import com.nendo.argosy.data.model.ResolvedProfile
import com.nendo.argosy.data.preferences.PerformancePreferencesRepository
import com.nendo.argosy.data.repository.PerformanceProfileRepository
import com.nendo.argosy.util.Logger
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.Instant
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Applies the profile a play session resolves to when the session starts and puts the device back
 * when it ends. Holds the replaced device state in preferences from apply until restore, and
 * restores a held state at the next start.
 */
@Singleton
class PerformanceProfileSession internal constructor(
    private val sessions: Flow<ActiveSession?>,
    private val targetsOf: suspend (ActiveSession) -> SaveTargets,
    private val profiles: PerformanceProfileRepository,
    private val preferences: PerformancePreferencesRepository,
    private val device: TuningDevice,
    private val dispatcher: CoroutineDispatcher,
    private val newId: () -> String = PerformanceProfile::newUserId
) : PerformanceTuningControls {
    @Inject
    constructor(
        tracker: PlaySessionTracker,
        gameDao: GameDao,
        platformDao: PlatformDao,
        profiles: PerformanceProfileRepository,
        preferences: PerformancePreferencesRepository,
        device: DeviceTuning
    ) : this(
        tracker.activeSession,
        { session ->
            val game = gameDao.getById(session.gameId)
            val core = session.coreName
            val emulator = if (core == null) EmulatorRegistry.getByPackage(session.emulatorPackage) else null
            SaveTargets(
                scope = ProfileScope(session.gameId, game?.platformSlug, core, emulator?.id),
                gameTitle = game?.title,
                coreName = core?.let { LibretroCoreRegistry.getCoreById(it)?.displayName ?: it },
                emulatorName = emulator?.displayName,
                platformName = game?.platformId?.let { platformDao.getById(it)?.name }
            )
        },
        profiles,
        preferences,
        device,
        Dispatchers.IO.limitedParallelism(1)
    )

    private val _targets = MutableStateFlow<SaveTargets?>(null)
    override val saveTargets: StateFlow<SaveTargets?> = _targets.asStateFlow()

    private val _active = MutableStateFlow<ResolvedProfile?>(null)
    val active: StateFlow<ResolvedProfile?> = _active.asStateFlow()

    private val _live = MutableStateFlow<ClockLimits?>(null)

    internal val live: StateFlow<ClockLimits?> = _live.asStateFlow()

    override val panel: Flow<TuningPanel?> = combine(
        preferences.performanceTuning,
        _active,
        _live,
        profiles.profiles
    ) { tuning, active, live, saved ->
        if (!tuning || !device.canTune) return@combine null
        val steps = device.steps ?: return@combine null
        val stock = device.stock ?: return@combine null
        TuningPanel(steps, stock, live ?: stock, active, saved.filter(device::usable))
    }.flowOn(dispatcher)

    fun start(scope: CoroutineScope) {
        scope.launch(dispatcher) {
            Logger.debug(TAG, "watching play sessions")
            sessions
                .map { session -> session?.takeUnless { it.isStream }?.let { SessionKey(it.startTime, it) } }
                .distinctUntilChanged { old, new -> old?.startTime == new?.startTime }
                .collect { key ->
                    if (key == null) {
                        _targets.value = null
                        restore()
                    } else {
                        val targets = targetsOf(key.session)
                        _targets.value = targets
                        apply(key.session.gameId, targets.scope)
                    }
                }
        }
        scope.launch(dispatcher) {
            preferences.performanceTuning
                .distinctUntilChanged()
                .collect { on -> if (!on) restore() }
        }
    }

    private suspend fun apply(gameId: Long, scope: ProfileScope) {
        if (!preferences.performanceTuning.first()) return
        if (!device.canTune) {
            Logger.debug(TAG, "gameId=$gameId | device cannot write clock limits")
            return
        }
        val resolved = profiles.resolve(scope, device::usable)
        if (resolved == null) {
            Logger.debug(TAG, "gameId=$gameId | no usable profile for $scope")
            return
        }
        if (write(resolved)) {
            Logger.debug(TAG, "gameId=$gameId | applied ${resolved.profileId} from ${resolved.tier}")
        } else {
            Logger.warn(TAG, "gameId=$gameId | ${resolved.profileId} from ${resolved.tier} did not fully apply")
        }
    }

    override suspend fun saveAsNew(name: String): Boolean = withContext(dispatcher) {
        if (!device.canTune) return@withContext false
        val limits = _live.value ?: device.stock ?: return@withContext false
        val before = _active.value
        val profile = captured(newId(), name, limits)
        profiles.saveProfile(profile)
        _active.update { now -> if (now == before) ResolvedProfile(null, profile.id, profile) else now }
        true
    }

    override suspend fun updateActive(): Boolean = withContext(dispatcher) {
        val current = _active.value?.profile ?: return@withContext false
        val limits = _live.value ?: device.stock ?: return@withContext false
        val profile = captured(current.id, current.name, limits)
        profiles.saveProfile(profile)
        _active.update { now -> now?.takeIf { it.profileId == current.id }?.copy(profile = profile) ?: now }
        true
    }

    override suspend fun assignActive(tier: ProfileTier): Boolean = withContext(dispatcher) {
        val active = _active.value ?: return@withContext false
        val scope = _targets.value?.scope ?: return@withContext false
        val key = when (tier) {
            ProfileTier.GAME -> scope.gameId.toString()
            ProfileTier.CORE -> scope.coreId
            ProfileTier.EMULATOR -> scope.emulatorId
            ProfileTier.PLATFORM -> scope.platformSlug
            ProfileTier.DEFAULT -> PerformanceProfileRepository.DEFAULT_SCOPE_KEY
        } ?: return@withContext false
        profiles.assign(tier, key, active.profileId)
        _active.update { current -> current?.takeIf { it.profileId == active.profileId }?.copy(tier = tier) ?: current }
        true
    }

    private fun captured(id: String, name: String, limits: ClockLimits): PerformanceProfile {
        val base = device.snapshot()
        return PerformanceProfile(
            id = id,
            name = name,
            board = device.board,
            deviceModel = device.deviceModel,
            cpuMaxKhz = limits.cpuMaxKhz,
            gpuMaxHz = limits.gpuMaxHz,
            performanceMode = base.performanceMode,
            fanMode = base.fanMode,
            fanDuty = base.fanDuty,
            refreshRateHz = base.refreshRateHz
        )
    }

    /**
     * Applies [profileId] picked by hand. False when the profile is gone or made on other hardware,
     * the device cannot write limits, or the write fails.
     */
    override suspend fun pick(profileId: String): Boolean = withContext(dispatcher) {
        if (!device.canTune) return@withContext false
        val resolved = if (profileId == PerformanceProfile.STOCK_ID) {
            ResolvedProfile(null, profileId, null)
        } else {
            val profile = profiles.getProfile(profileId)?.takeIf(device::usable) ?: return@withContext false
            ResolvedProfile(null, profile.id, profile)
        }
        write(resolved)
    }

    /**
     * Writes [limits] live without changing the active profile.
     */
    override suspend fun setLimits(limits: ClockLimits): Boolean = withContext(dispatcher) {
        if (!device.canTune) return@withContext false
        keepRestorePoint()
        val applied = device.applyLimits(limits)
        if (applied) _live.value = limits
        applied
    }

    private suspend fun write(resolved: ResolvedProfile): Boolean {
        keepRestorePoint()
        val profile = resolved.profile
        val applied = if (profile != null) device.applyProfile(profile) else device.clearLimits()
        _active.value = resolved
        _live.value = profile?.limits ?: device.stock
        return applied
    }

    /**
     * Puts the device back after tune testing outside a game; a running play session keeps what
     * was applied until it ends.
     */
    suspend fun restoreIfIdle() = withContext(dispatcher) {
        if (_targets.value == null) restore()
    }

    private suspend fun keepRestorePoint() {
        if (preferences.getTuningRestorePoint() == null) preferences.setTuningRestorePoint(device.snapshot())
    }

    private suspend fun restore() {
        _active.value = null
        _live.value = null
        val point = preferences.getTuningRestorePoint() ?: return
        if (!device.restore(point)) {
            Logger.warn(TAG, "clock limits did not return to stock; keeping the restore point for the next try")
            return
        }
        preferences.setTuningRestorePoint(null)
    }

    private data class SessionKey(val startTime: Instant, val session: ActiveSession)

    private companion object {
        const val TAG = "PerformanceProfileSession"
    }
}
