package com.nendo.argosy.data.emulator

import com.nendo.argosy.data.emulator.definitions.BundledEmulatorDefinitions
import com.nendo.argosy.data.platform.PlatformDefinitions
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class ForkEmulatorRegistryTest {

    @Before
    fun setUp() {
        BundledEmulatorDefinitions.publish()
    }

    @After
    fun tearDown() {
        CustomEmulatorOverlays.clear()
    }

    @Test
    fun `Vita3K+ is detected by its own package and launches the shared Emulator activity`() {
        val plus = EmulatorRegistry.getByPackage("org.vita3kplus.emulator")!!
        assertEquals("vita3k-plus", plus.id)
        assertEquals("org.vita3k.emulator.Emulator", (plus.launchConfig as LaunchConfig.Vita3K).activityClass)
        assertTrue(EmulatorRegistry.getRecommendedEmulators()["vita"]!!.contains("vita3k-plus"))
        assertTrue(
            SavePathRegistry.getConfigByPackage("org.vita3kplus.emulator")!!
                .defaultPaths.single().contains("Android/data/org.vita3kplus.emulator/")
        )
    }

    @Test
    fun `XenDroid+ is detected by its own package and launches like XenDroid`() {
        val plus = EmulatorRegistry.getByPackage("xendroid.compose.fork")!!
        val original = EmulatorRegistry.getById("xendroid")!!
        assertEquals("xendroid-plus", plus.id)
        assertEquals(original.launchAction, plus.launchAction)
        assertEquals(original.launchConfig, plus.launchConfig)
        assertTrue(EmulatorRegistry.getRecommendedEmulators()["xbox360"]!!.contains("xendroid-plus"))
        assertTrue(
            SavePathRegistry.getConfigByPackage("xendroid.compose.fork")!!
                .defaultPaths.single().contains("Android/data/xendroid.compose.fork/")
        )
    }

    @Test
    fun `azahar-rf is an Azahar build and finds its saves in its own data folder`() {
        val family = EmulatorRegistry.findFamilyForPackage("io.github.rfandango.azahar")!!
        assertEquals("azahar", family.baseId)
        assertTrue(
            SavePathRegistry.getConfig(family.baseId)!!
                .defaultPaths.any { it.contains("Android/data/io.github.rfandango.azahar/") }
        )
    }

    @Test
    fun `Joey64 opens roms by content uri and shares Mupen64Plus-Next saves on the server`() {
        val joey = EmulatorRegistry.getByPackage("com.joeysretro.joey64")!!
        assertEquals(LaunchConfig.FileUri, joey.launchConfig)
        assertTrue(EmulatorRegistry.getRecommendedEmulators()["n64"]!!.contains(joey.id))
        assertEquals("mupen64plus_next", EmulatorRegistry.toServerEmulator(joey.id, null))
        assertEquals(
            listOf("{anyStorage}/Joey64/saves"),
            SavePathRegistry.getConfigByPackage("com.joeysretro.joey64")!!.defaultPaths
        )
    }

    @Test
    fun `PS3 roms include chd images`() {
        assertTrue("chd" in PlatformDefinitions.getBySlug("ps3")!!.extensions)
    }
}
