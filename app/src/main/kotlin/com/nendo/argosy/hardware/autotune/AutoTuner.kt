package com.nendo.argosy.hardware.autotune

import kotlin.math.abs

data class AutoTuneConfig(
    val lowLoadPercent: Int = 70,
    val saturatedPercent: Int = 90,
    val lowerAfterMs: Long = 10_000,
    val missWindowTicks: Int = 3,
    val missesToRaise: Int = 2,
    val bandFraction: Double = 0.95,
    val recoveryTicks: Int = 2,
    val settleAfterMs: Long = 20_000,
    val holdingProbeIntervalMs: Long = 60_000,
    val floorLiftMarginPercent: Int = 20,
    val floorStrength: Int = 3,
    val fpsChangeDelta: Double = 2.0
)

/**
 * A learned lower bound for one unit. [busyAtFloor] is the unit's busy percent at [step] on the
 * tick a raise brought fps back into band. A floor blocks probing below [step] only while
 * [strength] is above zero.
 */
data class UnitFloor(val step: Int, val busyAtFloor: Int, val strength: Int) {
    val blocks: Boolean get() = strength > 0
}

/**
 * What Auto remembers between sessions, indexed by unit (every CPU group, then the GPU). A null
 * entry or a missing index means nothing is known for that unit.
 */
data class AutoTuneMemory(
    val floors: List<UnitFloor?> = emptyList(),
    val settledSteps: List<Int?> = emptyList()
) {
    fun faded(): AutoTuneMemory =
        copy(floors = floors.map { floor -> floor?.copy(strength = (floor.strength - 1).coerceAtLeast(0)) })
}

data class AutoTuneSample(val timeMs: Long, val fps: Double?, val busyPercent: List<Int?>)

data class AutoTuneDecision(val steps: List<Int>, val changed: Boolean, val holding: Boolean)

private data class PendingRaise(
    val unit: Int,
    val fromStep: Int,
    val missFps: Double,
    val busyAtMiss: Int,
    val ticks: Int = 0
)

/**
 * The Auto control loop over step indices. [ceilings] holds the highest step each unit may use;
 * step 0 is the lowest. The first [tick] always reports changed, carrying the start steps.
 */
class AutoTuner(
    private val ceilings: List<Int>,
    targetFps: Int,
    memory: AutoTuneMemory? = null,
    private val config: AutoTuneConfig = AutoTuneConfig()
) {
    private val bandLowFps = targetFps * config.bandFraction
    private val steps = IntArray(ceilings.size) { unit ->
        memory?.settledSteps?.getOrNull(unit)?.coerceIn(0, ceilings[unit]) ?: ceilings[unit]
    }
    private val floors: Array<UnitFloor?> = Array(ceilings.size) { unit ->
        memory?.floors?.getOrNull(unit)?.let { it.copy(step = it.step.coerceIn(0, ceilings[unit])) }
    }
    private var settled: List<Int?> = List(ceilings.size) { unit -> memory?.settledSteps?.getOrNull(unit) }
    private val lowSince = arrayOfNulls<Long>(ceilings.size)
    private val liftSince = arrayOfNulls<Long>(ceilings.size)
    private val blockedAtFps = arrayOfNulls<Double>(ceilings.size)
    private val misses = ArrayDeque<Boolean>()
    private var pending: PendingRaise? = null
    private var lastChangeMs: Long? = null
    private var lastProbeMs = 0L
    private var holding = false

    fun memory(): AutoTuneMemory = AutoTuneMemory(floors.toList(), settled)

    fun tick(sample: AutoTuneSample): AutoTuneDecision {
        val now = sample.timeMs
        val before = steps.toList()
        val firstTick = lastChangeMs == null
        if (firstTick) lastChangeMs = now
        val fps = sample.fps
        val inBand = fps != null && fps >= bandLowFps
        val miss = fps != null && !inBand

        misses.addLast(miss)
        while (misses.size > config.missWindowTicks) misses.removeFirst()
        releaseBlocks(fps, inBand)
        trackStreaks(sample, inBand, now)

        val consumed = pending?.let { resolvePending(it, sample, inBand) } ?: false
        if (!consumed) {
            if (miss && fps != null) {
                raiseIfSaturated(sample, fps)
            } else if (inBand) {
                liftFloors(now)
                lowerOne(sample, now)
            }
        }

        val stepsChanged = steps.toList() != before
        if (stepsChanged) {
            lastChangeMs = now
            lowSince.fill(null)
            liftSince.fill(null)
        }
        if (!holding && now - (lastChangeMs ?: now) >= config.settleAfterMs) {
            holding = true
            lastProbeMs = now
        }
        if (holding) settled = steps.toList()
        return AutoTuneDecision(steps.toList(), firstTick || stepsChanged, holding)
    }

    private fun busyOf(sample: AutoTuneSample, unit: Int): Int? = sample.busyPercent.getOrNull(unit)

    private fun releaseBlocks(fps: Double?, inBand: Boolean) {
        for (unit in blockedAtFps.indices) {
            val blockedFps = blockedAtFps[unit] ?: continue
            if (inBand || (fps != null && abs(fps - blockedFps) >= config.fpsChangeDelta)) {
                blockedAtFps[unit] = null
            }
        }
    }

    private fun trackStreaks(sample: AutoTuneSample, inBand: Boolean, now: Long) {
        for (unit in ceilings.indices) {
            val busy = busyOf(sample, unit)
            lowSince[unit] =
                if (inBand && busy != null && busy < config.lowLoadPercent) lowSince[unit] ?: now else null
            val floor = floors[unit]
            val wellUnder = inBand && busy != null && floor != null && floor.blocks &&
                steps[unit] == floor.step && busy <= floor.busyAtFloor - config.floorLiftMarginPercent
            liftSince[unit] = if (wellUnder) liftSince[unit] ?: now else null
        }
    }

    private fun resolvePending(raise: PendingRaise, sample: AutoTuneSample, inBand: Boolean): Boolean {
        val fps = sample.fps
        return when {
            inBand -> {
                floors[raise.unit] = UnitFloor(
                    step = steps[raise.unit],
                    busyAtFloor = busyOf(sample, raise.unit) ?: raise.busyAtMiss,
                    strength = config.floorStrength
                )
                pending = null
                false
            }
            fps != null && fps >= raise.missFps + config.fpsChangeDelta -> {
                pending = null
                false
            }
            raise.ticks + 1 >= config.recoveryTicks -> {
                steps[raise.unit] = raise.fromStep
                blockedAtFps[raise.unit] = fps ?: raise.missFps
                misses.clear()
                pending = null
                true
            }
            else -> {
                pending = raise.copy(ticks = raise.ticks + 1)
                true
            }
        }
    }

    private fun raiseIfSaturated(sample: AutoTuneSample, fps: Double) {
        if (misses.count { it } < config.missesToRaise) return
        val (unit, busy) = ceilings.indices
            .filter { steps[it] < ceilings[it] && blockedAtFps[it] == null }
            .mapNotNull { unit -> busyOf(sample, unit)?.let { unit to it } }
            .filter { (_, busy) -> busy >= config.saturatedPercent }
            .maxByOrNull { (_, busy) -> busy }
            ?: return
        pending = PendingRaise(unit = unit, fromStep = steps[unit], missFps = fps, busyAtMiss = busy)
        steps[unit] += 1
        misses.clear()
        holding = false
    }

    private fun liftFloors(now: Long) {
        for (unit in floors.indices) {
            val since = liftSince[unit] ?: continue
            if (now - since >= config.lowerAfterMs) {
                floors[unit] = null
                liftSince[unit] = null
            }
        }
    }

    private fun lowerOne(sample: AutoTuneSample, now: Long) {
        if (holding && now - lastProbeMs < config.holdingProbeIntervalMs) return
        val unit = ceilings.indices
            .filter { canLower(it, now) }
            .minWithOrNull(
                compareByDescending<Int> { headroom(it) }
                    .thenBy { busyOf(sample, it) ?: Int.MAX_VALUE }
                    .thenBy { it }
            )
            ?: return
        steps[unit] -= 1
        if (holding) lastProbeMs = now
    }

    private fun canLower(unit: Int, now: Long): Boolean {
        val since = lowSince[unit] ?: return false
        if (steps[unit] <= 0 || now - since < config.lowerAfterMs) return false
        val floor = floors[unit]
        return floor == null || !floor.blocks || steps[unit] > floor.step
    }

    private fun headroom(unit: Int): Int = (steps[unit] - (floors[unit]?.step ?: 0)).coerceAtLeast(0)
}
