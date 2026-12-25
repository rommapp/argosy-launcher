package com.nendo.argosy.data.emulator

import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import com.nendo.argosy.data.emulator.definitions.BundledEmulatorDefinitions
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test

class EmulatorRootIdentityTest {

    @Before
    fun setUp() {
        BundledEmulatorDefinitions.publish()
    }

    @After
    fun tearDown() {
        CustomEmulatorOverlays.clear()
    }

    @Suppress("DEPRECATION")
    private fun resolverWith(packageName: String, label: String, version: String): Pair<EmulatorResolver, EmulatorDetector> {
        val appInfo = ApplicationInfo()
        val info = PackageInfo().apply {
            this.packageName = packageName
            versionName = version
            applicationInfo = appInfo
        }
        val packageManager = mockk<PackageManager>()
        every { packageManager.getPackageInfo(any<String>(), any<Int>()) } throws PackageManager.NameNotFoundException()
        every { packageManager.getPackageInfo(packageName, any<Int>()) } returns info
        every { packageManager.getApplicationLabel(appInfo) } returns label
        every { packageManager.getInstalledPackages(any<Int>()) } returns listOf(info)
        val context = mockk<Context>(relaxed = true)
        every { context.packageName } returns "com.nendo.argosy"
        every { context.packageManager } returns packageManager
        val detector = EmulatorDetector(context, mockk(relaxed = true))
        runBlocking { detector.detectEmulators() }
        return EmulatorResolver(detector, mockk(relaxed = true), mockk(relaxed = true), mockk(relaxed = true), mockk(relaxed = true)) to detector
    }

    @Test
    fun `both Cemu builds keep their saves under the cemu root`() {
        assertEquals("cemu", resolverWith("info.cemu.cemu", "Cemu", "2.6").first.resolveEmulatorId("info.cemu.cemu"))
        assertEquals("cemu", resolverWith("info.cemu.cemu", "Cemu", "2.6.1").first.resolveEmulatorId("info.cemu.cemu"))
    }

    @Test
    fun `a fork keeps its saves under the root and its own name on screen`() {
        val resolver = resolverWith("info.cemu.cemu.watermelonu", "WatermelonU", "2.6.097020d-0.0.1").first

        assertEquals("cemu", resolver.resolveEmulatorId("info.cemu.cemu.watermelonu"))
        assertEquals("WatermelonU", resolver.displayNameFor("info.cemu.cemu.watermelonu"))
        assertEquals(null, resolver.displayNameFor("com.example.unknown"))
    }

    @Test
    fun `NetherSX2 keeps its saves under aethersx2 and its BIOS under its own id`() {
        val (resolver, detector) = resolverWith("xyz.aethersx2.android", "NetherSX2", "1.5")
        val nether = detector.getByPackage("xyz.aethersx2.android")!!

        assertEquals("nethersx2", nether.id)
        assertEquals("aethersx2", resolver.resolveEmulatorId("xyz.aethersx2.android"))
        assertEquals("aethersx2", resolver.canonicalEmulatorId(nether))
        assertEquals("nethersx2", resolver.biosEmulatorId(nether))
    }

    @Test
    fun `Dolphin MMJR keeps its saves under dolphin, where the family match filed them`() {
        val (resolver, detector) = resolverWith("org.dolphinemu.mmjr", "Dolphin MMJR", "5.0")
        val mmjr = detector.getByPackage("org.dolphinemu.mmjr")!!

        assertEquals("dolphin_mmjr", mmjr.id)
        assertEquals("dolphin", resolver.resolveEmulatorId("org.dolphinemu.mmjr"))
        assertEquals("dolphin", resolver.canonicalEmulatorId(mmjr))
    }

    @Test
    fun `every build of an emulator labels its server saves with the root`() {
        assertEquals("cemu", EmulatorRegistry.toServerEmulator("cemu_dualscreen", null))
        assertEquals("cemu", EmulatorRegistry.toServerEmulator("cemu", null))
        assertEquals("aethersx2", EmulatorRegistry.toServerEmulator("nethersx2", null))
        assertEquals("duckstation", EmulatorRegistry.toServerEmulator("duckstation", null))
    }
}
