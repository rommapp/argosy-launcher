package com.nendo.argosy.data.emulator.definitions

import android.content.Intent
import com.nendo.argosy.data.emulator.CustomEmulatorOverlay
import com.nendo.argosy.data.emulator.CustomEmulatorOverlays
import com.nendo.argosy.data.emulator.EmulatorDefinitionLayer
import com.nendo.argosy.data.emulator.EmulatorFamily
import com.nendo.argosy.data.emulator.EmulatorRegistry
import com.nendo.argosy.data.emulator.ExtraValue
import com.nendo.argosy.data.emulator.LaunchConfig
import com.nendo.argosy.data.emulator.LaunchMethod
import com.nendo.argosy.data.emulator.RomBindingFormat
import com.nendo.argosy.data.emulator.SavePathRegistry
import com.nendo.argosy.data.emulator.StateNameKey
import com.nendo.argosy.data.emulator.StatePathRegistry
import com.nendo.argosy.data.emulator.StateSlotPattern
import com.nendo.argosy.data.sync.platform.SigilSaveHandler
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class EmulatorDefinitionLoaderTest {

    private lateinit var trusted: EmulatorDefinitionLayer

    @Before
    fun setUp() {
        trusted = BundledEmulatorDefinitions.publish()
    }

    @After
    fun tearDown() {
        CustomEmulatorOverlays.clear()
        EmulatorRegistry.setDetectedVariantPackages(emptyMap())
    }

    private fun load(vararg files: Pair<String, String>): DefinitionLoadResult =
        EmulatorDefinitionLoader.load(
            files.map { (name, json) -> DefinitionFileContent(name, json) },
            DefinitionTier.User(trusted)
        )

    private fun publish(vararg files: Pair<String, String>): DefinitionLoadResult =
        load(*files).also { CustomEmulatorOverlays.publish(CustomEmulatorOverlayBuilder.build(trusted, it)) }

    private fun emulator(
        id: String = "custom-test-emu",
        platforms: String = "[\"gba\"]",
        packageName: String = "com.example.testemu",
        extra: String = ""
    ): String = """
        {
          "schemaVersion": 1,
          "id": "$id",
          "displayName": "Test Emu",
          "platforms": $platforms,
          "packageName": "$packageName"${if (extra.isEmpty()) "" else ",\n$extra"}
        }
    """.trimIndent()

    private fun singleError(json: String): DefinitionLoadError {
        val parsed = EmulatorDefinitionLoader.parseFile("file.json", json)
        assertTrue("Expected no emulator, got ${parsed.emulators}", parsed.emulators.isEmpty())
        return parsed.errors.single()
    }

    @Test
    fun `parses standalone wiiu profile with save handler and package patterns`() {
        val json = """
            {
              "schemaVersion": 1,
              "id": "custom-wiiu-fractal",
              "displayName": "Fractal",
              "platforms": ["wiiu"],
              "packageName": "org.fractal.emu",
              "packagePatterns": ["org.fractal.emu.*"],
              "launch": {
                "action": "android.intent.action.VIEW",
                "uriType": "file_provider"
              },
              "saves": {
                "handler": "wiiu_mlc",
                "defaultPaths": [
                  "{anyStorage}/Fractal/mlc01/usr/save",
                  "{extStorage}/Android/data/{package}/files/mlc01/usr/save"
                ]
              }
            }
        """.trimIndent()

        val parsed = EmulatorDefinitionLoader.parseFile("fractal.json", json)
        assertTrue("Unexpected errors: ${parsed.errors}", parsed.errors.isEmpty())
        val def = parsed.emulators.single()
        val emuDef = def.toEmulatorDef()
        assertEquals("custom-wiiu-fractal", emuDef.id)
        assertEquals(setOf("wiiu"), emuDef.supportedPlatforms)
        assertEquals(LaunchConfig.FileUri, emuDef.launchConfig)

        val mapping = def.toSaveMappings().single()
        assertEquals("cemu", mapping.sigilLayout)
        assertTrue(mapping.config.usesFolderBasedSaves)
        assertTrue(mapping.config.usesPackageTemplate)
        assertFalse(SavePathRegistry.supportsPerGameSavePath(mapping.config, "wiiu"))
    }

    @Test
    fun `parses bundle with multi-platform platformSaves and resolves distinct configs`() {
        val json = """
            {
              "schemaVersion": 1,
              "emulators": [
                {
                  "id": "custom-dolphin-fork",
                  "displayName": "Dolphin Fork",
                  "platforms": ["gc", "wii"],
                  "packageName": "org.example.dolphinfork",
                  "launch": {
                    "action": "android.intent.action.MAIN",
                    "activity": "org.example.dolphinfork.MainActivity",
                    "uriType": "file_provider",
                    "extraRomKey": "AutoStartFile",
                    "launchMethod": "shell"
                  },
                  "saves": {
                    "handler": "gc_gci",
                    "defaultRelativePath": "DolphinFork/GC"
                  },
                  "platformSaves": {
                    "wii": {
                      "handler": "wii_nand",
                      "defaultRelativePath": "DolphinFork/Wii/title/00010000"
                    }
                  }
                }
              ]
            }
        """.trimIndent()

        val result = publish("bundle.json" to json)
        assertTrue("Unexpected errors: ${result.errors}", result.errors.isEmpty())
        val emuDef = result.definitions.single().toEmulatorDef()
        assertEquals(LaunchMethod.SHELL, emuDef.defaultLaunchMethod)
        val launch = emuDef.launchConfig as LaunchConfig.Custom
        assertEquals("org.example.dolphinfork.MainActivity", launch.activityClass)
        assertEquals(ExtraValue.FileUri, launch.intentExtras["AutoStartFile"])

        val gcConfig = SavePathRegistry.getConfigForPlatformByPackage(emuDef.packageName, "gc")
        val wiiConfig = SavePathRegistry.getConfigForPlatformByPackage(emuDef.packageName, "wii")
        assertTrue(gcConfig?.usesGciFormat == true)
        assertTrue(wiiConfig?.usesFolderBasedSaves == true)
        assertEquals(listOf("{extStorage}/DolphinFork/GC"), gcConfig?.defaultPaths)
        assertEquals(listOf("{extStorage}/DolphinFork/Wii/title/00010000"), wiiConfig?.defaultPaths)
    }

    @Test
    fun `platformSaves with package template expands using the definition package`() {
        val result = publish(
            "multi.json" to emulator(
                id = "custom-multi-emu",
                platforms = "[\"gc\", \"wii\"]",
                packageName = "org.example.multiemu",
                extra = """
                  "platformSaves": {
                    "wii": {
                      "handler": "wii_nand",
                      "defaultPaths": ["/storage/emulated/0/Android/data/{package}/files/Wii/title/00010000"]
                    }
                  }
                """.trimIndent()
            )
        )
        val def = result.definitions.single()

        val wiiConfig = SavePathRegistry.getConfigForPlatform(def.id, "wii")
        assertNotNull(wiiConfig)
        assertEquals(
            listOf("/storage/emulated/0/Android/data/org.example.multiemu/files/Wii/title/00010000"),
            wiiConfig?.let { SavePathRegistry.resolvePath(it, "wii") }
        )
        assertTrue(SavePathRegistry.canSyncWithSettings(def.id, saveSyncEnabled = true, platformSlug = "wii"))
        assertFalse(SavePathRegistry.canSyncWithSettings(def.id, saveSyncEnabled = true, platformSlug = "gc"))
    }

    @Test
    fun `maps launch uri types, extra rom modes, static extras, and custom scheme`() {
        val docDef = EmulatorDefinitionLoader.parseFile(
            "doc.json",
            emulator(
                id = "custom-doc-view",
                packageName = "com.example.docview",
                extra = """
                  "launch": { "uriType": "document_uri", "mimeType": "application/x-gba-rom" },
                  "saves": { "handler": "sram_file", "extensions": ["sav"] }
                """.trimIndent()
            )
        ).emulators.single()
        val docLaunch = docDef.toEmulatorDef().launchConfig as LaunchConfig.Custom
        assertEquals(RomBindingFormat.DOCUMENT_URI, docLaunch.defaultDataBinding)
        assertEquals("application/x-gba-rom", docLaunch.mimeTypeOverride)
        assertTrue(SavePathRegistry.supportsPerGameSavePath(docDef.toSaveMappings().single().config, "gba"))

        val pathLaunch = EmulatorDefinitionLoader.parseFile(
            "path.json",
            emulator(id = "custom-path-view", packageName = "com.example.pathview", extra = "\"launch\": { \"uriType\": \"file_path\" }")
        ).emulators.single().toEmulatorDef().launchConfig as LaunchConfig.Custom
        assertEquals(RomBindingFormat.ABSOLUTE_PATH, pathLaunch.defaultDataBinding)

        val extraLaunch = EmulatorDefinitionLoader.parseFile(
            "extra.json",
            emulator(
                id = "custom-extra-str",
                platforms = "[\"ps2\"]",
                packageName = "com.example.extrastr",
                extra = """
                  "launch": {
                    "action": "android.intent.action.MAIN",
                    "activity": "com.example.extrastr.EmuActivity",
                    "uriType": "file_provider",
                    "extraRomKey": "bootPath",
                    "extraRomAsString": true,
                    "extras": { "resumeState": false, "mode": "fast" }
                  }
                """.trimIndent()
            )
        ).emulators.single().toEmulatorDef().launchConfig as LaunchConfig.Custom
        assertEquals(ExtraValue.FileUriString, extraLaunch.intentExtras["bootPath"])
        assertEquals(ExtraValue.BooleanLiteral(false), extraLaunch.intentExtras["resumeState"])
        assertEquals(ExtraValue.Literal("fast"), extraLaunch.intentExtras["mode"])
        assertNull(extraLaunch.defaultDataBinding)

        val schemeLaunch = EmulatorDefinitionLoader.parseFile(
            "scheme.json",
            emulator(
                id = "custom-scheme-emu",
                packageName = "com.example.scheme",
                extra = "\"launch\": { \"type\": \"custom_scheme\", \"scheme\": \"myemu\", \"authority\": \"launch\" }"
            )
        ).emulators.single().toEmulatorDef().launchConfig as LaunchConfig.CustomScheme
        assertEquals("myemu", schemeLaunch.scheme)
        assertEquals("launch", schemeLaunch.authority)
    }

    @Test
    fun `launch types without an activity use the launch config defaults`() {
        fun launchOf(type: String): LaunchConfig = EmulatorDefinitionLoader.parseFile(
            "$type.json",
            emulator(id = "custom-$type-emu", packageName = "com.example.$type", extra = "\"launch\": { \"type\": \"$type\" }")
        ).emulators.single().toEmulatorDef().launchConfig

        assertEquals(LaunchConfig.RetroArch(), launchOf("retroarch"))
        assertEquals(LaunchConfig.Vita3K(), launchOf("vita3k"))
        assertEquals(LaunchConfig.Peanuts(), launchOf("peanuts"))
    }

    @Test
    fun `rejects invalid json, bad schemaVersion, unknown platform, and bad handlers`() {
        assertEquals(
            DefinitionErrorCode.INVALID_JSON,
            EmulatorDefinitionLoader.parseFile("broken.json", "{ not json").errors.single().code
        )
        assertEquals(
            DefinitionErrorCode.UNSUPPORTED_SCHEMA_VERSION,
            EmulatorDefinitionLoader.parseFile("v2.json", """{"schemaVersion": 2}""").errors.single().code
        )

        val badPlatform = singleError(emulator(platforms = "[\"nonexistent\"]"))
        assertEquals(DefinitionErrorCode.UNKNOWN_PLATFORM, badPlatform.code)
        assertEquals("nonexistent", badPlatform.detail)

        val badSaveHandler = singleError(emulator(platforms = "[\"wiiu\"]", extra = "\"saves\": {\"handler\": \"bogus\"}"))
        assertEquals(DefinitionErrorCode.INVALID_SAVES, badSaveHandler.code)
        assertEquals(setOf("wiiu"), badSaveHandler.platformSlugs)

        val incompleteCustomState = singleError(
            emulator(
                platforms = "[\"3ds\"]",
                extra = "\"states\": {\"handler\": \"custom\", \"pattern\": \"serial_and_slot\", \"extension\": \"cst\"}"
            )
        )
        assertEquals(DefinitionErrorCode.INVALID_STATES, incompleteCustomState.code)

        val badMaxSlots = singleError(
            emulator(platforms = "[\"3ds\"]", extra = "\"states\": {\"handler\": \"azahar_cst\", \"maxSlots\": \"ten\"}")
        )
        assertEquals(DefinitionErrorCode.INVALID_STATES, badMaxSlots.code)
    }

    @Test
    fun `schemaVersion is the integer 1 or a release no newer than the app`() {
        fun errorsFor(version: String, appVersion: String?) = EmulatorDefinitionLoader.parseFile(
            "v.json",
            emulator().replace("\"schemaVersion\": 1", "\"schemaVersion\": $version"),
            appVersion = appVersion
        ).errors

        listOf("1", "\"3.8.0\"", "\"3.7.0\"", "\"3.8.0-beta.2\"").forEach { version ->
            assertTrue("schemaVersion $version", errorsFor(version, "3.8.0").isEmpty())
        }
        listOf("2", "\"3.8.1\"", "\"3.9.0-beta.1\"", "\"1\"", "1.5", "true", "null").forEach { version ->
            assertEquals(
                "schemaVersion $version",
                DefinitionErrorCode.UNSUPPORTED_SCHEMA_VERSION,
                errorsFor(version, "3.8.0").single().code
            )
        }
        assertEquals(
            DefinitionErrorCode.UNSUPPORTED_SCHEMA_VERSION,
            errorsFor("\"3.8.0\"", "3.8.0-beta.1").single().code
        )
        assertTrue(errorsFor("\"9.0.0\"", null).isEmpty())
    }

    @Test
    fun `refuses ids that collide with built-in ids, config keys, layouts and families`() {
        listOf(
            "retroarch_psp",
            "dolphin",
            "dolphin_wii",
            "pokedaisy_3ds",
            "retroarch_64_ngc",
            "cemu_wiiu",
            "dolphin_myfork",
            "adhoc_foo"
        ).forEach { id ->
            val error = singleError(emulator(id = id))
            assertEquals("id $id", DefinitionErrorCode.RESERVED_ID, error.code)
            assertEquals(id, error.detail)
        }
    }

    @Test
    fun `refuses ids without the custom prefix`() {
        assertEquals(DefinitionErrorCode.INVALID_ID, singleError(emulator(id = "my-emulator")).code)
        assertEquals(DefinitionErrorCode.INVALID_ID, singleError(emulator(id = "Custom-Upper")).code)
    }

    @Test
    fun `refuses a package a built-in emulator, family or save prefix owns`() {
        val builtin = singleError(emulator(packageName = "org.dolphinemu.dolphinemu"))
        assertEquals(DefinitionErrorCode.BUILTIN_PACKAGE_CONFLICT, builtin.code)
        assertEquals(EmulatorRegistry.getByPackage("org.dolphinemu.dolphinemu")?.displayName, builtin.detail)

        val familyMember = singleError(emulator(packageName = "org.dolphinemu.myfork"))
        assertEquals(DefinitionErrorCode.BUILTIN_PACKAGE_CONFLICT, familyMember.code)

        val savePrefix = singleError(emulator(packageName = "dev.lemon.fork"))
        assertEquals(DefinitionErrorCode.BUILTIN_PACKAGE_CONFLICT, savePrefix.code)
    }

    @Test
    fun `a custom emulator whose app became built-in yields to the built-in on its own platform`() {
        val builtinPackage = "org.ppsspp.ppsspp"
        val builtin = EmulatorRegistry.getByPackage(builtinPackage)

        val result = publish(
            "custom-ppsspp.json" to emulator(id = "custom-ppsspp", platforms = "[\"psp\"]", packageName = builtinPackage)
        )

        val error = result.errors.single()
        assertEquals(DefinitionErrorCode.BUILTIN_PACKAGE_CONFLICT, error.code)
        assertEquals(builtin?.displayName, error.detail)
        assertEquals(setOf("psp"), error.platformSlugs.toSet())
        assertEquals(builtin?.id, EmulatorRegistry.getByPackage(builtinPackage)?.id)
        assertNull(EmulatorRegistry.getById("custom-ppsspp"))
    }

    @Test
    fun `refuses package patterns that are too broad or overlap built-ins`() {
        listOf("*", "org.*", "com.example*", "com.[bad").forEach { pattern ->
            val error = singleError(emulator(extra = "\"packagePatterns\": [\"$pattern\"]"))
            assertEquals("pattern $pattern", DefinitionErrorCode.INVALID_PACKAGE_PATTERN, error.code)
        }
        listOf("org.dolphinemu.*", "dev.lemon2.*", "com.retroarch.fork.*").forEach { pattern ->
            val error = singleError(emulator(extra = "\"packagePatterns\": [\"$pattern\"]"))
            assertEquals("pattern $pattern", DefinitionErrorCode.BUILTIN_PATTERN_CONFLICT, error.code)
        }
        assertTrue(
            EmulatorDefinitionLoader.parseFile("ok.json", emulator(extra = "\"packagePatterns\": [\"com.example.testemu.*\"]"))
                .errors.isEmpty()
        )
    }

    @Test
    fun `refuses explicit families under the same id and pattern rules`() {
        fun family(baseId: String, pattern: String) = """
            {
              "schemaVersion": 1,
              "emulators": [],
              "families": [
                { "baseId": "$baseId", "displayNamePrefix": "Fork", "packagePatterns": ["$pattern"], "platforms": ["gba"] }
              ]
            }
        """.trimIndent()

        fun codeOf(json: String) = EmulatorDefinitionLoader.parseFile("bundle.json", json).errors.single().code

        assertEquals(DefinitionErrorCode.RESERVED_ID, codeOf(family("dolphin", "com.example.fork.*")))
        assertEquals(DefinitionErrorCode.INVALID_ID, codeOf(family("myfork", "com.example.fork.*")))
        assertEquals(DefinitionErrorCode.INVALID_PACKAGE_PATTERN, codeOf(family("custom-fork", "org.*")))
        assertEquals(DefinitionErrorCode.BUILTIN_PATTERN_CONFLICT, codeOf(family("custom-fork", "org.ppsspp.*")))
        assertTrue(
            EmulatorDefinitionLoader.parseFile("bundle.json", family("custom-fork", "com.example.fork.*")).errors.isEmpty()
        )
    }

    @Test
    fun `refuses save and state paths outside shared storage`() {
        listOf(
            "{extStorage}/Emu/../../data",
            "/data/data/com.example.testemu/files/saves",
            "/sdcard/Emu/saves",
            "{filesDir}/saves",
            "{extStorage}/Android/data/com.other.app/files/saves",
            "{extStorage}/Argosy/saves",
            "/storage/emulated/0/Argosy/saves"
        ).forEach { path ->
            val error = singleError(emulator(extra = "\"saves\": {\"handler\": \"sram_file\", \"defaultPaths\": [\"$path\"]}"))
            assertEquals("path $path", DefinitionErrorCode.INVALID_PATH, error.code)
            assertTrue(error.detail.orEmpty().startsWith("saves.defaultPaths"))
        }
        val statePath = singleError(
            emulator(
                platforms = "[\"3ds\"]",
                extra = "\"states\": {\"handler\": \"azahar_cst\", \"defaultPaths\": [\"/data/local/tmp\"]}"
            )
        )
        assertEquals(DefinitionErrorCode.INVALID_PATH, statePath.code)

        listOf(
            "{extStorage}/Emu/saves",
            "{anyStorage}/Emu/saves",
            "/storage/1234-ABCD/Emu/saves",
            "{extStorage}/Android/data/{package}/files/saves",
            "{extStorage}/Android/data/com.example.testemu/files/saves",
            "Emu/saves"
        ).forEach { path ->
            val parsed = EmulatorDefinitionLoader.parseFile(
                "ok.json",
                emulator(extra = "\"saves\": {\"handler\": \"sram_file\", \"defaultPaths\": [\"$path\"]}")
            )
            assertTrue("path $path: ${parsed.errors}", parsed.errors.isEmpty())
        }
    }

    @Test
    fun `refuses the root-only xbox handler`() {
        val error = singleError(emulator(platforms = "[\"xbox\"]", extra = "\"saves\": {\"handler\": \"xbox_udata\"}"))
        assertEquals(DefinitionErrorCode.HANDLER_NEEDS_BUILTIN, error.code)
        assertEquals("saves.handler: xbox_udata", error.detail)
    }

    @Test
    fun `refuses a save handler on a platform it does not serve`() {
        val base = singleError(emulator(platforms = "[\"wii\"]", extra = "\"saves\": {\"handler\": \"gc_gci\"}"))
        assertEquals(DefinitionErrorCode.INVALID_SAVES, base.code)
        assertEquals("saves.handler: gc_gci (wii)", base.detail)

        val perPlatform = singleError(
            emulator(
                platforms = "[\"gc\", \"wii\"]",
                extra = "\"saves\": {\"handler\": \"gc_gci\"}, \"platformSaves\": {\"wii\": {\"handler\": \"psp_savedata\"}}"
            )
        )
        assertEquals(DefinitionErrorCode.INVALID_SAVES, perPlatform.code)
        assertEquals("platformSaves.wii.handler: psp_savedata (wii)", perPlatform.detail)

        CustomSaveHandler.entries.filterNot { it == CustomSaveHandler.NONE || it == CustomSaveHandler.FOLDER }.forEach { handler ->
            assertTrue("$handler serves no platform", handler.platforms.isNotEmpty())
        }
    }

    @Test
    fun `a duplicate id across files names both files and keeps the first`() {
        val result = load(
            "a.json" to emulator(id = "custom-dup", packageName = "com.example.first"),
            "b.json" to emulator(id = "custom-dup", packageName = "com.example.second")
        )

        assertEquals(listOf("com.example.first"), result.definitions.map { it.packageName })
        val error = result.errors.single()
        assertEquals(DefinitionErrorCode.DUPLICATE_ID, error.code)
        assertEquals("b.json", error.fileName)
        assertEquals("a.json", error.otherFileName)
        assertEquals("custom-dup", error.detail)
        assertEquals(listOf("custom-dup"), result.files.first { it.fileName == "a.json" }.loadedIds)
        assertTrue(result.files.first { it.fileName == "b.json" }.loadedIds.isEmpty())
    }

    @Test
    fun `a bad entry does not stop the rest of a bundle from loading`() {
        val bundle = """
            {
              "schemaVersion": 1,
              "emulators": [
                { "id": "retroarch_psp", "displayName": "Bad", "platforms": ["psp"], "packageName": "com.example.bad" },
                { "id": "custom-good", "displayName": "Good", "platforms": ["gba"], "packageName": "com.example.good" }
              ]
            }
        """.trimIndent()

        val result = load("bundle.json" to bundle, "broken.json" to "{")

        assertEquals(listOf("custom-good"), result.definitions.map { it.id })
        assertEquals(
            setOf(DefinitionErrorCode.RESERVED_ID, DefinitionErrorCode.INVALID_JSON),
            result.errors.map { it.code }.toSet()
        )
    }

    @Test
    fun `azahar_cst preset and SerialAndSlot match title-id state files`() {
        val result = publish(
            "azahar-rf.json" to emulator(
                id = "custom-3ds-azahar-rf",
                platforms = "[\"3ds\"]",
                packageName = "io.example.azahar.rf",
                extra = "\"saves\": { \"handler\": \"3ds_sdmc\" }, \"states\": { \"handler\": \"azahar_cst\" }"
            )
        )
        val def = result.definitions.single()
        val stateConfig = def.toStatePathConfig()
        assertEquals(10, stateConfig?.maxSlots)

        val pattern = stateConfig?.slotPattern as StateSlotPattern.SerialAndSlot
        val key = StateNameKey(romBaseName = "IgnoredRom", serials = setOf("0004000000113200"))
        assertEquals(3, pattern.parseSlotNumber("0004000000113200.03.cst", key))
        assertNull(pattern.parseSlotNumber("0004000000999999.03.cst", key))
        assertEquals("0004000000113200.05.cst", pattern.targetFileName(key, 5, null))
        assertEquals("0004000000113200.02.cst", pattern.withSlot("0004000000113200.01.cst", 2))

        assertEquals(stateConfig, StatePathRegistry.getConfig(def.id))
        assertEquals(pattern, StatePathRegistry.serialPatternFor(def.id))
    }

    @Test
    fun `one published overlay feeds all four registries`() {
        val result = publish(
            "azahar.json" to emulator(
                id = "custom-3ds-fork",
                platforms = "[\"3ds\"]",
                packageName = "io.example.azaharfork",
                extra = "\"saves\": { \"handler\": \"3ds_sdmc\" }, \"states\": { \"handler\": \"azahar_cst\" }"
            )
        )
        val id = result.definitions.single().id
        val overlay = CustomEmulatorOverlays.user

        assertNotNull(overlay)
        assertSame(overlay?.emulatorsById?.get(id), EmulatorRegistry.getById(id))
        assertSame(overlay?.saveConfigs?.get(id), SavePathRegistry.getConfigForPlatform(id, "3ds"))
        assertSame(overlay?.stateConfigs?.get(id), StatePathRegistry.getConfig(id))
        assertEquals("azahar", SigilSaveHandler.layoutFor(id, "3ds"))
        assertEquals("azahar", SigilSaveHandler.layoutFor(id, "n3ds"))
        assertTrue(EmulatorRegistry.isCustom(id))
        assertFalse(EmulatorRegistry.isCustom("azahar"))

        CustomEmulatorOverlays.clear()

        assertNull(EmulatorRegistry.getById(id))
        assertNull(SavePathRegistry.getConfigForPlatform(id, "3ds"))
        assertNull(StatePathRegistry.getConfig(id))
        assertNull(SigilSaveHandler.layoutFor(id, "3ds"))
    }

    @Test
    fun `no custom files leaves every registry lookup equal to the built-ins`() {
        val emulators = EmulatorRegistry.getAll()
        val families = EmulatorRegistry.getEmulatorFamilies()
        val saveConfigs = SavePathRegistry.getAllConfigs()
        val stateConfigs = StatePathRegistry.getAllConfigs()

        CustomEmulatorOverlays.publish(CustomEmulatorOverlayBuilder.build(trusted, DefinitionLoadResult.EMPTY))

        assertTrue(CustomEmulatorOverlays.user?.isEmpty == true)
        assertEquals(emulators, EmulatorRegistry.getAll())
        assertEquals(families, EmulatorRegistry.getEmulatorFamilies())
        assertEquals(saveConfigs, SavePathRegistry.getAllConfigs())
        assertEquals(stateConfigs, StatePathRegistry.getAllConfigs())
        assertEquals("dolphin", SavePathRegistry.resolveConfigIdForPackage("org.dolphinemu.dolphinemu"))
        assertEquals("dolphin_standalone", SigilSaveHandler.layoutFor("dolphin", "gc"))
    }

    @Test
    fun `built-in families and save patterns win over an overlapping custom entry`() {
        val family = EmulatorFamily(
            baseId = "custom-dolphin-shadow",
            displayNamePrefix = "Shadow",
            packagePatterns = listOf("org.dolphinemu.*"),
            supportedPlatforms = setOf("gc"),
            launchAction = Intent.ACTION_VIEW,
            launchConfig = LaunchConfig.FileUri
        )
        CustomEmulatorOverlays.publish(
            CustomEmulatorOverlay(
                trusted = trusted,
                user = EmulatorDefinitionLayer(
                    emulators = emptyList(),
                    families = listOf(family),
                    saveConfigs = emptyMap(),
                    savePackages = mapOf("org.dolphinemu.dolphinemu" to "custom-dolphin-shadow"),
                    savePackagePatterns = listOf("org.dolphinemu.*" to "custom-dolphin-shadow"),
                    saveConfigPackages = emptyMap(),
                    stateConfigs = emptyMap(),
                    sigilLayouts = emptyMap()
                )
            )
        )

        assertEquals("dolphin_mmjr", EmulatorRegistry.findFamilyForPackage("org.dolphinemu.mmjr")?.baseId)
        assertEquals("dolphin", EmulatorRegistry.findFamilyForPackage("org.dolphinemu.dolphinemu.beta")?.baseId)
        assertEquals("dolphin_mmjr", SavePathRegistry.resolveConfigIdForPackage("org.dolphinemu.mmjr"))
        assertEquals("dolphin", SavePathRegistry.resolveConfigIdForPackage("org.dolphinemu.dolphinemu"))
        assertEquals("dolphin", SavePathRegistry.resolveConfigIdForPackage("org.dolphinemu.dolphinemu.beta"))
    }

    @Test
    fun `custom family and pattern resolve packages no built-in claims`() {
        publish(
            "fork.json" to emulator(
                id = "custom-3ds-azahar",
                platforms = "[\"3ds\"]",
                packageName = "io.example.azahar",
                extra = """
                  "packagePatterns": ["io.example.azahar.*"],
                  "saves": { "handler": "3ds_sdmc", "defaultPaths": ["{extStorage}/Android/data/{package}/files/sdmc/Nintendo 3DS"] },
                  "states": { "handler": "azahar_cst", "defaultPaths": ["/storage/emulated/0/Android/data/{package}/files/states"] }
                """.trimIndent()
            )
        )
        val family = EmulatorRegistry.findFamilyForPackage("io.example.azahar.fork")
        assertEquals("custom-3ds-azahar", family?.baseId)
        assertEquals("custom-3ds-azahar", SavePathRegistry.resolveConfigIdForPackage("io.example.azahar.fork"))

        val variantDef = family?.let { EmulatorRegistry.createDefFromFamily(it, "io.example.azahar.fork") }
            ?: error("custom family not published")
        EmulatorRegistry.setDetectedVariantPackages(mapOf(variantDef.id to variantDef.packageName))
        val stateConfig = StatePathRegistry.getConfig("custom-3ds-azahar")
        assertNotNull(stateConfig)
        assertEquals(
            listOf("/storage/emulated/0/Android/data/io.example.azahar.fork/files/states"),
            stateConfig?.let { StatePathRegistry.resolvePath(it, "3ds", emulatorPackage = variantDef.packageName) }
        )
        assertEquals(
            listOf("/storage/emulated/0/Android/data/io.example.azahar.fork/files/states"),
            stateConfig?.let { StatePathRegistry.resolvePath(it, "3ds", emulatorId = variantDef.id) }
        )
    }

    @Test
    fun `platformSaves with handler none blocks fallback to generic saves config`() {
        val result = publish(
            "gconly.json" to emulator(
                id = "custom-dolphin-gc-only",
                platforms = "[\"gc\", \"wii\"]",
                packageName = "org.example.gconly",
                extra = """
                  "saves": { "handler": "gc_gci", "defaultPaths": ["/storage/emulated/0/Android/data/{package}/files/GC"] },
                  "platformSaves": { "wii": { "handler": "none" } }
                """.trimIndent()
            )
        )
        val def = result.definitions.single()

        assertNotNull(SavePathRegistry.getConfigForPlatform(def.id, "gc"))
        assertNull(SavePathRegistry.getConfigForPlatform(def.id, "wii"))
        assertTrue(SavePathRegistry.canSyncWithSettings(def.id, saveSyncEnabled = true, platformSlug = "gc"))
        assertFalse(SavePathRegistry.canSyncWithSettings(def.id, saveSyncEnabled = true, platformSlug = "wii"))
        assertEquals(false, CustomEmulatorOverlays.user?.saveConfigs?.get("${def.id}_wii")?.isUsable)
    }

    @Test
    fun `addPlatformToJson extends existing profile platforms and adds platformSaves when the save spec differs`() {
        val gbaTemplate = EmulatorTemplateGenerator.generate("gba", "org.example.multi", "MultiEmu")
        val withSnes = EmulatorTemplateGenerator.addPlatformToJson(gbaTemplate.json, gbaTemplate.id, "snes").orEmpty()
        val parsedSnes = EmulatorDefinitionLoader.parseFile("multi.json", withSnes)
        assertTrue("Errors: ${parsedSnes.errors}", parsedSnes.errors.isEmpty())
        val snesDef = parsedSnes.emulators.single()
        val snesSpec = EmulatorTemplateGenerator.defaultSaveSpec("snes")
        assertEquals(setOf("gba", "snes"), snesDef.platforms)
        assertEquals(snesSpec.handler, snesDef.platformSaves["snes"]?.handler)
        assertEquals(snesSpec.defaultPaths, snesDef.platformSaves["snes"]?.defaultPaths)
        assertEquals(snesSpec.extensions, snesDef.platformSaves["snes"]?.extensions)

        val withWii = EmulatorTemplateGenerator.addPlatformToJson(withSnes, gbaTemplate.id, "wii").orEmpty()
        val wiiDef = EmulatorDefinitionLoader.parseFile("multi.json", withWii).emulators.single()
        val wiiSpec = EmulatorTemplateGenerator.defaultSaveSpec("wii")
        assertEquals(setOf("gba", "snes", "wii"), wiiDef.platforms)
        assertEquals(wiiSpec.handler, wiiDef.platformSaves["wii"]?.handler)
        assertEquals(wiiSpec.defaultPaths, wiiDef.platformSaves["wii"]?.defaultPaths)

        val nesTemplate = EmulatorTemplateGenerator.generate("nes", "org.example.cart", "CartEmu")
        val nesWithSnes = EmulatorTemplateGenerator.addPlatformToJson(nesTemplate.json, nesTemplate.id, "snes").orEmpty()
        val cartDef = EmulatorDefinitionLoader.parseFile("cart.json", nesWithSnes).emulators.single()
        assertEquals(setOf("nes", "snes"), cartDef.platforms)
        assertTrue(cartDef.platformSaves.isEmpty())

        val bundleJson = """
            {
              "schemaVersion": 1,
              "emulators": [
                {
                  "id": "custom-pack-gc",
                  "displayName": "Pack GC",
                  "platforms": ["gc"],
                  "packageName": "org.example.packgc",
                  "saves": {
                    "handler": "gc_gci",
                    "defaultPaths": ["{extStorage}/Android/data/{package}/files/GC"]
                  }
                }
              ]
            }
        """.trimIndent()
        val updatedBundle = EmulatorTemplateGenerator.addPlatformToJson(bundleJson, "custom-pack-gc", "wii").orEmpty()
        val bundleDef = EmulatorDefinitionLoader.parseFile("pack.json", updatedBundle).emulators.single()
        assertEquals(setOf("gc", "wii"), bundleDef.platforms)
        assertEquals(CustomSaveHandler.WII_NAND, bundleDef.platformSaves["wii"]?.handler)
    }
}
