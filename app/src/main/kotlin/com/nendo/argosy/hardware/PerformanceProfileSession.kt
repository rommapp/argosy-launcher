package com.nendo.argosy.hardware

import android.content.Context
import com.nendo.argosy.data.emulator.ActiveSession
import com.nendo.argosy.data.model.AutoTuningGame
import com.nendo.argosy.hardware.autotune.AutoTuneMemory
import com.nendo.argosy.hardware.autotune.AutoTuneMemoryCodec
import com.nendo.argosy.hardware.autotune.AutoTuningRun
import com.nendo.argosy.hardware.autotune.TuningProbe
import com.nendo.argosy.hardware.autotune.TuningSampler
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Job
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
    private val samplerFor: (List<List<Int>>) -> TuningSampler,
    private val autoDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val clock: () -> Long = System::currentTimeMillis,
    private val newId: () -> String = PerformanceProfile::newUserId
) : PerformanceTuningControls {
    @Inject
    constructor(
        @ApplicationContext context: Context,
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
        Dispatchers.IO.limitedParallelism(1),
        { groups -> TuningProbe(context, groups) }
    )

    private val _targets = MutableStateFlow<SaveTargets?>(null)
    override val saveTargets: StateFlow<SaveTargets?> = _targets.asStateFlow()

    private val _active = MutableStateFlow<ResolvedProfile?>(null)
    val active: StateFlow<ResolvedProfile?> = _active.asStateFlow()

    private val _live = MutableStateFlow<ClockLimits?>(null)

    internal val live: StateFlow<ClockLimits?> = _live.asStateFlow()

    private val _auto = MutableStateFlow<AutoPanel?>(null)
    private var session: ActiveSession? = null
    private var runScope: CoroutineScope? = null
    private var autoRun: AutoTuningRun? = null
    private var autoJob: Job? = null
    private var autoCeilingKey: String? = null
    private var fadePending = false
    private var reportedContent: Pair<Long, Int?>? = null
    private var menuPaused = false

    override val panel: Flow<TuningPanel?> = combine(
        preferences.performanceTuning,
        _active,
        _live,
        profiles.profiles,
        _auto
    ) { tuning, active, live, saved, auto ->
        if (!tuning || !device.canTune) return@combine null
        val steps = device.steps ?: return@combine null
        val stock = device.stock ?: return@combine null
        TuningPanel(steps, stock, live ?: stock, active, saved.filter(device::usable), auto)
    }.flowOn(dispatcher)

    fun start(scope: CoroutineScope) {
        runScope = scope
        scope.launch(dispatcher) {
            Logger.debug(TAG, "watching play sessions")
            sessions
                .map { session -> session?.takeUnless { it.isStream }?.let { SessionKey(it.startTime, it) } }
                .distinctUntilChanged { old, new -> old?.startTime == new?.startTime }
                .collect { key ->
                    if (key == null) {
                        session = null
                        reportedContent = null
                        menuPaused = false
                        _targets.value = null
                        restore()
                    } else {
                        session = key.session
                        val targets = targetsOf(key.session)
                        _targets.value = targets
                        apply(key.session.gameId, targets.scope)
                        resumeAuto(key.session.gameId)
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
        val limits = savedLimits() ?: return@withContext false
        val before = _active.value
        val profile = captured(newId(), name, limits)
        profiles.saveProfile(profile)
        _active.update { now -> if (now == before) ResolvedProfile(null, profile.id, profile) else now }
        true
    }

    override suspend fun updateActive(): Boolean = withContext(dispatcher) {
        val current = _active.value?.profile ?: return@withContext false
        val limits = savedLimits() ?: return@withContext false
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

    override suspend fun setAuto(enabled: Boolean): Boolean = withContext(dispatcher) {
        val current = _auto.value ?: return@withContext false
        if (current.enabled == enabled) return@withContext true
        _auto.value = current.copy(enabled = enabled)
        if (enabled) {
            startAuto()
        } else {
            stopAuto()
            writeCeiling()
            persistAuto(null, replaceMemory = false)
            true
        }
    }

    override suspend fun setAutoTarget(fps: Int): Boolean = withContext(dispatcher) {
        val current = _auto.value ?: return@withContext false
        if (current.targetFps == fps) return@withContext true
        _auto.value = current.copy(targetFps = fps)
        if (!current.enabled) {
            persistAuto(null, replaceMemory = false)
            return@withContext true
        }
        stopAuto()
        startAuto()
    }

    /**
     * Records the frame rate [gameId]'s emulator presents, or null when it sets no bound, and
     * caps Auto's targets at it. A target above the cap drops to the highest one under it.
     */
    suspend fun reportContentFps(gameId: Long, fps: Int?) = withContext(dispatcher) {
        reportedContent = gameId to fps
        if (session?.gameId != gameId) return@withContext
        val panel = _auto.value?.copy(contentFps = fps) ?: return@withContext
        _auto.value = panel
        val capped = panel.targets.last()
        if (panel.targetFps > panel.maxTargetFps) setAutoTarget(capped)
    }

    /**
     * Holds Auto while [gameId] is paused behind a menu and lets it continue once the game runs.
     */
    suspend fun reportMenuPause(gameId: Long, paused: Boolean) = withContext(dispatcher) {
        if (session?.gameId != gameId) return@withContext
        menuPaused = paused
        autoRun?.frozen = paused
    }

    private suspend fun resumeAuto(gameId: Long) {
        if (!preferences.performanceTuning.first() || !device.canTune) return
        val saved = profiles.getAutoTuning(gameId)
        val profileTarget = _active.value?.profile?.autoTargetFps
        fadePending = true
        val panel = AutoPanel(
            enabled = saved?.enabled ?: (profileTarget != null),
            targetFps = saved?.targetFps ?: profileTarget ?: AutoPanel.DEFAULT_TARGET_FPS,
            contentFps = reportedContent?.takeIf { it.first == gameId }?.second
        )
        _auto.value = if (panel.targetFps > panel.maxTargetFps) panel.copy(targetFps = panel.targets.last()) else panel
        if (_auto.value?.enabled == true) startAuto()
    }

    private suspend fun startAuto(): Boolean {
        val panel = _auto.value ?: return false
        val gameId = _targets.value?.scope?.gameId ?: return false
        val running = session ?: return false
        val scope = runScope ?: return false
        val steps = device.steps ?: return false
        val ceiling = autoCeiling() ?: return false
        val key = AutoTuningRun.ceilingKey(_active.value?.profileId ?: PerformanceProfile.STOCK_ID, ceiling)
        val memory = profiles.getAutoTuning(gameId)
            ?.takeIf {
                it.board == device.board && it.fingerprint == device.fingerprint &&
                    it.ceilingKey == key && it.targetFps == panel.targetFps
            }
            ?.memory
            ?.let(AutoTuneMemoryCodec::decode)
            ?.let { if (fadePending) it.faded() else it }
        fadePending = false
        keepRestorePoint()
        val run = AutoTuningRun(
            steps = steps,
            ceiling = ceiling,
            targetFps = panel.targetFps,
            memory = memory,
            sampler = samplerFor(steps.cpuGroups.map { it.cpus }),
            windowMatches = gameWindow(running),
            write = { limits -> device.applyLimits(limits).also { if (it) _live.value = limits } },
            clock = clock
        )
        run.frozen = menuPaused
        autoRun = run
        autoCeilingKey = key
        persistAuto(memory, replaceMemory = true)
        autoJob = scope.launch(autoDispatcher) {
            launch { run.status.collect { status -> _auto.update { it?.copy(status = status) } } }
            run.run { learned ->
                scope.launch(dispatcher) { if (autoRun === run) persistAuto(learned, replaceMemory = true) }
            }
        }
        Logger.debug(TAG, "gameId=$gameId | Auto holding ${panel.targetFps} fps under $key, memory=${memory != null}")
        return true
    }

    private suspend fun stopAuto() {
        val run = autoRun ?: return
        autoJob?.cancel()
        autoJob = null
        autoRun = null
        persistAuto(run.memory(), replaceMemory = true)
        autoCeilingKey = null
    }

    private suspend fun persistAuto(memory: AutoTuneMemory?, replaceMemory: Boolean) {
        val panel = _auto.value ?: return
        val gameId = _targets.value?.scope?.gameId ?: return
        val existing = profiles.getAutoTuning(gameId)
        profiles.saveAutoTuning(
            AutoTuningGame(
                gameId = gameId,
                enabled = panel.enabled,
                targetFps = panel.targetFps,
                board = device.board,
                fingerprint = device.fingerprint,
                ceilingKey = if (replaceMemory) autoCeilingKey else existing?.ceilingKey,
                memory = if (replaceMemory) memory?.let(AutoTuneMemoryCodec::encode) else existing?.memory
            )
        )
    }

    private fun autoCeiling(): ClockLimits? = _active.value?.profile?.limits ?: device.stock

    private fun writeCeiling() {
        val ceiling = autoCeiling() ?: return
        if (device.applyLimits(ceiling)) _live.value = ceiling
    }

    private fun gameWindow(session: ActiveSession): (String) -> Boolean =
        if (session.emulatorPackage == EmulatorRegistry.BUILTIN_PACKAGE) {
            { window -> BUILTIN_GAME_WINDOW in window }
        } else {
            { window -> window.startsWith(session.emulatorPackage + "/") }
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
            refreshRateHz = base.refreshRateHz,
            autoTargetFps = _auto.value?.takeIf { it.enabled }?.targetFps
        )
    }

    private fun savedLimits(): ClockLimits? =
        if (_auto.value?.enabled == true) autoCeiling() else _live.value ?: device.stock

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
        val written = write(resolved)
        if (_auto.value?.enabled == true) {
            stopAuto()
            startAuto()
        }
        written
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
        stopAuto()
        _auto.value = null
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
        const val BUILTIN_GAME_WINDOW = "libretro.slot.LibretroSlot"
    }
}
