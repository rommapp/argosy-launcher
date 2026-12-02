package com.nendo.argosy.domain.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class GridSectionsTest {

    private val starts = setOf(10, 3)

    @Test
    fun `a line before the first section belongs to none`() {
        assertNull(sectionStartFor(2, starts))
    }

    @Test
    fun `a line inside a section belongs to that section`() {
        assertEquals(3, sectionStartFor(3, starts))
        assertEquals(3, sectionStartFor(9, starts))
    }

    @Test
    fun `a line after the last start belongs to the last section`() {
        assertEquals(10, sectionStartFor(10, starts))
        assertEquals(10, sectionStartFor(500, starts))
    }

    @Test
    fun `with no sections every line belongs to none`() {
        assertNull(sectionStartFor(0, emptySet()))
    }

    private val bands = listOf(0..0, 1..3, 4..4, 5..7)

    @Test
    fun `a start inside a band snaps back to the band's first line`() {
        assertEquals(1, snapSectionStart(2, bands))
        assertEquals(5, snapSectionStart(7, bands))
    }

    @Test
    fun `a start on a band's first line is kept`() {
        assertEquals(4, snapSectionStart(4, bands))
        assertEquals(0, snapSectionStart(0, bands))
    }

    @Test
    fun `a start past every band is kept and a negative start becomes zero`() {
        assertEquals(12, snapSectionStart(12, bands))
        assertEquals(0, snapSectionStart(-3, bands))
    }
}
