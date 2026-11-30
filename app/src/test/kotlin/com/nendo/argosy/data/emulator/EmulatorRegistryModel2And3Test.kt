package com.nendo.argosy.data.emulator

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class EmulatorRegistryModel2And3Test {

    @Test
    fun `Model 2 runs on RetroArch's current MAME core`() {
        assertEquals("mamearcade", EmulatorRegistry.getPreferredCore("model2"))
        assertEquals(listOf("mamearcade"), EmulatorRegistry.getRetroArchCorePatterns()["model2"])
    }

    @Test
    fun `Model 3 runs on RetroArch's Supermodel core`() {
        assertEquals("supermodel", EmulatorRegistry.getPreferredCore("model3"))
        assertEquals(listOf("supermodel"), EmulatorRegistry.getRetroArchCorePatterns()["model3"])
    }

    @Test
    fun `both are recommended for RetroArch`() {
        listOf("model2", "model3").forEach { slug ->
            assertTrue(slug, "retroarch" in EmulatorRegistry.getRecommendedEmulators()[slug].orEmpty())
        }
    }
}
