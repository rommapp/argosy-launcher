package com.nendo.argosy.hardware

import com.nendo.argosy.util.RetroidDuo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PassedHomeHoldTest {

    private val scheduled = mutableListOf<Pair<Runnable, Long>>()
    private var fired = 0
    private val gate = PassedHomeHold(
        holdMs = HOLD_MS,
        settleMs = SETTLE_MS,
        schedule = { task, delay -> scheduled += task to delay },
        cancel = { task -> scheduled.removeAll { it.first === task } }
    )

    private fun runDue(delay: Long) {
        val due = scheduled.filter { it.second == delay }
        scheduled.removeAll(due)
        due.forEach { it.first.run() }
    }

    @Test
    fun `a tap never runs the hold`() {
        gate.onDown { fired++ }
        gate.onUp()

        assertTrue(scheduled.isEmpty())
        assertEquals(0, fired)
    }

    @Test
    fun `a hold runs only after the release settles`() {
        gate.onDown { fired++ }
        runDue(HOLD_MS)
        assertEquals(0, fired)

        gate.onUp()
        assertEquals(listOf(SETTLE_MS), scheduled.map { it.second })
        runDue(SETTLE_MS)
        assertEquals(1, fired)
    }

    @Test
    fun `a press with no hold action schedules nothing`() {
        gate.onDown(null)
        gate.onUp()

        assertTrue(scheduled.isEmpty())
    }

    @Test
    fun `reset drops a hold waiting to settle`() {
        gate.onDown { fired++ }
        runDue(HOLD_MS)
        gate.onUp()
        gate.reset()

        assertTrue(scheduled.isEmpty())
        assertEquals(0, fired)
    }

    @Test
    fun `the duo family matches and other retroids do not`() {
        assertTrue(RetroidDuo.matches("Retroid Pocket Duo"))
        assertTrue(RetroidDuo.matches("Retroid Pocket Duo Lite Plus"))
        assertFalse(RetroidDuo.matches("Retroid Pocket Nova"))
        assertFalse(RetroidDuo.matches(null))
    }

    private companion object {
        const val HOLD_MS = 500L
        const val SETTLE_MS = 450L
    }
}
