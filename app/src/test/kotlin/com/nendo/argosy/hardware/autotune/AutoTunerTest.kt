package com.nendo.argosy.hardware.autotune

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.roundToInt

class AutoTunerTest {

    private class Game(private val target: Int, var demand: List<Double>) {
        fun sample(timeMs: Long, steps: List<Int>): AutoTuneSample {
            val capacities = steps.map { it + 1.0 }
            val busy = demand.indices.map { (100 * demand[it] / capacities[it]).coerceAtMost(100.0).roundToInt() }
            val ratio = demand.indices.minOf { capacities[it] / demand[it] }
            return AutoTuneSample(timeMs, target * ratio.coerceAtMost(1.0), busy)
        }
    }

    private class Rig(
        private val tuner: AutoTuner,
        start: List<Int>,
        private val source: (Long, List<Int>) -> AutoTuneSample
    ) {
        var steps: List<Int> = start
            private set
        var timeMs = 0L
            private set
        val history = mutableListOf<AutoTuneDecision>()

        fun tick(): AutoTuneDecision {
            val decision = tuner.tick(source(timeMs, steps))
            steps = decision.steps
            history += decision
            timeMs += 1000
            return decision
        }

        fun run(seconds: Int): AutoTuneDecision {
            repeat(seconds - 1) { tick() }
            return tick()
        }
    }

    private fun gameRig(ceilings: List<Int>, game: Game, memory: AutoTuneMemory? = null): Pair<AutoTuner, Rig> {
        val tuner = AutoTuner(ceilings, 60, memory)
        val start = ceilings.indices.map { memory?.settledSteps?.getOrNull(it)?.coerceIn(0, ceilings[it]) ?: ceilings[it] }
        return tuner to Rig(tuner, start) { t, steps -> game.sample(t, steps) }
    }

    private fun fixedRig(
        ceilings: List<Int>,
        memory: AutoTuneMemory? = null,
        sample: (Long) -> Pair<Double?, List<Int?>>
    ): Rig {
        val tuner = AutoTuner(ceilings, 60, memory)
        return Rig(tuner, ceilings) { t, _ ->
            val (fps, busy) = sample(t)
            AutoTuneSample(t, fps, busy)
        }
    }

    private fun assertNeverRaised(history: List<AutoTuneDecision>) {
        history.zipWithNext().forEach { (before, after) ->
            before.steps.indices.forEach { unit -> assertTrue(after.steps[unit] <= before.steps[unit]) }
        }
    }

    @Test
    fun `a locked 60 game at low load steps every unit down over time and settles`() {
        val (_, rig) = gameRig(listOf(5, 5, 7), Game(60, listOf(1.5, 1.0, 2.0)))

        val last = rig.run(300)

        assertEquals(listOf(1, 0, 1), last.steps)
        assertTrue(last.holding)
        assertNeverRaised(rig.history)
    }

    @Test
    fun `a single-tick hitch changes nothing`() {
        val rig = fixedRig(listOf(5, 5, 7)) { t ->
            if (t == 5_000L) 30.0 to listOf(80, 95, 80) else 60.0 to listOf(80, 80, 80)
        }

        rig.run(12)

        assertTrue(rig.history.all { it.steps == listOf(5, 5, 7) })
        assertTrue(rig.history.drop(1).none { it.changed })
    }

    @Test
    fun `a miss with no saturated unit changes nothing`() {
        val memory = AutoTuneMemory(settledSteps = listOf(2, 2, 3))
        val rig = fixedRig(listOf(5, 5, 7), memory) { 40.0 to listOf(50, 60, 40) }

        rig.run(10)

        assertTrue(rig.history.all { it.steps == listOf(2, 2, 3) })
        assertTrue(rig.history.drop(1).none { it.changed })
    }

    @Test
    fun `a saturated miss on two consecutive ticks raises the busiest unit at once`() {
        val memory = AutoTuneMemory(settledSteps = listOf(2, 2, 3))
        val rig = fixedRig(listOf(5, 5, 7), memory) { 45.0 to listOf(40, 95, 92) }

        val first = rig.tick()
        val second = rig.tick()

        assertEquals(listOf(2, 2, 3), first.steps)
        assertEquals(listOf(2, 3, 3), second.steps)
        assertTrue(second.changed)
        assertFalse(second.holding)
    }

    @Test
    fun `a saturated miss on two of three ticks raises when the third tick misses`() {
        val memory = AutoTuneMemory(settledSteps = listOf(2, 2))
        val rig = fixedRig(listOf(5, 5), memory) { t ->
            if (t == 1_000L) 60.0 to listOf(40, 80) else 45.0 to listOf(40, 95)
        }

        rig.tick()
        val inBand = rig.tick()
        val raised = rig.tick()

        assertEquals(listOf(2, 2), inBand.steps)
        assertEquals(listOf(2, 3), raised.steps)
    }

    @Test
    fun `a GPU-bound game ends with the GPU at the top and the CPU stepped down`() {
        val memory = AutoTuneMemory(settledSteps = listOf(5, 5, 4))
        val (tuner, rig) = gameRig(listOf(5, 5, 7), Game(60, listOf(1.5, 1.0, 7.6)), memory)

        val last = rig.run(300)

        assertEquals(listOf(1, 0, 7), last.steps)
        assertTrue(last.holding)
        assertEquals(7, tuner.memory().floors[2]?.step)
    }

    @Test
    fun `a step down that causes a miss records a floor and is not retried while load is unchanged`() {
        val (tuner, rig) = gameRig(listOf(3), Game(60, listOf(1.2)))

        rig.run(40)
        val floor = tuner.memory().floors.single()
        rig.run(200)

        assertEquals(UnitFloor(step = 1, busyAtFloor = 60, strength = 3), floor)
        assertEquals(listOf(1), rig.steps)
        assertTrue(rig.history.drop(40).all { it.steps == listOf(1) })
        assertEquals(floor, tuner.memory().floors.single())
    }

    @Test
    fun `the floor lifts when load at the floor drops well below the recorded busy`() {
        val game = Game(60, listOf(1.2))
        val (tuner, rig) = gameRig(listOf(3), game)
        rig.run(40)
        assertEquals(1, tuner.memory().floors.single()?.step)

        game.demand = listOf(0.6)
        rig.run(200)

        assertNull(tuner.memory().floors.single())
        assertEquals(listOf(0), rig.steps)
    }

    @Test
    fun `a raise that does not recover is undone and not retried until fps changes`() {
        var fps = 40.0
        val memory = AutoTuneMemory(settledSteps = listOf(5, 3))
        val rig = fixedRig(listOf(5, 7), memory) { fps to listOf(20, 95) }

        val decisions = List(16) { rig.tick() }
        fps = 30.0
        val afterChange = rig.tick()

        assertEquals(listOf(5, 4), decisions[1].steps)
        assertEquals(listOf(5, 4), decisions[2].steps)
        assertEquals(listOf(5, 3), decisions[3].steps)
        assertTrue(decisions.drop(3).all { it.steps == listOf(5, 3) })
        assertEquals(listOf(5, 4), afterChange.steps)
    }

    @Test
    fun `fading lowers every floor strength by one and stops at zero`() {
        val memory = AutoTuneMemory(
            floors = listOf(UnitFloor(2, 80, 3), null, UnitFloor(1, 90, 0)),
            settledSteps = listOf(4, null, 2)
        )

        val faded = memory.faded()

        assertEquals(listOf(UnitFloor(2, 80, 2), null, UnitFloor(1, 90, 0)), faded.floors)
        assertEquals(memory.settledSteps, faded.settledSteps)
    }

    @Test
    fun `a floor faded to strength zero no longer blocks probing below it`() {
        val memory = AutoTuneMemory(floors = listOf(UnitFloor(1, 50, 1)), settledSteps = listOf(1))
        val (_, held) = gameRig(listOf(3), Game(60, listOf(0.8)), memory)
        val (_, faded) = gameRig(listOf(3), Game(60, listOf(0.8)), memory.faded())

        held.run(60)
        faded.run(60)

        assertTrue(held.history.all { it.steps == listOf(1) })
        assertEquals(listOf(0), faded.steps)
    }

    @Test
    fun `start from memory clamps settled steps to the ceilings`() {
        val ceilings = listOf(5, 7, 3)
        val sample = AutoTuneSample(0, null, listOf(null, null, null))

        val clamped = AutoTuner(ceilings, 60, AutoTuneMemory(settledSteps = listOf(9, 3, null))).tick(sample)
        val partial = AutoTuner(ceilings, 60, AutoTuneMemory(settledSteps = listOf(2))).tick(sample)
        val none = AutoTuner(ceilings, 60).tick(sample)

        assertEquals(listOf(5, 3, 3), clamped.steps)
        assertTrue(clamped.changed)
        assertEquals(listOf(2, 7, 3), partial.steps)
        assertEquals(ceilings, none.steps)
    }

    private fun stepsAfterFirstProbe(busy: List<Int>, memory: AutoTuneMemory? = null): List<Int> {
        val tuner = AutoTuner(listOf(3, 3), 60, memory)
        return (0..10).map { tuner.tick(AutoTuneSample(it * 1000L, 60.0, busy)) }.last().steps
    }

    @Test
    fun `probe order lowers A first when B is busier`() {
        assertEquals(listOf(2, 3), stepsAfterFirstProbe(listOf(20, 40)))
    }

    @Test
    fun `probe order lowers B first when A is busier`() {
        assertEquals(listOf(3, 2), stepsAfterFirstProbe(listOf(40, 20)))
    }

    @Test
    fun `probe order with equal busy and equal headroom lowers the first unit`() {
        assertEquals(listOf(2, 3), stepsAfterFirstProbe(listOf(30, 30)))
    }

    @Test
    fun `probe order puts remembered headroom ahead of lower busy`() {
        val memory = AutoTuneMemory(floors = listOf(UnitFloor(2, 90, 3), null))

        assertEquals(listOf(3, 2), stepsAfterFirstProbe(listOf(20, 40), memory))
    }

    @Test
    fun `holding down-probes at most once per probe interval`() {
        val rig = fixedRig(listOf(5)) { t -> 60.0 to listOf(if (t < 25_000L) 80 else 30) }

        rig.run(150)
        val byTime = rig.history

        assertFalse(byTime[19].holding)
        assertTrue(byTime[20].holding)
        assertTrue(byTime.subList(0, 80).all { it.steps == listOf(5) })
        assertEquals(listOf(4), byTime[80].steps)
        assertTrue(byTime[80].holding)
        assertTrue(byTime.subList(80, 140).all { it.steps == listOf(4) })
        assertEquals(listOf(3), byTime[140].steps)
    }

    @Test
    fun `raising busy percent never makes the tuner lower a unit further`() {
        val levels = (0..100 step 5).toList()
        val finals = levels.map { busy ->
            val tuner = AutoTuner(listOf(4, 4), 60)
            (0 until 60).map { tuner.tick(AutoTuneSample(it * 1000L, 60.0, listOf(busy, busy))) }.last().steps
        }

        finals.zipWithNext().forEach { (lower, higher) ->
            lower.indices.forEach { unit -> assertTrue(higher[unit] >= lower[unit]) }
        }
        assertEquals(listOf(4, 4), finals.last())
    }

    @Test
    fun `under a miss no busy level lowers a unit`() {
        (0..100 step 5).forEach { busy ->
            val tuner = AutoTuner(listOf(4, 4), 60, AutoTuneMemory(settledSteps = listOf(2, 2)))
            (0 until 20).forEach {
                val steps = tuner.tick(AutoTuneSample(it * 1000L, 45.0, listOf(busy, busy))).steps
                steps.forEach { step -> assertTrue(step >= 2) }
            }
        }
    }
}
