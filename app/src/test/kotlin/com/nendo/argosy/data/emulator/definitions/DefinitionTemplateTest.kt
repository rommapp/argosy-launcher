package com.nendo.argosy.data.emulator.definitions

import com.nendo.argosy.data.emulator.CustomEmulatorOverlays
import com.nendo.argosy.data.emulator.EmulatorRegistry
import com.nendo.argosy.data.emulator.LaunchMethod
import com.nendo.argosy.data.emulator.SavePathRegistry
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DefinitionTemplateTest {

    @After
    fun tearDown() {
        CustomEmulatorOverlays.clear()
    }

    private val bundle = """
        {
          "schemaVersion": "3.8.0",
          "templates": {
            "base": {
              "platforms": ["gc"],
              "launch": { "action": "android.intent.action.MAIN", "activity": "a.b.Main", "extraRomKey": "Rom" },
              "saves": { "handler": "gc_gci", "defaultPaths": ["{extStorage}/base/GC"] },
              "states": { "handler": "custom", "pattern": "name_and_slot", "separator": ".s", "sync": false }
            }
          },
          "emulators": [
            { "id": "first", "extends": "base", "displayName": "First", "packageName": "a.first",
              "launch": { "launchMethod": "shell" }, "preferredFor": [] },
            { "id": "second", "extends": "base", "displayName": "Second", "packageName": "a.second",
              "preferredFor": ["gc"],
              "bios": { "defaultPaths": ["{extStorage}/second/bios"], "fileNameOverrides": { "A.BIN": "a.bin" } } },
            { "id": "own", "extends": "base", "displayName": "Own", "packageName": "a.own",
              "saves": { "handler": "gc_gci", "defaultPaths": ["{extStorage}/own/GC"], "sync": false } }
          ],
          "families": [
            { "baseId": "base", "extends": "base", "displayNamePrefix": "Base", "packagePatterns": ["a.base.*"] }
          ]
        }
    """.trimIndent()

    private fun load(json: String = bundle) = EmulatorDefinitionLoader.load(
        listOf(DefinitionFileContent("bundle.jsonc", json)),
        DefinitionTier.Trusted,
        appVersion = null
    )

    private fun publish(): DefinitionLoadResult {
        val result = load()
        CustomEmulatorOverlays.publish(
            com.nendo.argosy.data.emulator.CustomEmulatorOverlay(
                trusted = CustomEmulatorOverlayBuilder.buildLayer(result, DefinitionTier.Trusted),
                user = com.nendo.argosy.data.emulator.EmulatorDefinitionLayer.EMPTY
            )
        )
        return result
    }

    @Test
    fun `an entry is laid over its template, nested objects merging key by key`() {
        val result = load()
        assertTrue(result.errors.toString(), result.errors.isEmpty())
        val first = result.definitions.single { it.id == "first" }
        val second = result.definitions.single { it.id == "second" }

        assertEquals(setOf("gc"), first.platforms)
        assertEquals("a.b.Main", first.launch.activity)
        assertEquals("Rom", first.launch.extraRomKey)
        assertEquals(LaunchMethod.SHELL, first.launch.launchMethod)
        assertEquals(LaunchMethod.INTENT, second.launch.launchMethod)
    }

    @Test
    fun `entries taking the template saves share its key, one declaring saves keeps its own`() {
        val byId = load().definitions.associateBy { it.id }

        assertEquals("base", byId.getValue("first").saveKey)
        assertEquals("base", byId.getValue("second").saveKey)
        assertEquals("own", byId.getValue("own").saveKey)
        assertEquals("base", load().families.single().saveKey)
    }

    @Test
    fun `packages and family patterns resolve to the shared save config`() {
        publish()

        assertEquals("base", SavePathRegistry.resolveConfigIdForPackage("a.first"))
        assertEquals("base", SavePathRegistry.resolveConfigIdForPackage("a.second"))
        assertEquals("base", SavePathRegistry.resolveConfigIdForPackage("a.base.nightly"))
        assertEquals("own", SavePathRegistry.resolveConfigIdForPackage("a.own"))
    }

    @Test
    fun `sync false keeps the location but marks it unsupported`() {
        publish()

        assertNull(SavePathRegistry.getConfig("own"))
        assertEquals(listOf("{extStorage}/own/GC"), SavePathRegistry.getConfigIncludingUnsupported("own")?.defaultPaths)
        val states = com.nendo.argosy.data.emulator.StatePathRegistry.getConfigIncludingUnsupported("first")
        assertFalse(states?.supported ?: true)
        assertNull(com.nendo.argosy.data.emulator.StatePathRegistry.getConfig("first"))
    }

    @Test
    fun `a state extension may be left out only when the states do not sync`() {
        val syncing = bundle.replace("\"sync\": false }\n", "\"sync\": true }\n")
        assertEquals(
            DefinitionErrorCode.INVALID_STATES,
            load(syncing).errors.first().code
        )
    }

    @Test
    fun `bios defaults to the emulator platforms and carries its renames`() {
        publish()

        val bios = com.nendo.argosy.data.emulator.BiosPathRegistry.getEmulatorBiosPaths("second")
        assertEquals(listOf("{extStorage}/second/bios"), bios?.defaultPaths)
        assertEquals(setOf("gc"), bios?.supportedPlatforms)
        assertEquals("a.bin", bios?.targetNameFor("a.bin".uppercase()))
        assertNull(com.nendo.argosy.data.emulator.BiosPathRegistry.getEmulatorBiosPaths("first"))
    }

    @Test
    fun `bios platforms outside the emulator's are refused`() {
        val bad = bundle.replace(
            "\"defaultPaths\": [\"{extStorage}/second/bios\"]",
            "\"defaultPaths\": [\"{extStorage}/second/bios\"], \"platforms\": [\"wii\"]"
        )
        assertEquals(DefinitionErrorCode.INVALID_BIOS, load(bad).errors.single().code)
    }

    @Test
    fun `preferredFor heads the platform, then the built-in host, then file order`() {
        publish()

        val gc = EmulatorRegistry.getRecommendedEmulators()["gc"].orEmpty()
        assertEquals(listOf("second", EmulatorRegistry.BUILTIN_ID, "first", "own"), gc.take(4))
    }

    @Test
    fun `an unknown template fails only that entry`() {
        val result = load(bundle.replace("\"id\": \"own\", \"extends\": \"base\"", "\"id\": \"own\", \"extends\": \"nope\""))
        assertEquals(DefinitionErrorCode.INVALID_TEMPLATE, result.errors.single().code)
        assertEquals(listOf("first", "second"), result.definitions.map { it.id })
    }

    @Test
    fun `a user file may not set preferredFor`() {
        val user = """
            {"schemaVersion": 1, "id": "custom-x", "displayName": "X", "platforms": ["gc"],
             "packageName": "x.custom.app", "preferredFor": ["gc"]}
        """.trimIndent()
        val errors = EmulatorDefinitionLoader.parseFile("x.json", user, DefinitionTier.User(trusted = null)).errors
        assertEquals(DefinitionErrorCode.PREFERRED_NEEDS_BUILTIN, errors.single().code)
    }
}
