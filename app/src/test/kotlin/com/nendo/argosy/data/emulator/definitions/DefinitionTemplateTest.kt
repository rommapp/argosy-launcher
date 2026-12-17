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
        assertEquals(
            listOf("${com.nendo.argosy.data.storage.StoragePathUtils.primaryExternalRoot}/second/bios"),
            bios?.defaultPaths
        )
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

    private val forks = """
        {
          "schemaVersion": "3.8.0",
          "emulators": [
            { "id": "root", "displayName": "Root", "platforms": ["3ds"], "packageName": "a.root",
              "downloadUrl": "https://root.example", "preferredFor": ["3ds"],
              "recommended": false, "offerDownload": false, "savePackagePatterns": ["a.rootlegacy*"],
              "launch": { "activity": "a.root.Main", "action": "android.intent.action.MAIN" },
              "saves": { "handler": "3ds_sdmc", "defaultPaths": ["{extStorage}/root/sdmc"] } },
            { "id": "plus", "extends": "root", "displayName": "Plus", "packageName": "a.plus" },
            { "id": "plusplus", "extends": "plus", "displayName": "Plus Plus", "packageName": "a.plusplus",
              "match": { "activity": "a.plusplus.Main" } },
            { "id": "moved", "extends": "plus", "displayName": "Moved", "packageName": "a.moved",
              "saves": { "handler": "3ds_sdmc", "defaultPaths": ["{extStorage}/moved/sdmc"] } }
          ],
          "families": [
            { "baseId": "root", "extends": "root", "displayNamePrefix": "Root", "packagePatterns": ["a.root.*"] }
          ]
        }
    """.trimIndent()

    @Test
    fun `a fork inherits its base but not the base's identity`() {
        val result = load(forks)
        assertTrue(result.errors.toString(), result.errors.isEmpty())
        val plus = result.definitions.single { it.id == "plus" }

        assertEquals("a.plus", plus.packageName)
        assertEquals("Plus", plus.displayName)
        assertEquals(setOf("3ds"), plus.platforms)
        assertEquals("a.root.Main", plus.launch.activity)
        assertNull(plus.downloadUrl)
        assertTrue(plus.preferredFor.isEmpty())
    }

    @Test
    fun `a fork does not inherit how its base is listed or which packages it claims`() {
        val plus = load(forks).definitions.single { it.id == "plus" }

        assertTrue(plus.recommended)
        assertTrue(plus.offerDownload)
        assertTrue(plus.savePackagePatterns.isEmpty())
    }

    @Test
    fun `null in a fork removes the key it would inherit`() {
        val cleared = forks.replace(
            "\"displayName\": \"Plus\", \"packageName\": \"a.plus\"",
            "\"displayName\": \"Plus\", \"packageName\": \"a.plus\", \"launch\": { \"action\": null }"
        )
        val plus = load(cleared).definitions.single { it.id == "plus" }

        assertEquals("android.intent.action.VIEW", plus.launch.action)
        assertEquals("a.root.Main", plus.launch.activity)
    }

    @Test
    fun `every fork keeps its save records under the root, whether or not it declares saves`() {
        val layer = CustomEmulatorOverlayBuilder.buildLayer(load(forks), DefinitionTier.Trusted)
        CustomEmulatorOverlays.publish(
            com.nendo.argosy.data.emulator.CustomEmulatorOverlay(layer, com.nendo.argosy.data.emulator.EmulatorDefinitionLayer.EMPTY)
        )

        listOf("root", "plus", "plusplus", "moved").forEach { id ->
            assertEquals(id, "root", SavePathRegistry.saveIdFor(layer.emulatorsById.getValue(id)))
        }
    }

    @Test
    fun `forks share the root's save key down the chain until one declares saves`() {
        val byId = load(forks).definitions.associateBy { it.id }

        assertEquals("root", byId.getValue("root").saveKey)
        assertEquals("root", byId.getValue("plus").saveKey)
        assertEquals("root", byId.getValue("plusplus").saveKey)
        assertEquals("moved", byId.getValue("moved").saveKey)
        assertEquals("root", load(forks).families.single().saveKey)
    }

    @Test
    fun `a fork named apart from its root still finds the root's saves, and labels them with the root`() {
        CustomEmulatorOverlays.publish(
            com.nendo.argosy.data.emulator.CustomEmulatorOverlay(
                trusted = CustomEmulatorOverlayBuilder.buildLayer(load(forks), DefinitionTier.Trusted),
                user = com.nendo.argosy.data.emulator.EmulatorDefinitionLayer.EMPTY
            )
        )

        assertEquals(listOf("{extStorage}/root/sdmc"), SavePathRegistry.getConfig("plus")?.defaultPaths)
        assertEquals(listOf("{extStorage}/root/sdmc"), SavePathRegistry.getConfigForPlatform("plusplus", "3ds")?.defaultPaths)
        assertEquals(listOf("{extStorage}/moved/sdmc"), SavePathRegistry.getConfig("moved")?.defaultPaths)
        assertEquals("root", EmulatorRegistry.toServerEmulator("plusplus", null))
        assertEquals("root", EmulatorRegistry.toServerEmulator("moved", null))
    }

    @Test
    fun `match names the activity that claims an installed app`() {
        val byId = load(forks).definitions.associateBy { it.id }

        assertEquals("a.plusplus.Main", byId.getValue("plusplus").toEmulatorDef().matchActivity)
        assertNull(byId.getValue("plus").toEmulatorDef().matchActivity)
    }

    @Test
    fun `a match that is not an object with a class name or a version pattern fails the entry`() {
        mapOf(
            "\"a.plusplus.Main\"" to "match",
            "{}" to "match",
            "{ \"activity\": \"not a class\" }" to "match.activity",
            "{ \"version\": \"([\" }" to "match.version"
        ).forEach { (bad, field) ->
            val result = load(forks.replace("{ \"activity\": \"a.plusplus.Main\" }", bad))
            assertEquals(bad, DefinitionErrorCode.INVALID_STRUCTURE, result.errors.single().code)
            assertEquals(bad, field, result.errors.single().detail)
        }
    }

    @Test
    fun `match may name a version pattern`() {
        val versioned = load(forks.replace("{ \"activity\": \"a.plusplus.Main\" }", "{ \"version\": \"-vanilla$\" }"))
            .definitions.single { it.id == "plusplus" }.toEmulatorDef()

        assertEquals("-vanilla$", versioned.matchVersion)
        assertNull(versioned.matchActivity)
    }

    @Test
    fun `an extends cycle fails the entries in it`() {
        val cycle = forks
            .replace("\"id\": \"root\", \"displayName\"", "\"id\": \"root\", \"extends\": \"plusplus\", \"displayName\"")
        val result = load(cycle)
        assertTrue(result.errors.all { it.code == DefinitionErrorCode.INVALID_TEMPLATE })
        assertTrue(result.definitions.none { it.id in setOf("root", "plus", "plusplus", "moved") })
    }

    @Test
    fun `a user file may not set preferredFor`() {
        val user = """
            {"schemaVersion": 1, "id": "custom-x", "displayName": "X", "platforms": ["gc"],
             "packageName": "x.custom.app", "preferredFor": ["gc"]}
        """.trimIndent()
        val errors = EmulatorDefinitionLoader.parseFile("x.json", user, DefinitionTier.User(trusted = null)).errors
        assertEquals(DefinitionErrorCode.BUILTIN_ONLY_FIELD, errors.single().code)
    }

    @Test
    fun `a user file may not set a built-in-only save field`() {
        val user = """
            {"schemaVersion": 1, "id": "custom-x", "displayName": "X", "platforms": ["gba"],
             "packageName": "x.custom.app",
             "saves": {"handler": "sram_file", "defaultPaths": ["{extStorage}/Android/data/{package}/files/saves"], "layout": "mgba"}}
        """.trimIndent()
        val error = EmulatorDefinitionLoader.parseFile("x.json", user, DefinitionTier.User(trusted = null)).errors.single()
        assertEquals(DefinitionErrorCode.BUILTIN_ONLY_FIELD, error.code)
        assertEquals("saves.layout", error.detail)
    }
}
