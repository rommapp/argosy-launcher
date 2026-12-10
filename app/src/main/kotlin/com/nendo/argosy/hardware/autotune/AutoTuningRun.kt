package com.nendo.argosy.hardware.autotune

import com.nendo.argosy.hardware.ClockLimits
import com.nendo.argosy.hardware.ClockSteps
import com.nendo.argosy.hardware.stepIndexAtOrBelow
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * What a running Auto shows: whether it is holding, the measured frame rate, the clocks each unit
 * runs at now, and the refresh rate of the game's display when known.
 */
data class AutoTuningStatus(
    val holding: Boolean = false,
    val fps: Double? = null,
    val cpuKhz: List<Int?> = emptyList(),
    val gpuHz: Long? = null,
    val refreshHz: Int? = null
)

/**
 * One game's Auto loop: samples once per [tickMs], hands the sample to an [AutoTuner] bounded by
 * [ceiling], and writes the limits it decides through [write]. [windowMatches] picks the game's
 * window among SurfaceFlinger's layers.
 */
class AutoTuningRun(
    private val steps: ClockSteps,
    ceiling: ClockLimits,
    targetFps: Int,
    memory: AutoTuneMemory?,
    private val sampler: TuningSampler,
    private val windowMatches: (String) -> Boolean,
    private val write: (ClockLimits) -> Boolean,
    private val clock: () -> Long,
    private val tickMs: Long = TICK_MS
) {
    private val tuner = AutoTuner(ceilingSteps(steps, ceiling), targetFps, memory)

    private val _status = MutableStateFlow(AutoTuningStatus())
    val status: StateFlow<AutoTuningStatus> = _status.asStateFlow()

    /**
     * True while the game is paused behind a menu: its window still draws, so its frames say
     * nothing about the game and the loop neither decides nor reports from them.
     */
    @Volatile
    var frozen: Boolean = false

    fun memory(): AutoTuneMemory = tuner.memory()

    /**
     * Runs until cancelled. [onSettled] is called each time the loop starts holding, so learned
     * state can be kept before the session ends.
     */
    suspend fun run(onSettled: (AutoTuneMemory) -> Unit) {
        var layer: String? = null
        var previous: TuningSnapshot? = null
        var tick = 0
        var wasHolding = false
        while (true) {
            if (layer == null && tick % LAYER_RETRY_TICKS == 0) layer = sampler.resolveLayer(windowMatches)
            val snapshot = sampler.sample(layer)
            if (frozen) {
                previous = null
            } else if (snapshot != null) {
                val sample = AutoTuneSample(clock(), snapshot.fps, busyOf(previous, snapshot))
                val decision = tuner.tick(sample)
                if (decision.changed) write(limitsFor(decision.steps))
                _status.value = AutoTuningStatus(
                    holding = decision.holding,
                    fps = snapshot.fps,
                    cpuKhz = snapshot.cpuCurKhz,
                    gpuHz = snapshot.gpuHz,
                    refreshHz = snapshot.refreshPeriodNs?.takeIf { it > 0 }?.let { (NANOS_PER_SECOND / it).toInt() }
                )
                if (decision.holding && !wasHolding) onSettled(tuner.memory())
                wasHolding = decision.holding
                previous = snapshot
            }
            tick++
            delay(tickMs)
        }
    }

    private fun busyOf(previous: TuningSnapshot?, current: TuningSnapshot): List<Int?> {
        val groups = steps.cpuGroups.map { it.cpus }
        val cpu = if (previous == null) {
            List(groups.size) { null }
        } else {
            ProcStat.groupBusyPercent(previous.cpuJiffies, current.cpuJiffies, groups)
        }
        return cpu + current.gpuBusyPercent
    }

    private fun limitsFor(unitSteps: List<Int>): ClockLimits = ClockLimits(
        cpuMaxKhz = steps.cpuGroups.mapIndexed { i, group -> group.stepsKhz[unitSteps[i]] },
        gpuMaxHz = steps.gpuHz[unitSteps.last()]
    )

    companion object {
        const val TICK_MS = 1_000L
        private const val LAYER_RETRY_TICKS = 5
        private const val NANOS_PER_SECOND = 1_000_000_000.0

        fun ceilingSteps(steps: ClockSteps, ceiling: ClockLimits): List<Int> =
            steps.cpuGroups.mapIndexed { i, group ->
                stepIndexAtOrBelow(group.stepsKhz, ceiling.cpuMaxKhz.getOrNull(i) ?: group.stepsKhz.last())
            } + stepIndexAtOrBelow(steps.gpuHz, ceiling.gpuMaxHz)

        /**
         * Names the ceiling a game's learned state was learned under; state learned under another
         * ceiling does not apply.
         */
        fun ceilingKey(profileId: String, ceiling: ClockLimits): String =
            "$profileId:${ceiling.cpuMaxKhz.joinToString(",")}:${ceiling.gpuMaxHz}"
    }
}
