package com.nendo.argosy.hardware

import android.view.KeyEvent
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ComboCompletionTest {

    private val select = KeyEvent.KEYCODE_BUTTON_SELECT
    private val b = KeyEvent.KEYCODE_BUTTON_B
    private val start = KeyEvent.KEYCODE_BUTTON_START
    private val back = listOf(select, b)

    @Test
    fun `the last key completes while every earlier key is held`() {
        assertTrue(ComboCompletion.lastKeyCompletes(back, b, setOf(select, b)))
    }

    @Test
    fun `the first key arriving last completes nothing`() {
        assertFalse(ComboCompletion.lastKeyCompletes(back, select, setOf(b, select)))
    }

    @Test
    fun `the last key without the earlier keys held completes nothing`() {
        assertFalse(ComboCompletion.lastKeyCompletes(back, b, setOf(b)))
        assertFalse(ComboCompletion.lastKeyCompletes(listOf(select, start, b), b, setOf(select, b)))
    }

    @Test
    fun `a combo shorter than the minimum never completes`() {
        assertFalse(ComboCompletion.lastKeyCompletes(listOf(b), b, setOf(b)))
    }

    @Test
    fun `an any-order combo completes on whichever key arrives last`() {
        val combo = setOf(select, start)

        assertTrue(ComboCompletion.anyOrderCompletes(combo, start, setOf(select)))
        assertTrue(ComboCompletion.anyOrderCompletes(combo, select, setOf(start)))
    }

    @Test
    fun `an any-order combo does not complete on a partial hold or when already complete`() {
        val combo = setOf(select, start, b)

        assertFalse(ComboCompletion.anyOrderCompletes(combo, start, setOf(select)))
        assertFalse(ComboCompletion.anyOrderCompletes(combo, start, setOf(select, start, b)))
        assertFalse(ComboCompletion.anyOrderCompletes(emptySet(), start, emptySet()))
    }

    @Test
    fun `a one-key any-order combo completes on its key`() {
        assertTrue(ComboCompletion.anyOrderCompletes(setOf(start), start, setOf(select)))
    }
}
