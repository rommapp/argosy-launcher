package com.nendo.argosy.ui.components

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class StorageSizeScaleTest {

    private val mb = 1024L * 1024L
    private val gb = 1024L * mb

    @Test
    fun `a mixed library uses every break point and ends at the largest platform`() {
        val scale = StorageSizeScale.forLargest(64L * gb)

        assertEquals(listOf(100L * mb, gb, 10L * gb, 64L * gb), scale.stepEnds)
        assertEquals(listOf(0.25f, 0.5f, 0.75f), scale.tickFractions())
    }

    @Test
    fun `a break point no platform passes is not offered`() {
        val scale = StorageSizeScale.forLargest(600L * mb)

        assertEquals(listOf(100L * mb, 600L * mb), scale.stepEnds)
        assertEquals(listOf(100L * mb), scale.breakPoints)
    }

    @Test
    fun `a largest platform sitting on a break point ends the scale there`() {
        assertEquals(listOf(100L * mb, gb), StorageSizeScale.forLargest(gb).stepEnds)
    }

    @Test
    fun `a library of small games is one step measured against its largest platform`() {
        val scale = StorageSizeScale.forLargest(40L * mb)

        assertEquals(listOf(40L * mb), scale.stepEnds)
        assertTrue(scale.tickFractions().isEmpty())
        assertEquals(0.5f, scale.fractionOf(20L * mb, minFill = 0f), 0.001f)
    }

    @Test
    fun `each break point lands on its tick and the largest platform fills the bar`() {
        val scale = StorageSizeScale.forLargest(64L * gb)

        assertEquals(0.25f, scale.fractionOf(100L * mb, minFill = 0f), 0.001f)
        assertEquals(0.5f, scale.fractionOf(gb, minFill = 0f), 0.001f)
        assertEquals(0.75f, scale.fractionOf(10L * gb, minFill = 0f), 0.001f)
        assertEquals(1f, scale.fractionOf(64L * gb, minFill = 0f), 0.001f)
    }

    @Test
    fun `the fill grows with size inside a step`() {
        val scale = StorageSizeScale.forLargest(64L * gb)

        val small = scale.fractionOf(200L * mb, minFill = 0f)
        val large = scale.fractionOf(900L * mb, minFill = 0f)

        assertTrue(small > 0.25f)
        assertTrue(large > small)
        assertTrue(large < 0.5f)
    }

    @Test
    fun `a platform that holds any files shows at least the short fill`() {
        val scale = StorageSizeScale.forLargest(64L * gb)

        assertEquals(0.04f, scale.fractionOf(1L, minFill = 0.04f), 0.0001f)
    }

    @Test
    fun `an empty platform and an empty library draw nothing`() {
        assertEquals(0f, StorageSizeScale.forLargest(64L * gb).fractionOf(0L, minFill = 0.04f), 0f)
        assertEquals(0f, StorageSizeScale.forLargest(0L).fractionOf(5L * mb, minFill = 0.04f), 0f)
    }

    @Test
    fun `a size past the largest platform stays a full bar`() {
        assertEquals(1f, StorageSizeScale.forLargest(2L * gb).fractionOf(9L * gb, minFill = 0f), 0.001f)
    }
}
