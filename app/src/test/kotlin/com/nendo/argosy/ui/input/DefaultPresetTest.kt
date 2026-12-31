package com.nendo.argosy.ui.input

import com.nendo.argosy.core.input.SoundType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DefaultPresetTest {

    private val heard = SoundType.entries - SoundType.SILENT

    @Test
    fun `every sound has a default in both looks`() {
        heard.forEach { type ->
            assertTrue(type.name, defaultPresetFor(type, inPixels = false)?.resourceId != null)
            assertTrue(type.name, defaultPresetFor(type, inPixels = true)?.resourceId != null)
        }
    }

    @Test
    fun `the two looks share no default`() {
        val normal = heard.mapNotNull { defaultPresetFor(it, inPixels = false) }.toSet()
        val pixels = heard.mapNotNull { defaultPresetFor(it, inPixels = true) }.toSet()

        assertEquals(emptySet<SoundPreset>(), normal intersect pixels)
    }
}
