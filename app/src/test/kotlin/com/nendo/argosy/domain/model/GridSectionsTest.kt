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

    @Test
    fun `lines before every stored start belong to the implicit first section`() {
        assertEquals(0, sectionHolding(2, starts))
        assertEquals(0, sectionHolding(7, emptySet()))
        assertEquals(3, sectionHolding(9, starts))
        assertEquals(10, sectionHolding(40, starts))
    }

    @Test
    fun `a new section begins at the start of the band holding the cursor`() {
        assertEquals(1, newSectionStart(3, bands, emptySet()))
        assertEquals(5, newSectionStart(6, bands, setOf(1)))
        assertEquals(12, newSectionStart(12, bands, emptySet()))
    }

    @Test
    fun `no new section where one already begins, the first line included`() {
        assertNull(newSectionStart(0, bands, emptySet()))
        assertNull(newSectionStart(2, bands, setOf(1)))
        assertNull(newSectionStart(7, bands, setOf(5)))
    }

    @Test
    fun `a deleted section merges into the nearest earlier one`() {
        assertEquals(3, mergeTargetFor(10, starts))
        assertEquals(0, mergeTargetFor(3, starts))
        assertEquals(0, mergeTargetFor(4, emptySet()))
    }

    @Test
    fun `the first section has nothing to merge into`() {
        assertNull(mergeTargetFor(0, starts))
        assertNull(mergeTargetFor(0, setOf(0, 3)))
    }
}
