package com.nendo.argosy.data.emulator

import com.nendo.argosy.data.emulator.definitions.BundledEmulatorDefinitions
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class SuperZsnesRegistryTest {

    private val superZsnes by lazy { EmulatorRegistry.getByPackage("com.zsnes.superzsnes")!! }

    @Before
    fun setUp() {
        BundledEmulatorDefinitions.publish()
    }

    @After
    fun tearDown() {
        CustomEmulatorOverlays.clear()
    }

    @Test
    fun `Super ZSNES is a SNES emulator offered after the RetroArch choices`() {
        assertEquals(EmulatorRegistry.SUPER_ZSNES_ID, superZsnes.id)
        assertTrue("snes" in superZsnes.supportedPlatforms)
        assertTrue(EmulatorRegistry.getForPlatform("snes").any { it.id == EmulatorRegistry.SUPER_ZSNES_ID })
        assertEquals(EmulatorRegistry.SUPER_ZSNES_ID, EmulatorRegistry.getRecommendedEmulators()["snes"]?.last())
    }

    @Test
    fun `Super ZSNES opens the rom as an external storage document in its Unity activity`() {
        val config = superZsnes.launchConfig as LaunchConfig.Custom
        assertEquals("com.unity3d.player.UnityPlayerActivity", config.activityClass)
        assertEquals(RomBindingFormat.DOCUMENT_URI, config.defaultDataBinding)
        assertTrue(config.documentInRomFolderTree)
        assertEquals("Document URI (SAF)", config.bindingDefaults(superZsnes).data)
    }

    @Test
    fun `Super ZSNES has one definition`() {
        assertEquals(1, EmulatorRegistry.getAll().count { it.packageName == "com.zsnes.superzsnes" })
    }

    @Test
    fun `Super ZSNES saves sync as an srm beside the rom`() {
        val config = SavePathRegistry.getConfigForPlatformByPackage("com.zsnes.superzsnes", "snes")!!
        assertEquals(EmulatorRegistry.SUPER_ZSNES_ID, config.emulatorId)
        assertTrue(config.savesBesideRom)
        assertEquals(listOf("srm"), config.saveExtensions)
        assertTrue(config.defaultPaths.isEmpty())
    }
}
