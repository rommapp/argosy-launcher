package com.nendo.argosy.data.emulator

import com.nendo.argosy.data.emulator.definitions.BundledEmulatorDefinitions
import com.nendo.argosy.data.sync.platform.SigilSaveHandler
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class PizzaBoyScRegistryTest {

    private val packages = mapOf(
        "pizza_boy_sc" to "it.dbtecno.pizzaboyscbasic",
        "pizza_boy_sc_pro" to "it.dbtecno.pizzaboyscpro"
    )

    @Before
    fun setUp() {
        BundledEmulatorDefinitions.publish()
    }

    @After
    fun tearDown() {
        CustomEmulatorOverlays.clear()
    }

    @Test
    fun `both apps open Genesis, Master System and Game Gear games through rom_uri`() {
        for ((id, pkg) in packages) {
            val emulator = EmulatorRegistry.getByPackage(pkg)!!
            assertEquals(id, emulator.id)
            assertEquals(setOf("genesis", "sms", "gg"), emulator.supportedPlatforms)
            val config = emulator.launchConfig as LaunchConfig.Custom
            assertEquals("$pkg.MainActivity", config.activityClass)
            assertEquals(ExtraValue.FileUriString, config.intentExtras["rom_uri"])
        }
    }

    @Test
    fun `the built-in player stays first`() {
        for (platform in listOf("genesis", "sms", "gg")) {
            assertEquals(EmulatorRegistry.BUILTIN_ID, EmulatorRegistry.getRecommendedEmulators().getValue(platform).first())
        }
    }

    @Test
    fun `Basic syncs Genesis saves and Pro none, whose save folder is unconfirmed`() {
        assertTrue(SavePathRegistry.canSyncWithSettings("pizza_boy_sc", saveSyncEnabled = true, platformSlug = "genesis"))
        assertFalse(SavePathRegistry.canSyncWithSettings("pizza_boy_sc_pro", saveSyncEnabled = true, platformSlug = "genesis"))
        assertNull(SavePathRegistry.getConfigForPlatform("pizza_boy_sc_pro", "genesis"))
        assertNull(SavePathRegistry.getConfigForPlatformByPackage(packages.getValue("pizza_boy_sc_pro"), "genesis"))
    }

    @Test
    fun `only Genesis has a save rule, each from the app's own folder and through Sigil`() {
        for ((id, pkg) in packages) {
            val saves = SavePathRegistry.getConfigForPlatformIncludingUnsupported(id, "genesis")
            assertEquals(listOf("{extStorage}/Android/data/$pkg/files/save"), saves?.defaultPaths)
            assertEquals(SigilSaveHandler.PIZZABOY_SC_LAYOUT, SigilSaveHandler.layoutFor(id, "genesis"))
            for (platform in listOf("sms", "gg")) {
                assertNull(SavePathRegistry.getConfigForPlatform(id, platform))
                assertNull(SigilSaveHandler.layoutFor(id, platform))
            }
            assertNull(StatePathRegistry.getConfig(id))
        }
    }
}
