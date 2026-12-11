package com.nendo.argosy.data.emulator.definitions

import android.content.Intent
import com.nendo.argosy.data.emulator.LaunchConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class EmulatorTemplateGeneratorTest {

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
            "gba" to CustomSaveHandler.SRAM_FILE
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
            assertEquals(expectedHandler, def.saves.handler)
            assertEquals(expectedHandler.defaultTemplatePaths, def.saves.defaultPaths)
            assertTrue(def.toSaveMappings().single().config.usesPackageTemplate)
            assertEquals(setOf(platform), def.platforms)
            assertEquals(Intent.ACTION_VIEW, def.launch.action)
            assertNull(def.launch.activity)
            assertEquals(LaunchConfig.FileUri, def.toEmulatorDef().launchConfig)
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
