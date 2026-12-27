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
import com.nendo.argosy.data.model.TuningScope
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
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.time.Instant
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Applies the settings a play session resolves to when it starts, saves what the panel changes, and
 * puts the device back when it ends. Holds the replaced device state in preferences from apply
 * until restore, and restores a held state at the next start.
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

    private val store = TuningScopeStore(profiles, device)
    private val changes = Mutex()

    private val _targets = MutableStateFlow<SaveTargets?>(null)
    override val saveTargets: StateFlow<SaveTargets?> = _targets.asStateFlow()

    private val _active = MutableStateFlow<ResolvedProfile?>(null)
    val active: StateFlow<ResolvedProfile?> = _active.asStateFlow()

    private val _live = MutableStateFlow<ClockLimits?>(null)

    internal val live: StateFlow<ClockLimits?> = _live.asStateFlow()

    private val _scope = MutableStateFlow<TuningScope?>(null)

    private val _auto = MutableStateFlow<AutoPanel?>(null)
    private var session: ActiveSession? = null
    private var runScope: CoroutineScope? = null
    private var autoRun: AutoTuningRun? = null
    private var autoJob: Job? = null
    private var autoCeilingKey: String? = null
    private var fadePending = false
    private var reportedContent: Pair<Long, Int?>? = null
    private var menuPaused = false

    private data class InUse(val profile: ResolvedProfile?, val live: ClockLimits?, val scope: TuningScope?)

    private val inUse: Flow<InUse> = combine(
        _active,
        _live,
        _scope,
        profiles.observeDefault(device::usable)
    ) { active, live, scope, default ->
        val profile = active ?: default.takeIf { scope == null }
        InUse(profile, live ?: profile?.profile?.limits, scope)
    }

    override val panel: Flow<TuningPanel?> = combine(
        preferences.performanceTuning,
        inUse,
        profiles.profiles,
        _auto
    ) { tuning, used, saved, auto ->
        if (!tuning || !device.canTune) return@combine null
        val steps = device.steps ?: return@combine null
        val stock = device.stock ?: return@combine null
        TuningPanel(steps, stock, used.live ?: stock, used.profile, saved.filter(device::usable), auto, used.scope)
    }.flowOn(dispatcher)

    fun start(scope: CoroutineScope) {
        runScope = scope
        scope.launch(dispatcher) {
            Logger.debug(TAG, "watching play sessions")
            sessions
                .map { session -> session?.takeUnless { it.isStream }?.let { SessionKey(it.startTime, it) } }
                .distinctUntilChanged { old, new -> old?.startTime == new?.startTime }
                .collect { key -> changes.withLock { if (key == null) end() else begin(key.session) } }
        }
        scope.launch(dispatcher) {
            preferences.performanceTuning
                .distinctUntilChanged()
                .collect { on -> changes.withLock { if (on) applyToRunningGame() else restore() } }
        }
    }

    private suspend fun applyToRunningGame() {
        val targets = _targets.value?.takeIf { _scope.value == null } ?: return
        apply(targets)
        resumeAuto(targets, fade = false)
    }

    private suspend fun begin(started: ActiveSession) {
        if (session != null) restore()
        session = started
        val targets = targetsOf(started)
        _targets.value = targets
        apply(targets)
        resumeAuto(targets, fade = true)
    }

    private suspend fun end() {
        session = null
        reportedContent = null
        menuPaused = false
        restore()
        _targets.value = null
    }

    private suspend fun <T> change(block: suspend () -> T): T = withContext(dispatcher) { changes.withLock { block() } }

    private suspend fun apply(targets: SaveTargets) {
        val gameId = targets.scope.gameId
        if (!preferences.performanceTuning.first()) return
        if (!device.canTune) {
            Logger.debug(TAG, "gameId=$gameId | device cannot write clock limits")
            return
        }
        val resolved = store.resolve(targets).let { withAutoFromBefore(targets, it) ?: it }
        _scope.value = store.scopeOf(targets, resolved)
        if (resolved == null) {
            Logger.debug(TAG, "gameId=$gameId | nothing set for ${targets.scope}")
            return
        }
        if (write(resolved)) {
            Logger.debug(TAG, "gameId=$gameId | applied ${resolved.profileId} from ${resolved.tier}")
        } else {
            Logger.warn(TAG, "gameId=$gameId | ${resolved.profileId} from ${resolved.tier} did not fully apply")
        }
    }

    private suspend fun withAutoFromBefore(targets: SaveTargets, resolved: ResolvedProfile?): ResolvedProfile? {
        val remembered = profiles.getAutoTuning(targets.scope.gameId)?.takeIf { it.enabled } ?: return null
        if (resolved?.profile?.autoTargetFps != null || store.hasOwn(targets)) return null
        return store.edit(targets, ProfileTier.GAME, resolved) { it.copy(autoTargetFps = remembered.targetFps) }
    }

    override suspend fun setThisGame(enabled: Boolean): Boolean = change {
        val targets = _targets.value ?: return@change false
        val scope = _scope.value ?: return@change false
        if (scope.thisGame == enabled) return@change true
        stopAuto()
        if (enabled) store.switchToGame(targets, _active.value) else store.switchToShared(targets)
        preferences.getTuningRestorePoint()?.let { device.restore(it) }
        _active.value = null
        _live.value = null
        apply(targets)
        resumeAuto(targets, fade = false)
        true
    }

    private suspend fun edit(change: (PerformanceProfile) -> PerformanceProfile): Boolean {
        val targets = _targets.value
        val tier = if (targets == null) ProfileTier.DEFAULT else _scope.value?.tier ?: return false
        val current = _active.value ?: store.resolve(null).takeIf { targets == null }
        _active.value = store.edit(targets, tier, current, change) ?: return false
        return true
    }

    override suspend fun saveAsNew(name: String): Boolean = change {
        val targets = _targets.value
        val tier = if (targets == null) ProfileTier.DEFAULT else _scope.value?.tier ?: return@change false
        val profile = captured(name) ?: return@change false
        profiles.saveProfile(profile)
        if (!store.use(targets, tier, profile.id)) return@change false
        _active.value = ResolvedProfile(tier, profile.id, profile)
        true
    }

    /**
     * Saves the live limits and the device's mode, fan and refresh rate as a named profile no scope
     * uses yet, and returns its id. Null when the device cannot write limits.
     */
    suspend fun createProfile(name: String): String? = change {
        val profile = captured(name) ?: return@change null
        profiles.saveProfile(profile)
        profile.id
    }

    override suspend fun saveDeviceSettings(): Boolean = change {
        if (_targets.value == null) return@change true
        val now = device.snapshot()
        if (_scope.value?.thisGame == true) {
            return@change edit {
                it.copy(
                    fanMode = now.fanMode,
                    fanDuty = now.fanDuty,
                    refreshRateHz = now.refreshRateHz ?: PerformanceProfile.REFRESH_SYSTEM
                )
            }
        }
        preferences.getTuningRestorePoint()?.let { point ->
            preferences.setTuningRestorePoint(
                point.copy(fanMode = now.fanMode, fanDuty = now.fanDuty, refreshRateHz = now.refreshRateHz)
            )
        }
        val shared = _active.value?.profile
        val overrides = shared?.fanMode != null || shared?.fanDuty != null || shared?.refreshRateHz != null
        if (overrides) edit { it.copy(fanMode = null, fanDuty = null, refreshRateHz = null) } else true
    }

    override suspend fun setAuto(enabled: Boolean): Boolean = change {
        val current = _auto.value ?: return@change false
        if (current.enabled == enabled) return@change true
        if (!enabled) stopAuto()
        _auto.value = current.copy(enabled = enabled)
        if (!edit { it.copy(autoTargetFps = current.targetFps.takeIf { enabled }) }) return@change false
        if (enabled) {
            startAuto()
        } else {
            writeCeiling()
            true
        }
    }

    override suspend fun setAutoTarget(fps: Int): Boolean = change {
        val current = _auto.value ?: return@change false
        if (current.targetFps == fps) return@change true
        if (current.enabled && !edit { it.copy(autoTargetFps = fps) }) return@change false
        retarget(fps)
    }

    private suspend fun retarget(fps: Int): Boolean {
        val current = _auto.value ?: return false
        if (current.enabled) stopAuto()
        _auto.value = current.copy(targetFps = fps)
        if (current.enabled) return startAuto()
        persistAuto(null, replaceMemory = false)
        return true
    }

    /**
     * Records the frame rate [gameId]'s emulator presents, or null when it sets no bound, and
     * caps Auto's targets at it. A target above the cap drops to the highest one under it.
     */
    suspend fun reportContentFps(gameId: Long, fps: Int?) = change {
        reportedContent = gameId to fps
        if (session?.gameId != gameId) return@change
        val panel = _auto.value?.copy(contentFps = fps) ?: return@change
        _auto.value = panel
        if (panel.targetFps > panel.maxTargetFps) retarget(panel.targets.last())
    }

    /**
     * Holds Auto while [gameId] is paused behind a menu and lets it continue once the game runs.
     */
    suspend fun reportMenuPause(gameId: Long, paused: Boolean) = change {
        if (session?.gameId != gameId) return@change
        menuPaused = paused
        autoRun?.frozen = paused
    }

    private suspend fun resumeAuto(targets: SaveTargets, fade: Boolean) {
        if (!preferences.performanceTuning.first() || !device.canTune) return
        val gameId = targets.scope.gameId
        val target = _active.value?.profile?.autoTargetFps
        fadePending = fade
        val panel = AutoPanel(
            enabled = target != null,
            targetFps = target ?: profiles.getAutoTuning(gameId)?.targetFps ?: AutoPanel.DEFAULT_TARGET_FPS,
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
                enabled = false,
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
        com.nendo.argosy.hardware.overlay.gameWindowMatcher(session.emulatorPackage)

    private fun captured(name: String): PerformanceProfile? {
        if (!device.canTune) return null
        val limits = savedLimits() ?: return null
        val base = device.snapshot()
        return PerformanceProfile(
            id = newId(),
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
     * Applies [profileId] and uses it for the scope. False when the profile is gone or made on other
     * hardware, the device cannot write limits, or the write fails.
     */
    override suspend fun pick(profileId: String): Boolean = change {
        if (!device.canTune) return@change false
        val targets = _targets.value
        val tier = if (targets == null) ProfileTier.DEFAULT else _scope.value?.tier ?: return@change false
        val resolved = named(profileId, tier) ?: return@change false
        if (!store.use(targets, tier, profileId)) return@change false
        stopAuto()
        val written = write(resolved)
        targets?.let { resumeAuto(it, fade = false) }
        written
    }

    /**
     * Writes [limits] live and saves them for the scope.
     */
    override suspend fun setLimits(limits: ClockLimits): Boolean = change {
        if (!writeLimits(limits)) return@change false
        edit { it.copy(cpuMaxKhz = limits.cpuMaxKhz, gpuMaxHz = limits.gpuMaxHz) }
    }

    /**
     * Applies [profileId] to try it out, without saving it for any scope.
     */
    suspend fun preview(profileId: String): Boolean = change {
        if (!device.canTune) return@change false
        write(named(profileId, tier = null) ?: return@change false)
    }

    /**
     * Writes [limits] to try them out, without saving them.
     */
    suspend fun previewLimits(limits: ClockLimits): Boolean = change { writeLimits(limits) }

    private suspend fun named(profileId: String, tier: ProfileTier?): ResolvedProfile? {
        if (profileId == PerformanceProfile.STOCK_ID) return ResolvedProfile(tier, profileId, null)
        val profile = profiles.getProfile(profileId)?.takeIf(device::usable) ?: return null
        return ResolvedProfile(tier, profile.id, profile)
    }

    private suspend fun writeLimits(limits: ClockLimits): Boolean {
        if (!device.canTune) return false
        keepRestorePoint()
        val applied = device.applyLimits(limits)
        if (applied) _live.value = limits
        return applied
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
     * Ends a [preview]: puts the device back outside a game, or a running game's settings back on.
     */
    suspend fun endPreview() = change {
        val targets = _targets.value
        if (targets == null) {
            restore()
        } else if (_active.value != null && _active.value?.tier == null) {
            stopAuto()
            apply(targets)
            resumeAuto(targets, fade = false)
        }
    }

    private suspend fun keepRestorePoint() {
        if (preferences.getTuningRestorePoint() == null) preferences.setTuningRestorePoint(device.snapshot())
    }

    private suspend fun restore() {
        stopAuto()
        _auto.value = null
        _active.value = null
        _live.value = null
        _scope.value = null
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
