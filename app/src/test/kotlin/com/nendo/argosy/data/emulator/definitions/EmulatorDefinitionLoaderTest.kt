package com.nendo.argosy.data.emulator.definitions

import android.content.Intent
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
import org.junit.Assert.assertTrue
import org.junit.Test

class EmulatorDefinitionLoaderTest {

    @After
    fun tearDown() {
        EmulatorRegistry.clearUserOverlay()
        EmulatorRegistry.setDetectedVariantPackages(emptyMap())
        SavePathRegistry.clearUserOverlay()
        StatePathRegistry.clearUserOverlay()
        SigilSaveHandler.clearCustomLayouts()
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
        assertEquals(1, parsed.emulators.size)

        val def = parsed.emulators.single()
        val emuDef = def.toEmulatorDef()
        assertEquals("custom-wiiu-fractal", emuDef.id)
        assertEquals(setOf("wiiu"), emuDef.supportedPlatforms)
        assertEquals(LaunchConfig.FileUri, emuDef.launchConfig)

        val mappings = def.toSaveMappings()
        assertEquals(1, mappings.size)
        assertEquals("cemu", mappings.single().sigilLayout)
        assertTrue(mappings.single().config.usesFolderBasedSaves)
        assertTrue(mappings.single().config.usesPackageTemplate)
        assertFalse(SavePathRegistry.supportsPerGameSavePath(mappings.single().config, "wiiu"))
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

        val parsed = EmulatorDefinitionLoader.parseFile("bundle.json", json)
        assertTrue("Unexpected errors: ${parsed.errors}", parsed.errors.isEmpty())

        val def = parsed.emulators.single()
        val emuDef = def.toEmulatorDef()
        assertEquals(LaunchMethod.SHELL, emuDef.defaultLaunchMethod)
        val launch = emuDef.launchConfig as LaunchConfig.Custom
        assertEquals("org.example.dolphinfork.MainActivity", launch.activityClass)
        assertEquals(ExtraValue.FileUri, launch.intentExtras["AutoStartFile"])

        val mappings = def.toSaveMappings()
        val saveConfigs = mappings.associate { it.configKey to it.config }
        val configPackages = mappings.associate { it.configKey to def.packageName }
        SavePathRegistry.setUserOverlay(saveConfigs, mapOf(def.packageName to def.id), configIdToPackage = configPackages)

        val gcConfig = SavePathRegistry.getConfigForPlatformByPackage(def.packageName, "gc")
        val wiiConfig = SavePathRegistry.getConfigForPlatformByPackage(def.packageName, "wii")
        assertNotNull(gcConfig)
        assertNotNull(wiiConfig)
        assertTrue(gcConfig!!.usesGciFormat)
        assertTrue(wiiConfig!!.usesFolderBasedSaves)
        assertEquals(listOf("{extStorage}/DolphinFork/GC"), gcConfig.defaultPaths)
        assertEquals(listOf("{extStorage}/DolphinFork/Wii/title/00010000"), wiiConfig.defaultPaths)
    }

    @Test
    fun `platformSaves with package template expands using configId package mapping`() {
        val json = """
            {
              "schemaVersion": 1,
              "id": "custom-multi-emu",
              "displayName": "Multi Emu",
              "platforms": ["gc", "wii"],
              "packageName": "org.example.multiemu",
              "platformSaves": {
                "wii": {
                  "handler": "wii_nand",
                  "defaultPaths": ["/data/emulated/Android/data/{package}/files/Wii/title/00010000"]
                }
              }
            }
        """.trimIndent()

        val def = EmulatorDefinitionLoader.parseFile("multi.json", json).emulators.single()
        val mappings = def.toSaveMappings()
        val saveConfigs = mappings.associate { it.configKey to it.config }
        val configPackages = mappings.associate { it.configKey to def.packageName }
        SavePathRegistry.setUserOverlay(saveConfigs, mapOf(def.packageName to def.id), configIdToPackage = configPackages)

        val wiiConfig = SavePathRegistry.getConfigForPlatform(def.id, "wii")!!
        val resolved = SavePathRegistry.resolvePath(wiiConfig, "wii")
        assertEquals(
            listOf("/data/emulated/Android/data/org.example.multiemu/files/Wii/title/00010000"),
            resolved
        )
        assertTrue(SavePathRegistry.canSyncWithSettings(def.id, saveSyncEnabled = true, platformSlug = "wii"))
        assertFalse(SavePathRegistry.canSyncWithSettings(def.id, saveSyncEnabled = true, platformSlug = "gc"))
    }

    @Test
    fun `maps launch uri types, extra rom modes, static extras, and custom scheme`() {
        val docViewJson = """
            {
              "schemaVersion": 1,
              "id": "custom-doc-view",
              "displayName": "DocView",
              "platforms": ["gba"],
              "packageName": "com.example.docview",
              "launch": {
                "uriType": "document_uri",
                "mimeType": "application/x-gba-rom"
              },
              "saves": {
                "handler": "sram_file",
                "extensions": ["sav"]
              }
            }
        """.trimIndent()
        val docDef = EmulatorDefinitionLoader.parseFile("doc.json", docViewJson).emulators.single()
        val docLaunch = docDef.toEmulatorDef().launchConfig as LaunchConfig.Custom
        assertEquals(RomBindingFormat.DOCUMENT_URI, docLaunch.defaultDataBinding)
        assertEquals("application/x-gba-rom", docLaunch.mimeTypeOverride)
        assertTrue(SavePathRegistry.supportsPerGameSavePath(docDef.toSaveMappings().single().config, "gba"))

        val filePathViewJson = """
            {
              "schemaVersion": 1,
              "id": "custom-path-view",
              "displayName": "PathView",
              "platforms": ["gba"],
              "packageName": "com.example.pathview",
              "launch": {
                "uriType": "file_path"
              }
            }
        """.trimIndent()
        val pathLaunch = EmulatorDefinitionLoader.parseFile("path.json", filePathViewJson)
            .emulators.single().toEmulatorDef().launchConfig as LaunchConfig.Custom
        assertEquals(RomBindingFormat.ABSOLUTE_PATH, pathLaunch.defaultDataBinding)

        val extraStringJson = """
            {
              "schemaVersion": 1,
              "id": "custom-extra-str",
              "displayName": "ExtraStr",
              "platforms": ["ps2"],
              "packageName": "com.example.extrastr",
              "launch": {
                "action": "android.intent.action.MAIN",
                "activity": "com.example.extrastr.EmuActivity",
                "uriType": "file_provider",
                "extraRomKey": "bootPath",
                "extraRomAsString": true,
                "extras": {
                  "resumeState": false,
                  "mode": "fast"
                }
              }
            }
        """.trimIndent()
        val extraLaunch = EmulatorDefinitionLoader.parseFile("extra.json", extraStringJson)
            .emulators.single().toEmulatorDef().launchConfig as LaunchConfig.Custom
        assertEquals(ExtraValue.FileUriString, extraLaunch.intentExtras["bootPath"])
        assertEquals(ExtraValue.BooleanLiteral(false), extraLaunch.intentExtras["resumeState"])
        assertEquals(ExtraValue.Literal("fast"), extraLaunch.intentExtras["mode"])
        assertNull(extraLaunch.defaultDataBinding)

        val schemeJson = """
            {
              "schemaVersion": 1,
              "id": "custom-scheme-emu",
              "displayName": "SchemeEmu",
              "platforms": ["gba"],
              "packageName": "com.example.scheme",
              "launch": {
                "type": "custom_scheme",
                "scheme": "myemu",
                "authority": "launch"
              }
            }
        """.trimIndent()
        val schemeLaunch = EmulatorDefinitionLoader.parseFile("scheme.json", schemeJson)
            .emulators.single().toEmulatorDef().launchConfig as LaunchConfig.CustomScheme
        assertEquals("myemu", schemeLaunch.scheme)
        assertEquals("launch", schemeLaunch.authority)
    }

    @Test
    fun `rejects invalid json, bad schemaVersion, adhoc id, unknown platform, and bad handlers`() {
        val badSyntax = EmulatorDefinitionLoader.parseFile("broken.json", "{ not json")
        assertTrue(badSyntax.emulators.isEmpty())
        assertEquals(DefinitionErrorCode.INVALID_JSON, badSyntax.errors.single().code)

        val badVersion = EmulatorDefinitionLoader.parseFile("v2.json", """{"schemaVersion": 2}""")
        assertEquals(DefinitionErrorCode.UNSUPPORTED_SCHEMA_VERSION, badVersion.errors.single().code)

        val adhocId = EmulatorDefinitionLoader.parseFile(
            "adhoc.json",
            """{"schemaVersion":1,"id":"adhoc_foo","displayName":"Foo","platforms":["gba"],"packageName":"com.foo.bar"}"""
        )
        assertTrue(adhocId.emulators.isEmpty())
        assertEquals(DefinitionErrorCode.INVALID_ID, adhocId.errors.single().code)

        val badPlatform = EmulatorDefinitionLoader.parseFile(
            "plat.json",
            """{"schemaVersion":1,"id":"custom-bad","displayName":"Bad","platforms":["nonexistent"],"packageName":"com.foo.bar"}"""
        )
        assertTrue(badPlatform.emulators.isEmpty())
        assertEquals(DefinitionErrorCode.UNKNOWN_PLATFORM, badPlatform.errors.single().code)
        assertEquals("nonexistent", badPlatform.errors.single().detail)

        val badSaveHandler = EmulatorDefinitionLoader.parseFile(
            "save.json",
            """{"schemaVersion":1,"id":"custom-bad","displayName":"Bad","platforms":["wiiu"],"packageName":"com.foo.bar","saves":{"handler":"bogus"}}"""
        )
        assertTrue(badSaveHandler.emulators.isEmpty())
        assertEquals(DefinitionErrorCode.INVALID_SAVES, badSaveHandler.errors.single().code)
        assertEquals(setOf("wiiu"), badSaveHandler.errors.single().platformSlugs)

        val incompleteCustomState = EmulatorDefinitionLoader.parseFile(
            "state.json",
            """{"schemaVersion":1,"id":"custom-bad","displayName":"Bad","platforms":["3ds"],"packageName":"com.foo.bar","states":{"handler":"custom","pattern":"serial_and_slot","extension":"cst"}}"""
        )
        assertTrue(incompleteCustomState.emulators.isEmpty())
        assertEquals(DefinitionErrorCode.INVALID_STATES, incompleteCustomState.errors.single().code)

        val badPackagePattern = EmulatorDefinitionLoader.parseFile(
            "pattern.json",
            """{"schemaVersion":1,"id":"custom-bad","displayName":"Bad","platforms":["wiiu"],"packageName":"com.foo.bar","packagePatterns":["com.foo.[invalid"]}"""
        )
        assertTrue(badPackagePattern.emulators.isEmpty())
        assertEquals(DefinitionErrorCode.INVALID_PACKAGE_NAME, badPackagePattern.errors.single().code)

        val badMaxSlots = EmulatorDefinitionLoader.parseFile(
            "slots.json",
            """{"schemaVersion":1,"id":"custom-bad","displayName":"Bad","platforms":["3ds"],"packageName":"com.foo.bar","states":{"handler":"azahar_cst","maxSlots":"ten"}}"""
        )
        assertTrue(badMaxSlots.emulators.isEmpty())
        assertEquals(DefinitionErrorCode.INVALID_STATES, badMaxSlots.errors.single().code)
    }

    @Test
    fun `matching builtin id overrides while conflicting package under different id is rejected`() {
        val overrideDef = EmulatorDefinition(
            id = "dolphin",
            displayName = "Dolphin Custom",
            platforms = setOf("gc", "wii"),
            packageName = "org.dolphinemu.dolphinemu.custom"
        )
        val shadowDef = EmulatorDefinition(
            id = "custom-dolphin-shadow",
            displayName = "Shadow",
            platforms = setOf("gc"),
            packageName = "org.dolphinemu.dolphinemu"
        )

        val (accepted, errors) = EmulatorDefinitionLoader.filterAgainstBuiltins(
            definitions = listOf("override.json" to overrideDef, "shadow.json" to shadowDef),
            isBuiltinId = EmulatorRegistry::isBuiltinId,
            isBuiltinPackage = EmulatorRegistry::isBuiltinPackage
        )
        assertEquals(listOf("dolphin"), accepted.map { it.id })
        assertEquals(1, errors.size)
        assertEquals("shadow.json", errors.single().fileName)
        assertEquals(DefinitionErrorCode.BUILTIN_PACKAGE_CONFLICT, errors.single().code)

        EmulatorRegistry.setUserOverlay(accepted.map { it.toEmulatorDef() })
        assertEquals("Dolphin Custom", EmulatorRegistry.getById("dolphin")?.displayName)
        assertEquals("dolphin", EmulatorRegistry.getByPackage("org.dolphinemu.dolphinemu.custom")?.id)
        assertNull(EmulatorRegistry.getByPackage("org.dolphinemu.dolphinemu"))
        assertTrue(EmulatorRegistry.isCustom("dolphin"))
    }

    @Test
    fun `azahar_cst preset and SerialAndSlot match title-id state files`() {
        val json = """
            {
              "schemaVersion": 1,
              "id": "custom-3ds-azahar-rf",
              "displayName": "Azahar RF",
              "platforms": ["3ds"],
              "packageName": "io.example.azahar.rf",
              "saves": { "handler": "3ds_sdmc" },
              "states": { "handler": "azahar_cst" }
            }
        """.trimIndent()

        val def = EmulatorDefinitionLoader.parseFile("azahar-rf.json", json).emulators.single()
        val stateConfig = def.toStatePathConfig()
        assertNotNull(stateConfig)
        assertEquals(10, stateConfig!!.maxSlots)

        val pattern = stateConfig.slotPattern as StateSlotPattern.SerialAndSlot
        val key = StateNameKey(romBaseName = "IgnoredRom", serials = setOf("0004000000113200"))

        assertEquals(3, pattern.parseSlotNumber("0004000000113200.03.cst", key))
        assertNull(pattern.parseSlotNumber("0004000000999999.03.cst", key))
        assertEquals("0004000000113200.05.cst", pattern.targetFileName(key, 5, null))
        assertEquals("0004000000113200.02.cst", pattern.withSlot("0004000000113200.01.cst", 2))

        StatePathRegistry.setUserOverlay(mapOf(def.id to stateConfig))
        assertEquals(stateConfig, StatePathRegistry.getConfig(def.id))
        assertEquals(pattern, StatePathRegistry.serialPatternFor(def.id))
    }

    @Test
    fun `standalone files override bundle entries with the same id regardless of filename order`() {
        val standalone = EmulatorDefinitionLoader.parseFile(
            "a-fractal.json",
            """
            {
              "schemaVersion": 1,
              "id": "custom-wiiu-fractal",
              "displayName": "Fractal Local",
              "platforms": ["wiiu"],
              "packageName": "dev.dfd.fractal"
            }
            """.trimIndent()
        )
        val bundle = EmulatorDefinitionLoader.parseFile(
            "z-pack.json",
            """
            {
              "schemaVersion": 1,
              "emulators": [
                {
                  "id": "custom-wiiu-fractal",
                  "displayName": "Fractal Pack",
                  "platforms": ["wiiu"],
                  "packageName": "dev.dfd.fractal"
                }
              ]
            }
            """.trimIndent()
        )

        val ordered = EmulatorDefinitionLoader.orderDefinitions(
            listOf("a-fractal.json" to standalone, "z-pack.json" to bundle)
        )
        val (accepted, errors) = EmulatorDefinitionLoader.filterAgainstBuiltins(
            definitions = ordered,
            isBuiltinId = { false },
            isBuiltinPackage = { false }
        )
        assertTrue(errors.isEmpty())
        assertEquals("Fractal Local", accepted.single().displayName)
    }

    @Test
    fun `builtin id override replaces saves, platformSaves, states, and sigil layouts as a whole`() {
        val disabledJson = """
            {
              "schemaVersion": 1,
              "id": "dolphin",
              "displayName": "Dolphin Disabled",
              "platforms": ["gc", "wii"],
              "packageName": "org.dolphinemu.dolphinemu",
              "saves": { "handler": "none" }
            }
        """.trimIndent()
        val disabledDef = EmulatorDefinitionLoader.parseFile("dolphin-off.json", disabledJson).emulators.single()
        val overriddenIds = setOf(disabledDef.id)
        SavePathRegistry.setUserOverlay(emptyMap(), emptyMap(), overriddenIds = overriddenIds)
        StatePathRegistry.setUserOverlay(emptyMap(), overriddenIds = overriddenIds)
        SigilSaveHandler.setCustomLayouts(emptyMap(), overriddenIds = overriddenIds)

        assertNull(SavePathRegistry.getConfig("dolphin"))
        assertNull(SavePathRegistry.getConfigForPlatform("dolphin", "wii"))
        assertNull(SavePathRegistry.getConfigByPackage("org.dolphinemu.dolphinemu"))
        assertNull(SigilSaveHandler.layoutFor("dolphin", "gc"))
        assertNull(SigilSaveHandler.layoutFor("dolphin_wii", "wii"))

        assertNotNull(StatePathRegistry.getConfig("ppsspp"))
        assertNotNull(SavePathRegistry.getConfig("ppsspp_gold"))
        assertNotNull(StatePathRegistry.getConfig("ppsspp_gold"))
        assertNotNull(SigilSaveHandler.layoutFor("ppsspp_gold", "psp"))

        EmulatorRegistry.setUserOverlay(
            listOf(
                EmulatorDefinition(
                    id = "ppsspp",
                    displayName = "PPSSPP Custom",
                    platforms = setOf("psp"),
                    packageName = "org.ppsspp.ppsspp"
                ).toEmulatorDef()
            )
        )
        SavePathRegistry.setUserOverlay(emptyMap(), emptyMap(), overriddenIds = setOf("ppsspp"))
        StatePathRegistry.setUserOverlay(emptyMap(), overriddenIds = setOf("ppsspp"))
        SigilSaveHandler.setCustomLayouts(emptyMap(), overriddenIds = setOf("ppsspp"))

        assertNull(SavePathRegistry.getConfig("ppsspp"))
        assertNull(StatePathRegistry.getConfig("ppsspp"))
        assertNull(SigilSaveHandler.layoutFor("ppsspp", "psp"))
        assertTrue(EmulatorRegistry.isCustom("ppsspp"))

        assertNotNull(SavePathRegistry.getConfig("ppsspp_gold"))
        assertNotNull(StatePathRegistry.getConfig("ppsspp_gold"))
        assertNotNull(SigilSaveHandler.layoutFor("ppsspp_gold", "psp"))
        assertFalse(EmulatorRegistry.isCustom("ppsspp_gold"))

        val genericJson = """
            {
              "schemaVersion": 1,
              "id": "dolphin",
              "displayName": "Dolphin Generic",
              "platforms": ["gc", "wii"],
              "packageName": "org.dolphinemu.dolphinemu",
              "saves": {
                "handler": "sram_file",
                "defaultPaths": ["/custom/dolphin/saves"]
              }
            }
        """.trimIndent()
        val genericDef = EmulatorDefinitionLoader.parseFile("dolphin-generic.json", genericJson).emulators.single()
        val mappings = genericDef.toSaveMappings()
        SavePathRegistry.setUserOverlay(
            configs = mappings.associate { it.configKey to it.config },
            packageToConfigId = mapOf(genericDef.packageName to genericDef.id),
            overriddenIds = setOf(genericDef.id)
        )
        val wiiResolved = SavePathRegistry.getConfigForPlatform("dolphin", "wii")
        assertNotNull(wiiResolved)
        assertEquals(listOf("/custom/dolphin/saves"), wiiResolved!!.defaultPaths)
    }

    @Test
    fun `fork state paths expand package using selected variant package`() {
        val json = """
            {
              "schemaVersion": 1,
              "id": "custom-3ds-azahar",
              "displayName": "Azahar Custom",
              "platforms": ["3ds"],
              "packageName": "io.example.azahar",
              "packagePatterns": ["io.example.azahar.*"],
              "states": {
                "handler": "azahar_cst",
                "defaultPaths": ["/storage/emulated/0/Android/data/{package}/files/states"]
              }
            }
        """.trimIndent()
        val def = EmulatorDefinitionLoader.parseFile("azahar.json", json).emulators.single()
        val stateConfig = def.toStatePathConfig()!!
        val family = def.toEmulatorFamilyOrNull()!!
        val variantDef = EmulatorRegistry.createDefFromFamily(family, "io.example.azahar.fork")
        EmulatorRegistry.setUserOverlay(listOf(def.toEmulatorDef()), listOf(family))
        EmulatorRegistry.setDetectedVariantPackages(mapOf(variantDef.id to variantDef.packageName))
        StatePathRegistry.setUserOverlay(mapOf(def.id to stateConfig), setOf(def.id))

        assertEquals(
            listOf("/storage/emulated/0/Android/data/io.example.azahar.fork/files/states"),
            StatePathRegistry.resolvePath(stateConfig, "3ds", emulatorPackage = variantDef.packageName)
        )
        assertEquals(
            listOf("/storage/emulated/0/Android/data/io.example.azahar.fork/files/states"),
            StatePathRegistry.resolvePath(stateConfig, "3ds", emulatorId = variantDef.id)
        )
    }

    @Test
    fun `custom sigil layout lookup falls back to user overlay`() {
        SigilSaveHandler.setCustomLayouts(mapOf(("wiiu" to "custom-wiiu-fractal") to "cemu"))
        assertEquals("cemu", SigilSaveHandler.layoutFor("custom-wiiu-fractal", "wiiu"))
        assertEquals("cemu", SigilSaveHandler.layoutFor("cemu", "wiiu"))
    }

    @Test
    fun `platformSaves with handler none blocks fallback to generic saves config`() {
        val json = """
            {
              "schemaVersion": 1,
              "id": "custom-dolphin-gc-only",
              "displayName": "Dolphin GC Only",
              "platforms": ["gc", "wii"],
              "packageName": "org.example.dolphin.gconly",
              "saves": {
                "handler": "gc_gci",
                "defaultPaths": ["/storage/emulated/0/Android/data/{package}/files/GC"]
              },
              "platformSaves": {
                "wii": { "handler": "none" }
              }
            }
        """.trimIndent()
        val def = EmulatorDefinitionLoader.parseFile("gconly.json", json).emulators.single()
        val configs = def.toSaveMappings().associate { it.configKey to it.config }
        SavePathRegistry.setUserOverlay(
            configs,
            mapOf(def.packageName to def.id),
            overriddenIds = setOf(def.id)
        )

        assertNotNull(SavePathRegistry.getConfigForPlatform(def.id, "gc"))
        assertNull(SavePathRegistry.getConfigForPlatform(def.id, "wii"))
        assertTrue(SavePathRegistry.canSyncWithSettings(def.id, saveSyncEnabled = true, platformSlug = "gc"))
        assertFalse(SavePathRegistry.canSyncWithSettings(def.id, saveSyncEnabled = true, platformSlug = "wii"))
        assertFalse(configs.getValue("${def.id}_wii").isUsable)
    }

    @Test
    fun `custom family takes priority over overlapping builtin family`() {
        val json = """
            {
              "schemaVersion": 1,
              "id": "custom-dolphin-myfork",
              "displayName": "Dolphin MyFork",
              "platforms": ["gc", "wii"],
              "packageName": "org.dolphinemu.myfork",
              "packagePatterns": ["org.dolphinemu.myfork.*"],
              "saves": {
                "handler": "gc_gci",
                "defaultPaths": ["/custom/myfork/GC"]
              }
            }
        """.trimIndent()
        val def = EmulatorDefinitionLoader.parseFile("myfork.json", json).emulators.single()
        val family = def.toEmulatorFamilyOrNull()!!
        val configs = def.toSaveMappings().associate { it.configKey to it.config }
        EmulatorRegistry.setUserOverlay(listOf(def.toEmulatorDef()), listOf(family))
        SavePathRegistry.setUserOverlay(
            configs = configs,
            packageToConfigId = mapOf(def.packageName to def.id),
            packagePatterns = def.packagePatterns.map { it to def.id },
            overriddenIds = setOf(def.id)
        )

        assertEquals("custom-dolphin-myfork", EmulatorRegistry.findFamilyForPackage("org.dolphinemu.myfork.nightly")?.baseId)
        assertEquals("dolphin", EmulatorRegistry.findFamilyForPackage("org.dolphinemu.mmjr")?.baseId)
        assertEquals(def.id, SavePathRegistry.resolveConfigIdForPackage("org.dolphinemu.myfork.nightly"))
        assertEquals("dolphin_mmjr", SavePathRegistry.resolveConfigIdForPackage("org.dolphinemu.mmjr"))
        assertEquals("dolphin", SavePathRegistry.resolveConfigIdForPackage("org.dolphinemu.dolphinemu.beta"))
        assertEquals(
            listOf("/custom/myfork/GC"),
            SavePathRegistry.getConfigForPlatformByPackage("org.dolphinemu.myfork.nightly", "gc")?.defaultPaths
        )
        assertEquals(
            "dolphin",
            SavePathRegistry.getConfigForPlatformByPackage("org.dolphinemu.dolphinemu.beta", "gc")?.emulatorId
        )
    }

    @Test
    fun `addPlatformToJson extends existing profile platforms and adds platformSaves when the save spec differs`() {
        val gbaTemplate = EmulatorTemplateGenerator.generate("gba", "org.example.multi", "MultiEmu")
        val withSnes = EmulatorTemplateGenerator.addPlatformToJson(gbaTemplate.json, gbaTemplate.id, "snes")
        assertNotNull(withSnes)
        val parsedSnes = EmulatorDefinitionLoader.parseFile("multi.json", withSnes!!).emulators.single()
        val snesSpec = EmulatorTemplateGenerator.defaultSaveSpec("snes")
        assertEquals(setOf("gba", "snes"), parsedSnes.platforms)
        assertEquals(snesSpec.handler, parsedSnes.platformSaves["snes"]?.handler)
        assertEquals(snesSpec.defaultPaths, parsedSnes.platformSaves["snes"]?.defaultPaths)
        assertEquals(snesSpec.extensions, parsedSnes.platformSaves["snes"]?.extensions)

        val withWii = EmulatorTemplateGenerator.addPlatformToJson(withSnes, gbaTemplate.id, "wii")
        assertNotNull(withWii)
        val parsedWii = EmulatorDefinitionLoader.parseFile("multi.json", withWii!!).emulators.single()
        val wiiSpec = EmulatorTemplateGenerator.defaultSaveSpec("wii")
        assertEquals(setOf("gba", "snes", "wii"), parsedWii.platforms)
        assertEquals(wiiSpec.handler, parsedWii.platformSaves["wii"]?.handler)
        assertEquals(wiiSpec.defaultPaths, parsedWii.platformSaves["wii"]?.defaultPaths)

        val nesTemplate = EmulatorTemplateGenerator.generate("nes", "org.example.cart", "CartEmu")
        val nesWithSnes = EmulatorTemplateGenerator.addPlatformToJson(nesTemplate.json, nesTemplate.id, "snes")
        assertNotNull(nesWithSnes)
        val parsedCart = EmulatorDefinitionLoader.parseFile("cart.json", nesWithSnes!!).emulators.single()
        assertEquals(setOf("nes", "snes"), parsedCart.platforms)
        assertTrue(parsedCart.platformSaves.isEmpty())

        val bundleJson = """
            {
              "schemaVersion": 1,
              "emulators": [
                {
                  "id": "pack-gc",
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
        val updatedBundle = EmulatorTemplateGenerator.addPlatformToJson(bundleJson, "pack-gc", "wii")
        assertNotNull(updatedBundle)
        val parsedBundle = EmulatorDefinitionLoader.parseFile("pack.json", updatedBundle!!).emulators.single()
        assertEquals(setOf("gc", "wii"), parsedBundle.platforms)
        assertEquals(CustomSaveHandler.WII_NAND, parsedBundle.platformSaves["wii"]?.handler)
    }
}
