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

class BananaNativeTest {

    private val files = "/storage/emulated/0/Android/data/dev.bananative.android/files"

    @Before
    fun setUp() {
        BundledEmulatorDefinitions.publish()
    }

    @After
    fun tearDown() {
        CustomEmulatorOverlays.clear()
    }

    @Test
    fun `the package resolves to a Switch 2 entry offered after Eden NX2`() {
        val def = requireNotNull(EmulatorRegistry.getByPackage("dev.bananative.android"))

        assertEquals("banana_native", def.id)
        assertEquals(setOf("switch2"), def.supportedPlatforms)
        assertFalse(def.drawsBothScreens)
        assertEquals(
            ReleaseSource.Gitea("https://git.eden-emu.dev", "Wick3dPhant0m/BananaNative"),
            def.releaseSource
        )
        assertEquals(listOf("eden_nx2", "banana_native"), EmulatorRegistry.getRecommendedEmulators().getValue("switch2"))
    }

    @Test
    fun `it launches the frontend alias with the nup path in game`() {
        val def = requireNotNull(EmulatorRegistry.getById("banana_native"))
        val config = def.launchConfig as LaunchConfig.Custom

        assertEquals(android.content.Intent.ACTION_MAIN, def.launchAction)
        assertEquals("dev.bananative.android.Launch", config.activityClass)
        assertEquals(mapOf("game" to ExtraValue.FilePath), config.intentExtras)
    }

    @Test
    fun `Switch 2 saves route through the peanuts layout rooted at its files folder`() {
        assertEquals("peanuts", SigilSaveHandler.layoutFor("banana_native", "switch2"))
        assertNull(SigilSaveHandler.layoutFor("banana_native", "switch"))
        assertNull(SigilSaveHandler.layoutFor("eden_nx2", "switch2"))
        assertEquals(files, SigilSaveHandler.rootFor("$files/saves", "peanuts"))
        val config = requireNotNull(SavePathRegistry.getConfigForPlatformByPackage("dev.bananative.android", "switch2"))
        assertEquals("banana_native", config.emulatorId)
        assertEquals("{extStorage}/Android/data/{package}/files/saves", config.defaultPaths.single())
    }

    @Test
    fun `the saves anchor protects the Banana Native save tree`() {
        assertTrue(SigilSaveHandler.isProtectedSavePath("$files/saves"))
        assertFalse(SigilSaveHandler.isProtectedSavePath("/storage/emulated/0/Android/data/dev.eden.nx2/files/saves"))
    }
}
