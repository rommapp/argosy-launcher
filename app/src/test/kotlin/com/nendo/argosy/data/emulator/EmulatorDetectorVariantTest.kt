package com.nendo.argosy.data.emulator

import android.content.Context
import android.content.pm.ActivityInfo
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import com.nendo.argosy.data.emulator.definitions.BundledEmulatorDefinitions
import com.nendo.argosy.data.emulator.definitions.CustomEmulatorOverlayBuilder
import com.nendo.argosy.data.emulator.definitions.DefinitionFileContent
import com.nendo.argosy.data.emulator.definitions.DefinitionTier
import com.nendo.argosy.data.emulator.definitions.EmulatorDefinitionLoader
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test

class EmulatorDetectorVariantTest {

    @After
    fun tearDown() {
        CustomEmulatorOverlays.clear()
    }

    @Suppress("DEPRECATION")
    private fun detector(packageName: String, label: String, version: String, activities: List<String> = emptyList()): EmulatorDetector {
        val appInfo = ApplicationInfo()
        val info = PackageInfo().apply {
            this.packageName = packageName
            versionName = version
            applicationInfo = appInfo
            this.activities = activities.map { name -> ActivityInfo().apply { this.name = name } }.toTypedArray()
        }
        val packageManager = mockk<PackageManager>()
        every { packageManager.getPackageInfo(any<String>(), any<Int>()) } throws PackageManager.NameNotFoundException()
        every { packageManager.getPackageInfo(packageName, any<Int>()) } returns info
        every { packageManager.getApplicationLabel(appInfo) } returns label
        every { packageManager.getInstalledPackages(any<Int>()) } returns listOf(info)
        val context = mockk<Context>(relaxed = true)
        every { context.packageName } returns "com.nendo.argosy"
        every { context.packageManager } returns packageManager
        return EmulatorDetector(context, mockk(relaxed = true))
    }

    @Test
    fun `plain Cemu is detected and looked up as cemu, not the dual-screen fork`() = runBlocking {
        BundledEmulatorDefinitions.publish()
        val detector = detector("info.cemu.cemu", "Cemu", "2.6")
        detector.detectEmulators()

        assertEquals("cemu", detector.getByPackage("info.cemu.cemu")?.id)
    }

    @Test
    fun `AzaharPlus is told apart from Azahar's Play build on the shared package by its version`() = runBlocking {
        BundledEmulatorDefinitions.publish()
        val plus = detector("io.github.lime3ds.android", "Azahar", "2124.3-vanilla")
        plus.detectEmulators()
        val play = detector("io.github.lime3ds.android", "Azahar", "2124.3-googleplay")
        play.detectEmulators()

        assertEquals("azaharplus", plus.getByPackage("io.github.lime3ds.android")?.id)
        assertEquals("AzaharPlus", plus.getByPackage("io.github.lime3ds.android")?.displayName)
        assertEquals("azahar_io_github_lime3ds_android", play.getByPackage("io.github.lime3ds.android")?.id)
    }

    @Test
    fun `a family build carries the installed app's own name`() = runBlocking {
        BundledEmulatorDefinitions.publish()
        val detector = detector("io.github.rfandango.azahar", "Azahar RF", "333d9c782-vanilla")
        detector.detectEmulators()

        val fork = detector.getByPackage("io.github.rfandango.azahar")
        assertEquals("azahar_io_github_rfandango_azahar", fork?.id)
        assertEquals("Azahar RF", fork?.displayName)
    }

    @Test
    fun `the dual-screen fork is detected by its version and shares the cemu root`() = runBlocking {
        BundledEmulatorDefinitions.publish()
        val detector = detector("info.cemu.cemu", "Cemu", "2.6.1")
        detector.detectEmulators()

        val def = detector.getByPackage("info.cemu.cemu")
        assertEquals("cemu_dualscreen", def?.id)
        assertEquals("cemu", def?.saveRootId)
    }

    @Test
    fun `WatermelonU is its own app and shares the cemu root`() = runBlocking {
        BundledEmulatorDefinitions.publish()
        val detector = detector("info.cemu.cemu.watermelonu", "WatermelonU", "2.6.097020d-0.0.1")
        detector.detectEmulators()

        val def = detector.getByPackage("info.cemu.cemu.watermelonu")
        assertEquals("cemu_watermelonu", def?.id)
        assertEquals("cemu", def?.saveRootId)
    }

    @Test
    fun `NetherSX2 is detected by its label and shares the aethersx2 root`() = runBlocking {
        BundledEmulatorDefinitions.publish()
        val detector = detector("xyz.aethersx2.android", "NetherSX2", "1.5")
        detector.detectEmulators()

        val def = detector.getByPackage("xyz.aethersx2.android")
        assertEquals("nethersx2", def?.id)
        assertEquals("aethersx2", def?.saveRootId)
    }

    @Test
    fun `a match activity claims the app among defs sharing its package`() = runBlocking {
        val bundle = """
            {"schemaVersion": "3.8.0", "emulators": [
              {"id": "shared_a", "displayName": "Shared", "platforms": ["psp"], "packageName": "com.tencent.ig",
               "match": {"activity": "a.Main"}},
              {"id": "shared_b", "displayName": "Shared", "platforms": ["psp"], "packageName": "com.tencent.ig",
               "match": {"activity": "b.Main"}}
            ]}
        """.trimIndent()
        val result = EmulatorDefinitionLoader.load(
            listOf(DefinitionFileContent("b.jsonc", bundle)),
            DefinitionTier.Trusted,
            appVersion = null
        )
        CustomEmulatorOverlays.publish(
            CustomEmulatorOverlay(CustomEmulatorOverlayBuilder.buildLayer(result, DefinitionTier.Trusted), EmulatorDefinitionLayer.EMPTY)
        )
        val detector = detector("com.tencent.ig", "PUBG", "1.0", activities = listOf("b.Main", "other.Activity"))
        detector.detectEmulators()

        assertEquals("shared_b", detector.getByPackage("com.tencent.ig")?.id)
    }
}
