package com.nendo.argosy.ui.screens.home.columns

import com.nendo.argosy.ui.theme.generated.ComponentDefaults
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ColumnsOrbsTest {

    private val tokens = ComponentDefaults.HomeColumns
    private val dust = columnsDustOrbs()
    private val soft = columnsSoftOrbs()

    @Test
    fun `the backdrop holds three soft orbs and thirty small ones`() {
        assertEquals(3, soft.size)
        assertEquals(30, dust.size)
    }

    @Test
    fun `the scatter is the same on every run`() {
        assertEquals(dust, columnsDustOrbs())
    }

    @Test
    fun `one small orb in five is a larger brighter one`() {
        val pixies = dust.filterIndexed { index, _ -> index % 5 == 0 }
        val specks = dust.filterIndexed { index, _ -> index % 5 != 0 }

        assertEquals(6, pixies.size)
        assertTrue(pixies.minOf { it.radiusRatio } > specks.maxOf { it.radiusRatio })
        assertTrue(pixies.minOf { it.alpha } > specks.maxOf { it.alpha })
    }

    @Test
    fun `small orbs vary in size and strength`() {
        val specks = dust.filterIndexed { index, _ -> index % 5 != 0 }

        assertTrue(specks.map { it.radiusRatio }.distinct().size > specks.size / 2)
        assertTrue(specks.map { it.alpha }.distinct().size > specks.size / 2)
        assertTrue(specks.all { it.alpha in 0f..1f })
    }

    @Test
    fun `small orbs are far smaller than the soft ones`() {
        assertTrue(dust.maxOf { it.radiusRatio } < soft.minOf { it.radiusRatio })
    }

    @Test
    fun `small orbs loop faster than the soft ones`() {
        assertTrue(dust.maxOf { it.periodSeconds } < soft.minOf { it.periodSeconds })
    }

    @Test
    fun `an orb never strays further from its anchor than its orbit`() {
        (soft + dust).forEach { orb ->
            listOf(0f, 3.5f, 17f, 250f).forEach { seconds ->
                val center = columnsOrbCenter(orb, seconds)
                assertTrue(kotlin.math.abs(center.x - orb.anchorX) <= orb.orbitX + EPSILON)
                assertTrue(kotlin.math.abs(center.y - orb.anchorY) <= orb.orbitY + EPSILON)
            }
        }
    }

    @Test
    fun `an orb returns to its place after one period`() {
        val orb = dust.first()
        val start = columnsOrbCenter(orb, 0f)
        val lap = columnsOrbCenter(orb, orb.periodSeconds)

        assertEquals(start.x, lap.x, LOOP_EPSILON)
        assertEquals(start.y, lap.y, LOOP_EPSILON)
    }

    @Test
    fun `each input adds energy up to the cap`() {
        val once = kickedOrbEnergy(0f)
        val twice = kickedOrbEnergy(once)

        assertEquals(tokens.orbKickEnergy, once, EPSILON)
        assertEquals(1f, twice, EPSILON)
        assertEquals(1f, kickedOrbEnergy(twice), EPSILON)
    }

    @Test
    fun `energy settles toward rest and never rises on its own`() {
        val after = settledOrbEnergy(1f, 1f)
        val later = settledOrbEnergy(1f, 5f)

        assertTrue(after < 1f)
        assertTrue(later < after)
        assertTrue(later < 0.01f)
        assertEquals(1f, settledOrbEnergy(1f, 0f), EPSILON)
        assertEquals(1f, settledOrbEnergy(1f, -2f), EPSILON)
    }

    private companion object {
        const val EPSILON = 0.0001f
        const val LOOP_EPSILON = 0.001f
    }
}
