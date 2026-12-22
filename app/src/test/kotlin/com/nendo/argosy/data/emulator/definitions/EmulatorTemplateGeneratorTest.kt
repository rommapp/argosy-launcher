package com.nendo.argosy.data.emulator.definitions

import android.content.Intent
import com.nendo.argosy.data.emulator.CustomEmulatorOverlays
import com.nendo.argosy.data.emulator.LaunchConfig
import com.nendo.argosy.data.emulator.SavePathRegistry
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class EmulatorTemplateGeneratorTest {

    @Before
    fun setUp() {
        BundledEmulatorDefinitions.publish()
    }

    @After
    fun tearDown() {
        CustomEmulatorOverlays.clear()
    }

    @Test
    fun `addPlatformToJson reads a jsonc profile`() {
        val jsonc = """
            {
              // a commented profile
              "schemaVersion": 1,
              "id": "custom-gba-jsonc",
              "displayName": "Jsonc",
              "platforms": ["gba",],
              "packageName": "org.example.jsonc",
            }
        """.trimIndent()

        val updated = EmulatorTemplateGenerator.addPlatformToJson(jsonc, "custom-gba-jsonc", "snes")

        val parsed = EmulatorDefinitionLoader.parseFile("jsonc.jsonc", updated.orEmpty())
        assertTrue("Errors: ${parsed.errors}", parsed.errors.isEmpty())
        assertEquals(setOf("gba", "snes"), parsed.emulators.single().platforms)
    }

    @Test
    fun `infers default save handler per platform and round-trips through loader`() {
        val cases = mapOf(
            "wiiu" to CustomSaveHandler.WIIU_MLC,
            "gc" to CustomSaveHandler.GC_GCI,
            "wii" to CustomSaveHandler.WII_NAND,
            "switch" to CustomSaveHandler.SWITCH_YUZU,
            "3ds" to CustomSaveHandler.N3DS_SDMC,
            "ps2" to CustomSaveHandler.PS2_MEMCARD,
            "psp" to CustomSaveHandler.PSP_SAVEDATA,
            "gba" to CustomSaveHandler.SRAM_FILE,
            "genesis" to CustomSaveHandler.SRAM_FILE,
            "n64" to CustomSaveHandler.N64_GAMEDATA,
            "vita" to CustomSaveHandler.VITA_FOLDER,
            "ps3" to CustomSaveHandler.PS3_SAVEDATA,
            "arcade" to CustomSaveHandler.NONE,
            "naomi" to CustomSaveHandler.NONE,
            "xbox" to CustomSaveHandler.NONE,
            "xbox360" to CustomSaveHandler.XBOX360_CONTENT,
            "psx" to CustomSaveHandler.NONE,
            "switch2" to CustomSaveHandler.SWITCH_PEANUTS,
            "dreamcast" to CustomSaveHandler.DREAMCAST_VMU,
            "saturn" to CustomSaveHandler.NONE,
            "snes" to CustomSaveHandler.SRAM_FILE,
            "pc" to CustomSaveHandler.NONE,
            "fbneo" to CustomSaveHandler.NONE,
            "mame" to CustomSaveHandler.NONE,
            "nes" to CustomSaveHandler.SRAM_FILE
        )

        cases.forEach { (platform, expectedHandler) ->
            val generated = EmulatorTemplateGenerator.generate(
                platformSlug = platform,
                packageName = "org.example.emu_$platform",
                displayName = "Example $platform"
            )
            val parsed = EmulatorDefinitionLoader.parseFile(generated.fileName, generated.json)
            assertTrue("Errors for $platform: ${parsed.errors}", parsed.errors.isEmpty())
            val def = parsed.emulators.single()
            val spec = EmulatorTemplateGenerator.defaultSaveSpec(platform)
            assertEquals("handler for $platform", expectedHandler, def.saves.handler)
            assertEquals(spec.defaultPaths, def.saves.defaultPaths)
            assertEquals(spec.extensions, def.saves.extensions)
            if (spec.defaultPaths.any { "{package}" in it }) {
                assertTrue(def.toSaveMappings().single().config.usesPackageTemplate)
            }
            assertEquals(setOf(platform), def.platforms)
            assertEquals(Intent.ACTION_VIEW, def.launch.action)
            assertNull(def.launch.activity)
            assertEquals(LaunchConfig.FileUri, def.toEmulatorDef().launchConfig)
        }
    }

    @Test
    fun `default paths keep only the recommended emulator folders tied to the selected package`() {
        val gc = EmulatorTemplateGenerator.defaultSaveSpec("gc")
        assertEquals(
            listOf("{extStorage}/Android/data/{package}/files/GC"),
            gc.defaultPaths
        )

        val psp = EmulatorTemplateGenerator.defaultSaveSpec("psp")
        assertEquals(
            listOf("{extStorage}/Android/data/{package}/files/PSP/SAVEDATA"),
            psp.defaultPaths
        )

        val vita = EmulatorTemplateGenerator.defaultSaveSpec("vita")
        assertEquals(
            listOf("{extStorage}/Android/data/{package}/files/VITA/ux0/user/00/savedata"),
            vita.defaultPaths
        )

        val xbox = EmulatorTemplateGenerator.defaultSaveSpec("xbox")
        assertEquals(CustomSaveHandler.NONE, xbox.handler)
        assertTrue(xbox.defaultPaths.isEmpty())

        val xbox360 = EmulatorTemplateGenerator.defaultSaveSpec("xbox360")
        assertEquals(
            listOf("{extStorage}/Android/data/{package}/files/compose/content"),
            xbox360.defaultPaths
        )

        val n3ds = EmulatorTemplateGenerator.defaultSaveSpec("3ds")
        assertEquals(
            listOf("{extStorage}/Android/data/{package}/files/sdmc/Nintendo 3DS"),
            n3ds.defaultPaths
        )
        assertEquals("azahar", n3ds.handler.sigilLayout)

        val ps3 = EmulatorTemplateGenerator.defaultSaveSpec("ps3")
        assertEquals("armsx3", ps3.handler.sigilLayout)

        val nds = EmulatorTemplateGenerator.defaultSaveSpec("nds")
        assertEquals(
            listOf("{extStorage}/Android/data/{package}/files/backup"),
            nds.defaultPaths
        )
        assertEquals(listOf("dsv", "sav"), nds.extensions)

        val wii = EmulatorTemplateGenerator.defaultSaveSpec("wii")
        assertEquals(
            listOf("{extStorage}/Android/data/{package}/files/Wii/title/00010000"),
            wii.defaultPaths
        )

        val wiiu = EmulatorTemplateGenerator.defaultSaveSpec("wiiu")
        assertEquals(
            listOf("{extStorage}/Android/data/{package}/files/mlc01/usr/save/00050000"),
            wiiu.defaultPaths
        )

        val switchSpec = EmulatorTemplateGenerator.defaultSaveSpec("switch")
        assertEquals(
            listOf("{extStorage}/Android/data/{package}/files/nand/user/save"),
            switchSpec.defaultPaths
        )
        assertEquals("yuzu", switchSpec.handler.sigilLayout)

        val ps2 = EmulatorTemplateGenerator.defaultSaveSpec("ps2")
        assertEquals(
            listOf("{extStorage}/Android/data/{package}/files/memcards"),
            ps2.defaultPaths
        )

        assertEquals(
            listOf("{extStorage}/Android/data/{package}/files/config/dev_hdd0/home/00000001/savedata"),
            ps3.defaultPaths
        )

        val n64 = EmulatorTemplateGenerator.defaultSaveSpec("n64")
        assertEquals(
            listOf("{extStorage}/Android/data/{package}/files/GameData"),
            n64.defaultPaths
        )
        assertEquals(listOf("sra", "eep", "fla", "mpk"), n64.extensions)

        val gba = EmulatorTemplateGenerator.defaultSaveSpec("gba")
        assertEquals(
            listOf("{extStorage}/Android/data/{package}/files/saves"),
            gba.defaultPaths
        )
        assertEquals(listOf("sav"), gba.extensions)

        val gb = EmulatorTemplateGenerator.defaultSaveSpec("gb")
        assertEquals(
            listOf("{extStorage}/Android/data/{package}/files/saves"),
            gb.defaultPaths
        )

        val genesis = EmulatorTemplateGenerator.defaultSaveSpec("genesis")
        assertEquals(
            listOf("{extStorage}/Android/data/{package}/files"),
            genesis.defaultPaths
        )
        assertEquals(listOf("srm", "sav"), genesis.extensions)

        val dreamcast = EmulatorTemplateGenerator.defaultSaveSpec("dreamcast")
        assertEquals(
            listOf("{extStorage}/Android/data/{package}/files/data"),
            dreamcast.defaultPaths
        )

        val switch2 = EmulatorTemplateGenerator.defaultSaveSpec("switch2")
        assertEquals(
            listOf("{extStorage}/Android/data/{package}/files/saves"),
            switch2.defaultPaths
        )

        listOf("arcade", "naomi", "atomiswave").forEach { platform ->
            assertEquals(platform, CustomSaveHandler.NONE, EmulatorTemplateGenerator.defaultSaveSpec(platform).handler)
        }
    }

    @Test
    fun `every config from a definition file names its save type, and only those do`() {
        val named = BundledEmulatorDefinitions.layer().saveConfigs.filterValues { it.savesSupported }
        named.forEach { (configId, config) -> assertNotNull("$configId names no save type", config.handler) }

        val unnamed = SavePathRegistry.getAllConfigs().filterValues { it.handler == null }.keys
        assertTrue(
            "Unexpected configs without a save type: $unnamed",
            unnamed.all { it.startsWith("retroarch") || it.startsWith("argosy") || it == "lime3ds" }
        )
    }

    @Test
    fun `a template never names a path outside shared storage`() {
        listOf("wiiu", "gc", "wii", "switch", "switch2", "3ds", "ps2", "psp", "ps3", "vita", "xbox", "xbox360",
            "n64", "dreamcast", "gba", "gb", "nds", "genesis", "nes", "psx").forEach { platform ->
            val template = EmulatorTemplateGenerator.generate(platform, "org.example.paths_$platform", "Paths $platform")
            val parsed = EmulatorDefinitionLoader.parseFile(template.fileName, template.json)
            assertTrue("Errors for $platform: ${parsed.errors}", parsed.errors.isEmpty())
        }
    }

    @Test
    fun `includes activity only when unique ACTION_VIEW activity is provided`() {
        val withoutActivity = EmulatorTemplateGenerator.generate(
            platformSlug = "wiiu",
            packageName = "org.fractal.emu",
            displayName = "Fractal",
            uniqueViewActivity = null
        )
        assertFalse(withoutActivity.json.contains("\"activity\""))

        val withActivity = EmulatorTemplateGenerator.generate(
            platformSlug = "wiiu",
            packageName = "org.fractal.emu",
            displayName = "Fractal",
            uniqueViewActivity = "org.fractal.emu.EmulationActivity"
        )
        val parsed = EmulatorDefinitionLoader.parseFile(withActivity.fileName, withActivity.json)
        assertTrue(parsed.errors.isEmpty())
        assertEquals("org.fractal.emu.EmulationActivity", parsed.emulators.single().launch.activity)
    }

    @Test
    fun `sanitizes and bounds generated profile ids to 50 characters`() {
        val generated = EmulatorTemplateGenerator.generate(
            platformSlug = "wiiu",
            packageName = "org.example.superlongpackage",
            displayName = "My Super Long Emulator Name With Spaces & Symbols 1234567890"
        )
        assertTrue(generated.id.length <= 50)
        assertTrue(generated.id.startsWith("custom-wiiu-"))
        val parsed = EmulatorDefinitionLoader.parseFile(generated.fileName, generated.json)
        assertTrue("Errors: ${parsed.errors}", parsed.errors.isEmpty())
    }

    @Test
    fun `distinct packages with identical display names produce distinct stable ids`() {
        val first = EmulatorTemplateGenerator.generate(
            platformSlug = "wiiu",
            packageName = "dev.alpha.fractal",
            displayName = "Fractal"
        )
        val second = EmulatorTemplateGenerator.generate(
            platformSlug = "wiiu",
            packageName = "dev.beta.fractal",
            displayName = "Fractal"
        )
        val firstRepeat = EmulatorTemplateGenerator.generate(
            platformSlug = "wiiu",
            packageName = "dev.alpha.fractal",
            displayName = "Fractal"
        )
        assertFalse(first.id == second.id)
        assertFalse(first.fileName == second.fileName)
        assertEquals(first.id, firstRepeat.id)
    }
}
