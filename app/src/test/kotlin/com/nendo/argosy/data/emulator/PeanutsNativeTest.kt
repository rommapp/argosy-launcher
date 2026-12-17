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

class PeanutsNativeTest {

    private val peanuts: EmulatorDef
        get() = requireNotNull(EmulatorRegistry.getById("peanuts"))

    @Before
    fun setUp() {
        BundledEmulatorDefinitions.publish()
    }

    @After
    fun tearDown() {
        CustomEmulatorOverlays.clear()
    }

    @Test
    fun `the package resolves to a Switch-only entry that draws its own second screen`() {
        val def = requireNotNull(EmulatorRegistry.getByPackage("dev.nxnative.android.peanuts"))

        assertEquals("peanuts", def.id)
        assertEquals(setOf("switch"), def.supportedPlatforms)
        assertTrue(def.drawsBothScreens)
        assertEquals(ReleaseSource.GitHub("igawa6/peanuts-native"), def.releaseSource)
        assertTrue("peanuts" in EmulatorRegistry.getRecommendedEmulators().getValue("switch"))
    }

    @Test
    fun `the launch names Peanuts' launch activity and carries the title id`() {
        val command = requireNotNull(peanutsLaunchCommand(peanuts, "0100F2C0115B6000"))

        assertEquals("dev.nxnative.android.peanuts", command.packageName)
        assertEquals("dev.peanuts.launch.LaunchActivity", command.activityClass)
        assertNull(command.dataUri)
        assertEquals(listOf(ResolvedExtra.StringExtra("title_id", "0100F2C0115B6000")), command.extras)
    }

    @Test
    fun `an update title id launches as its base application id`() {
        val command = requireNotNull(peanutsLaunchCommand(peanuts, "0100f2c0115b6800"))

        assertEquals(listOf(ResolvedExtra.StringExtra("title_id", "0100F2C0115B6000")), command.extras)
    }

    @Test
    fun `no title id or another emulator builds no launch`() {
        assertNull(peanutsLaunchCommand(peanuts, null))
        assertNull(peanutsLaunchCommand(peanuts, " "))
        assertNull(peanutsLaunchCommand(requireNotNull(EmulatorRegistry.getById("eden")), "0100F2C0115B6000"))
    }

    @Test
    fun `save sync routes it through the peanuts layout rooted at its files folder`() {
        val files = "/storage/emulated/0/Android/data/dev.nxnative.android.peanuts/files"

        assertEquals("peanuts", SigilSaveHandler.layoutFor("peanuts", "switch"))
        assertEquals(files, SigilSaveHandler.rootFor("$files/saves", "peanuts"))
        assertEquals("peanuts", SavePathRegistry.canonicalConfigId("peanuts", "dev.nxnative.android.peanuts"))
    }

    @Test
    fun `the saves anchor protects only the Peanuts save tree`() {
        val files = "/storage/emulated/0/Android/data/dev.nxnative.android.peanuts/files"

        assertTrue(SigilSaveHandler.isProtectedSavePath("$files/saves"))
        assertFalse(SigilSaveHandler.isProtectedSavePath("/storage/emulated/0/RetroArch/saves/Game.srm"))
    }
}
