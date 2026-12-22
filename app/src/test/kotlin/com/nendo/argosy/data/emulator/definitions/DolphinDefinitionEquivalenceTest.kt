package com.nendo.argosy.data.emulator.definitions

import android.content.Intent
import com.nendo.argosy.data.emulator.CustomEmulatorOverlays
import com.nendo.argosy.data.emulator.EmulatorDef
import com.nendo.argosy.data.emulator.EmulatorFamily
import com.nendo.argosy.data.emulator.EmulatorRegistry
import com.nendo.argosy.data.emulator.ExtraValue
import com.nendo.argosy.data.emulator.LaunchConfig
import com.nendo.argosy.data.emulator.LaunchMethod
import com.nendo.argosy.data.emulator.ReleaseSource
import com.nendo.argosy.data.emulator.SavePathConfig
import com.nendo.argosy.data.emulator.SavePathRegistry
import com.nendo.argosy.data.emulator.StatePathConfig
import com.nendo.argosy.data.emulator.StatePathRegistry
import com.nendo.argosy.data.emulator.StateSlotPattern
import com.nendo.argosy.data.sync.platform.SigilSaveHandler
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class DolphinDefinitionEquivalenceTest {

    private val dolphinLaunch = LaunchConfig.Custom(
        activityClass = "org.dolphinemu.dolphinemu.ui.main.MainActivity",
        intentExtras = mapOf("AutoStartFile" to ExtraValue.FileUri)
    )

    private val kotlinEmulators = listOf(
        EmulatorDef(
            id = "dolphin",
            packageName = "org.dolphinemu.dolphinemu",
            displayName = "Dolphin",
            supportedPlatforms = setOf("gc", "wii"),
            launchAction = Intent.ACTION_MAIN,
            launchConfig = dolphinLaunch,
            defaultLaunchMethod = LaunchMethod.SHELL,
            downloadUrl = "https://play.google.com/store/apps/details?id=org.dolphinemu.dolphinemu"
        ),
        EmulatorDef(
            id = "dolphin_handheld",
            packageName = "org.dolphinemu.handheld",
            displayName = "Dolphin (Handheld)",
            supportedPlatforms = setOf("gc", "wii"),
            launchAction = Intent.ACTION_MAIN,
            launchConfig = dolphinLaunch,
            downloadUrl = "https://dolphin-emu.org/download/",
            rootId = "dolphin"
        ),
        EmulatorDef(
            id = "dolphin_cs",
            packageName = "com.joeyos.dolphinemu",
            displayName = "DolphinCS",
            supportedPlatforms = setOf("gc", "wii"),
            launchAction = Intent.ACTION_MAIN,
            launchConfig = dolphinLaunch,
            downloadUrl = "https://github.com/JoeysRetroHandhelds/DolphinCS/releases",
            releaseSource = ReleaseSource.GitHub("JoeysRetroHandhelds/DolphinCS"),
            rootId = "dolphin"
        )
    )

    private val kotlinMmjrGcSaves = SavePathConfig(
        emulatorId = "dolphin_mmjr",
        defaultPaths = listOf(
            "{extStorage}/Android/data/org.dolphinemu.mmjr/files/GC",
            "{extStorage}/mmjr/GC",
            "{extStorage}/mmjr2-vbi/GC"
        ),
        saveExtensions = listOf("gci"),
        usesGciFormat = true,
        supported = true,
        handler = CustomSaveHandler.GC_GCI
    )

    private val kotlinMmjrWiiSaves = SavePathConfig(
        emulatorId = "dolphin_mmjr_wii",
        defaultPaths = listOf(
            "{extStorage}/Android/data/org.dolphinemu.mmjr/files/Wii/title/00010000",
            "{extStorage}/mmjr/Wii/title/00010000",
            "{extStorage}/mmjr2-vbi/Wii/title/00010000"
        ),
        saveExtensions = listOf("*"),
        usesFolderBasedSaves = true,
        supported = true,
        handler = CustomSaveHandler.WII_NAND
    )

    private val kotlinFamily = EmulatorFamily(
        baseId = "dolphin",
        displayNamePrefix = "Dolphin",
        packagePatterns = listOf("org.dolphinemu.*"),
        supportedPlatforms = setOf("gc", "wii"),
        launchAction = Intent.ACTION_MAIN,
        launchConfig = dolphinLaunch,
        downloadUrl = "https://dolphin-emu.org/download/"
    )

    private val kotlinGcSaves = SavePathConfig(
        emulatorId = "dolphin",
        defaultPaths = listOf(
            "{extStorage}/Android/data/org.dolphinemu.dolphinemu/files/GC",
            "{extStorage}/Android/data/org.dolphinemu.handheld/files/GC",
            "{extStorage}/Android/data/com.joeyos.dolphinemu/files/GC",
            "{extStorage}/dolphin-emu/GC"
        ),
        saveExtensions = listOf("gci"),
        usesGciFormat = true,
        supported = true,
        handler = CustomSaveHandler.GC_GCI
    )

    private val kotlinWiiSaves = SavePathConfig(
        emulatorId = "dolphin_wii",
        defaultPaths = listOf(
            "{extStorage}/Android/data/org.dolphinemu.dolphinemu/files/Wii/title/00010000",
            "{extStorage}/Android/data/org.dolphinemu.handheld/files/Wii/title/00010000",
            "{extStorage}/Android/data/com.joeyos.dolphinemu/files/Wii/title/00010000",
            "{extStorage}/dolphin-emu/Wii/title/00010000"
        ),
        saveExtensions = listOf("*"),
        usesFolderBasedSaves = true,
        supported = true,
        handler = CustomSaveHandler.WII_NAND
    )

    private val kotlinStates = StatePathConfig(
        emulatorId = "dolphin",
        defaultPaths = listOf(
            "{extStorage}/Android/data/org.dolphinemu.dolphinemu/files/StateSaves",
            "{extStorage}/Android/data/com.joeyos.dolphinemu/files/StateSaves",
            "{extStorage}/dolphin-emu/StateSaves"
        ),
        slotPattern = StateSlotPattern.NameAndSlot(separator = ".s", extension = ""),
        maxSlots = 10,
        supported = false
    )

    private val kotlinConfigIdsByPackage = mapOf(
        "org.dolphinemu.dolphinemu" to "dolphin",
        "org.dolphinemu.handheld" to "dolphin",
        "com.joeyos.dolphinemu" to "dolphin",
        "org.dolphinemu.mmjr" to "dolphin_mmjr",
        "org.dolphinemu.mmjr.nightly" to "dolphin_mmjr",
        "org.dolphinemu.dolphinemu.beta" to "dolphin"
    )

    private val kotlinSigilLayouts = mapOf(
        ("dolphin" to "gc") to "dolphin_standalone",
        ("dolphin" to "ngc") to "dolphin_standalone",
        ("dolphin" to "wii") to null,
        ("dolphin_wii" to "wii") to "dolphin_standalone",
        ("dolphin_wii" to "gc") to null,
        ("dolphin_mmjr" to "gc") to "dolphin_standalone",
        ("dolphin_mmjr_wii" to "wii") to "dolphin_standalone"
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
    fun `the bundled asset loads with zero errors`() {
        val result = BundledEmulatorDefinitions.result()

        assertTrue("Bundled asset errors: ${result.errors}", result.errors.isEmpty())
        assertTrue(result.definitions.isNotEmpty())
    }

    @Test
    fun `each Dolphin emulator matches its Kotlin definition by id and by package`() {
        kotlinEmulators.forEach { expected ->
            assertEquals(expected.id, expected, EmulatorRegistry.getById(expected.id))
            assertEquals(expected.id, expected, EmulatorRegistry.getByPackage(expected.packageName))
            assertTrue(expected.id, EmulatorRegistry.isBuiltinId(expected.id))
            assertTrue(expected.id, EmulatorRegistry.isBuiltinPackage(expected.packageName))
            assertEquals(1, EmulatorRegistry.getAll().count { it.id == expected.id })
        }
    }

    @Test
    fun `launch config matches what GameLauncher dispatched`() {
        kotlinEmulators.forEach { expected ->
            val actual = EmulatorRegistry.getById(expected.id) ?: error("${expected.id} missing")
            assertEquals(expected.id, expected.launchAction, actual.launchAction)
            assertEquals(expected.id, expected.launchConfig, actual.launchConfig)
            assertEquals(expected.id, expected.defaultLaunchMethod, actual.defaultLaunchMethod)
            assertEquals(
                expected.id,
                expected.launchConfig.defaultIntentFlags(expected),
                actual.launchConfig.defaultIntentFlags(actual)
            )
            assertEquals(expected.id, expected.launchConfig.defaultMimeType, actual.launchConfig.defaultMimeType)
            assertEquals(expected.id, expected.launchConfig.defaultDataBinding, actual.launchConfig.defaultDataBinding)
        }
    }

    @Test
    fun `the Dolphin family matches its Kotlin definition and claims forks`() {
        val families = EmulatorRegistry.getEmulatorFamilies().filter { it.baseId == "dolphin" }
        assertEquals(listOf(kotlinFamily), families)
        listOf("org.dolphinemu.dolphinemu", "org.dolphinemu.handheld.nightly").forEach { pkg ->
            assertEquals(pkg, kotlinFamily, EmulatorRegistry.findFamilyForPackage(pkg))
        }
        assertEquals("dolphin_mmjr", EmulatorRegistry.findFamilyForPackage("org.dolphinemu.mmjr.nightly")?.baseId)
        assertEquals("dolphin", EmulatorRegistry.familyBaseIdFor("dolphin_org.dolphinemu.mmjr"))
        assertEquals("dolphin", EmulatorRegistry.familyBaseIdFor("dolphin_handheld"))
        assertTrue(EmulatorRegistry.builtinFamilyBaseIds().contains("dolphin"))
    }

    @Test
    fun `save configs match field by field`() {
        assertSaveConfig(kotlinGcSaves, SavePathRegistry.getConfig("dolphin"))
        assertSaveConfig(kotlinWiiSaves, SavePathRegistry.getConfig("dolphin_wii"))
        assertSaveConfig(kotlinGcSaves, SavePathRegistry.getConfigForPlatform("dolphin", "gc"))
        assertSaveConfig(kotlinGcSaves, SavePathRegistry.getConfigForPlatform("dolphin", "ngc"))
        assertSaveConfig(kotlinWiiSaves, SavePathRegistry.getConfigForPlatform("dolphin", "wii"))
        assertSaveConfig(kotlinGcSaves, SavePathRegistry.getConfigForPlatform("dolphin_handheld", "gc"))
        assertSaveConfig(kotlinWiiSaves, SavePathRegistry.getConfigForPlatform("dolphin_cs", "wii"))
        assertSaveConfig(kotlinGcSaves, SavePathRegistry.getConfigByPackage("org.dolphinemu.handheld"))
        assertEquals(kotlinGcSaves, SavePathRegistry.getAllConfigs()["dolphin"])
        assertEquals(kotlinWiiSaves, SavePathRegistry.getAllConfigs()["dolphin_wii"])
        assertTrue(SavePathRegistry.isBuiltinConfigKey("dolphin"))
        assertTrue(SavePathRegistry.isBuiltinConfigKey("dolphin_wii"))
        assertSaveConfig(kotlinMmjrGcSaves, SavePathRegistry.getConfigForPlatform("dolphin_mmjr", "gc"))
        assertSaveConfig(kotlinMmjrWiiSaves, SavePathRegistry.getConfigForPlatform("dolphin_mmjr", "wii"))
        assertSaveConfig(kotlinMmjrGcSaves, SavePathRegistry.getConfigByPackage("org.dolphinemu.mmjr"))
    }

    @Test
    fun `package resolution matches the Kotlin maps`() {
        kotlinConfigIdsByPackage.forEach { (pkg, configId) ->
            assertEquals(pkg, configId, SavePathRegistry.resolveConfigIdForPackage(pkg))
        }
        assertEquals("dolphin", SavePathRegistry.canonicalConfigId("dolphin_handheld", "org.dolphinemu.handheld"))
        assertEquals("dolphin_wii", SavePathRegistry.canonicalConfigId("dolphin_wii"))
    }

    @Test
    fun `sigil layouts match on gc and wii`() {
        kotlinSigilLayouts.forEach { (key, layout) ->
            val (emulatorId, platform) = key
            assertEquals("$emulatorId on $platform", layout, SigilSaveHandler.layoutFor(emulatorId, platform))
        }
        assertTrue(SigilSaveHandler.isBuiltinLayoutEmulator("dolphin"))
        assertTrue(SigilSaveHandler.isBuiltinLayoutEmulator("dolphin_wii"))
    }

    @Test
    fun `the state config matches the Kotlin one and stays out of sync for every build`() {
        listOf("dolphin", "dolphin_handheld", "dolphin_cs", "dolphin_org.dolphinemu.mmjr").forEach { id ->
            assertEquals(id, kotlinStates.defaultPaths, StatePathRegistry.getConfigIncludingUnsupported(id)?.defaultPaths)
            assertEquals(id, kotlinStates.slotPattern, StatePathRegistry.getConfigIncludingUnsupported(id)?.slotPattern)
            assertEquals(id, kotlinStates.maxSlots, StatePathRegistry.getConfigIncludingUnsupported(id)?.maxSlots)
            assertEquals(id, false, StatePathRegistry.getConfigIncludingUnsupported(id)?.supported)
            assertNull(id, StatePathRegistry.getConfig(id))
        }
    }

    @Test
    fun `recommendations keep the Kotlin order on gc and wii`() {
        val expected = listOf(
            EmulatorRegistry.BUILTIN_ID, "dolphin", "dolphin_handheld", "dolphin_cs", "dolphin_mmjr",
            "retroarch", "retroarch_64", "retroarch_32"
        )
        assertEquals(expected, EmulatorRegistry.getRecommendedEmulators()["gc"])
        assertEquals(expected, EmulatorRegistry.getRecommendedEmulators()["wii"])
    }

    @Test
    fun `without the trusted tier no Dolphin definition remains in Kotlin`() {
        CustomEmulatorOverlays.clear()

        kotlinEmulators.forEach { assertNull(it.id, EmulatorRegistry.getById(it.id)) }
        assertTrue(EmulatorRegistry.getEmulatorFamilies().none { it.baseId == "dolphin" })
        assertNull(SavePathRegistry.getConfig("dolphin"))
        assertNull(SavePathRegistry.getConfig("dolphin_wii"))
        assertNull(StatePathRegistry.getConfigIncludingUnsupported("dolphin"))
        listOf("org.dolphinemu.dolphinemu", "org.dolphinemu.handheld", "com.joeyos.dolphinemu").forEach { pkg ->
            assertNull(pkg, SavePathRegistry.resolveConfigIdForPackage(pkg))
        }
        assertNull(SavePathRegistry.resolveConfigIdForPackage("org.dolphinemu.mmjr"))
        assertNull(SavePathRegistry.getConfig("dolphin_mmjr"))
        assertTrue(EmulatorRegistry.getRecommendedEmulators()["gc"].orEmpty().none { it.startsWith("dolphin") })
    }

    private fun assertSaveConfig(expected: SavePathConfig, actual: SavePathConfig?) {
        val label = expected.emulatorId
        assertNotNull(label, actual)
        actual ?: return
        assertEquals(label, expected.emulatorId, actual.emulatorId)
        assertEquals(label, expected.defaultPaths, actual.defaultPaths)
        assertEquals(label, expected.saveExtensions, actual.saveExtensions)
        assertEquals(label, expected.usesGciFormat, actual.usesGciFormat)
        assertEquals(label, expected.usesFolderBasedSaves, actual.usesFolderBasedSaves)
        assertEquals(label, expected.usesPackageTemplate, actual.usesPackageTemplate)
        assertEquals(label, expected.savesSupported, actual.savesSupported)
        assertEquals(label, expected.requiresRoot, actual.requiresRoot)
        assertEquals(label, expected, actual)
    }
}
