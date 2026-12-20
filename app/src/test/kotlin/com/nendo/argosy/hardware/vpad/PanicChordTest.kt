package com.nendo.argosy.hardware.vpad

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PanicChordTest {
    private val second = 1_000_000_000L

    @Test
    fun `fires only after the full chord is held for five seconds`() {
        val chord = PanicChord(hasSelect = true)

        assertFalse(chord.update(PanicChord.WITH_SELECT, 0))
        assertFalse(chord.update(PanicChord.WITH_SELECT, 5 * second - 1))
        assertTrue(chord.update(PanicChord.WITH_SELECT, 5 * second))
    }

    @Test
    fun `letting go of one button restarts the hold`() {
        val chord = PanicChord(hasSelect = true)
        chord.update(PanicChord.WITH_SELECT, 0)
        chord.update(PanicChord.WITH_SELECT - "BUTTON_R1", 3 * second)

        assertFalse(chord.update(PanicChord.WITH_SELECT, 4 * second))
        assertFalse(chord.update(PanicChord.WITH_SELECT, 8 * second))
        assertTrue(chord.update(PanicChord.WITH_SELECT, 9 * second))
    }

    @Test
    fun `a pad without select uses start l1 r1 and l2`() {
        val chord = PanicChord(hasSelect = false)

        assertFalse(chord.update(PanicChord.WITH_SELECT, 0))
        assertFalse(chord.update(PanicChord.WITH_SELECT, 6 * second))
        chord.update(PanicChord.WITHOUT_SELECT, 10 * second)
        assertTrue(chord.update(PanicChord.WITHOUT_SELECT, 15 * second))
    }

    @Test
    fun `extra held buttons do not block the chord`() {
        val chord = PanicChord(hasSelect = true)
        val held = PanicChord.WITH_SELECT + "BUTTON_A"

        chord.update(held, 0)
        assertTrue(chord.update(held, 5 * second))
    }
}
