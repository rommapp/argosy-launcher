package com.nendo.argosy.libretro.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class SpeedrunTimerStepTest {

    @Test
    fun `reference width and wider draws the hero step`() {
        assertEquals(SpeedrunTimerStep.Hero, speedrunTimerStep(280f))
        assertEquals(SpeedrunTimerStep.Hero, speedrunTimerStep(392f))
    }

    @Test
    fun `between compact and reference draws the screen title step`() {
        assertEquals(SpeedrunTimerStep.ScreenTitle, speedrunTimerStep(279.9f))
        assertEquals(SpeedrunTimerStep.ScreenTitle, speedrunTimerStep(200f))
    }

    @Test
    fun `narrower than compact draws the section title step`() {
        assertEquals(SpeedrunTimerStep.SectionTitle, speedrunTimerStep(199.9f))
        assertEquals(SpeedrunTimerStep.SectionTitle, speedrunTimerStep(0f))
    }
}
