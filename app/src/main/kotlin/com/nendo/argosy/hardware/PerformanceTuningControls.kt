package com.nendo.argosy.hardware

import com.nendo.argosy.data.model.PerformanceProfile
import com.nendo.argosy.data.model.ProfileScope
import com.nendo.argosy.data.model.ResolvedProfile
import com.nendo.argosy.data.model.TuningScope
import com.nendo.argosy.hardware.autotune.AutoTuningStatus
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flowOf

/**
 * What the quick settings panel reads and writes for Performance Tuning. Every change is saved at
 * once to the scope in use: the running game's own settings, or the ones it shares. [panel] is null
 * while tuning is off or the device cannot write clock limits.
 */
interface PerformanceTuningControls {
    val panel: Flow<TuningPanel?>

    /**
     * The running session's scope keys and names, or null outside a session.
     */
    val saveTargets: StateFlow<SaveTargets?>

    /**
     * Switches the running game between its own settings and the shared ones, and remembers it.
     */
    suspend fun setThisGame(enabled: Boolean): Boolean

    suspend fun pick(profileId: String): Boolean

    suspend fun setLimits(limits: ClockLimits): Boolean

    /**
     * Saves the device's current fan and refresh rate, which the panel has just changed.
     */
    suspend fun saveDeviceSettings(): Boolean

    /**
     * Saves the live limits and the device's current mode, fan and refresh rate as a named profile
     * and uses it for the scope.
     */
    suspend fun saveAsNew(name: String): Boolean

    /**
     * Turns Auto on or off. Off puts the scope's limits back. False outside a session or where
     * limits cannot be written.
     */
    suspend fun setAuto(enabled: Boolean): Boolean

    suspend fun setAutoTarget(fps: Int): Boolean

    object Unavailable : PerformanceTuningControls {
        override val panel: Flow<TuningPanel?> = flowOf(null)
        override val saveTargets: StateFlow<SaveTargets?> = MutableStateFlow(null)
        override suspend fun setThisGame(enabled: Boolean) = false
        override suspend fun pick(profileId: String) = false
        override suspend fun setLimits(limits: ClockLimits) = false
        override suspend fun saveDeviceSettings() = false
        override suspend fun saveAsNew(name: String) = false
        override suspend fun setAuto(enabled: Boolean) = false
        override suspend fun setAutoTarget(fps: Int) = false
    }
}

/**
 * [scope] keys each tier; the names label them. A null name means that tier does not apply.
 */
data class SaveTargets(
    val scope: ProfileScope,
    val gameTitle: String?,
    val coreName: String?,
    val emulatorName: String?,
    val platformName: String?
)

/**
 * [live] is what the hardware holds now; [profiles] holds only named profiles usable on this
 * device. [auto] and [scope] are null outside a play session.
 */
data class TuningPanel(
    val steps: ClockSteps,
    val stock: ClockLimits,
    val live: ClockLimits,
    val active: ResolvedProfile?,
    val profiles: List<PerformanceProfile>,
    val auto: AutoPanel? = null,
    val scope: TuningScope? = null
)

/**
 * The running game's Auto: on or off, its target, and what the loop reports while on.
 * [contentFps] is the frame rate the game presents, when the emulator reports one.
 */
data class AutoPanel(
    val enabled: Boolean,
    val targetFps: Int,
    val status: AutoTuningStatus = AutoTuningStatus(),
    val contentFps: Int? = null
) {
    /**
     * The targets Auto offers: the ones the game's display can show and the game can present.
     */
    val targets: List<Int>
        get() = TARGETS_FPS.filter { it <= maxTargetFps }.ifEmpty { listOf(targetFps) }

    val maxTargetFps: Int
        get() = minOf(status.refreshHz ?: TARGETS_FPS.last(), contentFps ?: TARGETS_FPS.last())

    companion object {
        val TARGETS_FPS = listOf(30, 40, 45, 60, 90, 120)
        const val DEFAULT_TARGET_FPS = 60
    }
}
