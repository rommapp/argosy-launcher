package com.nendo.argosy.ui.input

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PressSpacingTest {

    private val spacing = PressSpacing()

    @Test
    fun `quick separate taps all count`() {
        val accepted = (0 until 10).count { spacing.accept(GamepadEvent.Down, isRepeat = false, pressedAtMs = it * 60L) }

        assertEquals(10, accepted)
    }

    @Test
    fun `a button that bounces counts once`() {
        assertTrue(spacing.accept(GamepadEvent.Down, isRepeat = false, pressedAtMs = 0))
        assertFalse(spacing.accept(GamepadEvent.Down, isRepeat = false, pressedAtMs = 15))
    }

    @Test
    fun `a held direction keeps the slower repeat rate`() {
        val accepted = (0..20).filter { spacing.accept(GamepadEvent.Down, isRepeat = it > 0, pressedAtMs = it * 50L) }

        assertEquals(listOf(0, 3, 6, 9, 12, 15, 18), accepted)
    }

    @Test
    fun `a tap right after a held repeat counts`() {
        assertTrue(spacing.accept(GamepadEvent.Down, isRepeat = true, pressedAtMs = 0))
        assertTrue(spacing.accept(GamepadEvent.Down, isRepeat = false, pressedAtMs = 60))
    }

    @Test
    fun `an action button keeps its longer spacing`() {
        assertTrue(spacing.accept(GamepadEvent.Confirm, isRepeat = false, pressedAtMs = 0))
        assertFalse(spacing.accept(GamepadEvent.Confirm, isRepeat = false, pressedAtMs = 100))
        assertTrue(spacing.accept(GamepadEvent.Confirm, isRepeat = false, pressedAtMs = 140))
    }

    @Test
    fun `one button does not hold back another`() {
        assertTrue(spacing.accept(GamepadEvent.Down, isRepeat = false, pressedAtMs = 0))
        assertTrue(spacing.accept(GamepadEvent.Up, isRepeat = false, pressedAtMs = 1))
    }
}
