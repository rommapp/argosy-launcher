package com.nendo.argosy.ui.input

import com.nendo.argosy.ui.input.TriggerPull.Signal.DOWN
import com.nendo.argosy.ui.input.TriggerPull.Signal.HOLD_END
import com.nendo.argosy.ui.input.TriggerPull.Signal.HOLD_START
import com.nendo.argosy.ui.input.TriggerPull.Signal.UP
import org.junit.Assert.assertEquals
import org.junit.Test

class TriggerPullTest {

    private fun pull(vararg depths: Float): List<TriggerPull.Signal> {
        val pull = TriggerPull()
        return depths.flatMap { pull.update(it) }
    }

    @Test
    fun `a pull held between a quarter and half presses once`() {
        assertEquals(listOf(DOWN, UP), pull(0.3f, 0.45f, 0.3f, 0.49f, 0.1f))
    }

    @Test
    fun `a pull past half holds until it drops under half`() {
        assertEquals(listOf(DOWN, HOLD_START, HOLD_END, UP), pull(0.3f, 0.6f, 0.9f, 0.4f))
    }

    @Test
    fun `a fast full pull presses and holds from the first reading`() {
        assertEquals(listOf(DOWN, HOLD_START, HOLD_END, UP), pull(1f, 0f))
    }

    @Test
    fun `going back past half after a hold presses and holds again`() {
        assertEquals(
            listOf(DOWN, HOLD_START, HOLD_END, UP, DOWN, HOLD_START),
            pull(0.6f, 0.4f, 0.6f)
        )
    }

    @Test
    fun `a new press needs the trigger under a quarter first`() {
        assertEquals(listOf(DOWN, HOLD_START, HOLD_END, UP, DOWN), pull(0.6f, 0.3f, 0.1f, 0.3f))
    }

    @Test
    fun `a trigger resting under a quarter never presses`() {
        assertEquals(emptyList<TriggerPull.Signal>(), pull(0.013f, 0.2f, 0.24f))
    }
}
