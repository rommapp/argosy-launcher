package com.nendo.argosy.ui.primitives

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ValueEditStateTest {

    private val edit = ValueEditState()
    private val row = Any()

    @Test
    fun `a row with no value control leaves every press to the host`() {
        assertFalse(edit.confirm())
        assertFalse(edit.back())
        assertEquals(ValueRowHorizontal.Pass, edit.horizontal())
    }

    @Test
    fun `Confirm enters edit mode on an adjustable row and leaves it on the next press`() {
        edit.claim(row, ValueRowKind.Adjust)
        assertEquals(ValueRowHorizontal.Navigate, edit.horizontal())

        assertTrue(edit.confirm())
        assertTrue(edit.editing)
        assertEquals(ValueRowHorizontal.Adjust, edit.horizontal())

        assertTrue(edit.confirm())
        assertFalse(edit.editing)
    }

    @Test
    fun `Confirm on a list row is the host's and never enters edit mode`() {
        edit.claim(row, ValueRowKind.Picker)

        assertFalse(edit.confirm())
        assertFalse(edit.editing)
        assertEquals(ValueRowHorizontal.Navigate, edit.horizontal())
    }

    @Test
    fun `a host that classifies its own rows passes the kind in`() {
        assertTrue(edit.confirm(ValueRowKind.Adjust))
        assertEquals(ValueRowHorizontal.Adjust, edit.horizontal(ValueRowKind.Adjust))
        assertTrue(edit.back())
        assertEquals(ValueRowHorizontal.Pass, edit.horizontal(null))
    }

    @Test
    fun `a new row's claim ends edit mode`() {
        edit.claim(row, ValueRowKind.Adjust)
        edit.confirm()

        edit.claim(Any(), ValueRowKind.Adjust)

        assertFalse(edit.editing)
    }

    @Test
    fun `the same row claiming again keeps edit mode`() {
        edit.claim(row, ValueRowKind.Adjust)
        edit.confirm()

        edit.claim(row, ValueRowKind.Adjust)

        assertTrue(edit.editing)
    }

    @Test
    fun `releasing a control drawn over the row hands the row back`() {
        val modalControl = Any()
        edit.claim(row, ValueRowKind.Adjust)
        edit.claim(modalControl, ValueRowKind.Picker)

        edit.release(modalControl)

        assertEquals(ValueRowKind.Adjust, edit.focusedKind)
    }

    @Test
    fun `releasing the edited row ends edit mode and its claim`() {
        edit.claim(row, ValueRowKind.Adjust)
        edit.confirm()

        edit.release(row)

        assertFalse(edit.editing)
        assertNull(edit.focusedKind)
    }

    @Test
    fun `an old row releasing after the new row claimed leaves the new claim in place`() {
        val next = Any()
        edit.claim(row, ValueRowKind.Adjust)
        edit.claim(next, ValueRowKind.Picker)

        edit.release(row)

        assertEquals(ValueRowKind.Picker, edit.focusedKind)
    }
}
