package com.nendo.argosy.data.emulator

import org.junit.Assert.assertEquals
import org.junit.Test

class SavePathRegistryArcadeTest {

    @Test
    fun `an arcade game keeps the RetroArch core it runs on for its save folder`() {
        listOf("fbneo", "mamearcade", "mame2003_plus", "mame2010", "fbalpha2012").forEach { core ->
            assertEquals(core, core, SavePathRegistry.getRetroArchCore("arcade", core))
        }
    }

    @Test
    fun `an unknown arcade core falls back to FBNeo`() {
        assertEquals("fbneo", SavePathRegistry.getRetroArchCore("arcade", "not_a_core"))
    }

    @Test
    fun `no core chosen falls back to FBNeo`() {
        assertEquals("fbneo", SavePathRegistry.getRetroArchCore("arcade", null))
    }
}
