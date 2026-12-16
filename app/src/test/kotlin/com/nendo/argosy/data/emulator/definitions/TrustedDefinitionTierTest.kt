package com.nendo.argosy.data.emulator.definitions

import com.nendo.argosy.data.emulator.CustomEmulatorOverlay
import com.nendo.argosy.data.emulator.CustomEmulatorOverlays
import com.nendo.argosy.data.emulator.EmulatorDefinitionLayer
import com.nendo.argosy.data.emulator.EmulatorRegistry
import com.nendo.argosy.data.emulator.SavePathRegistry
import com.nendo.argosy.data.emulator.StatePathRegistry
import com.nendo.argosy.data.sync.platform.SigilSaveHandler
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TrustedDefinitionTierTest {

    @After
    fun tearDown() {
        CustomEmulatorOverlays.clear()
    }

    private fun trustedLayer(json: String): EmulatorDefinitionLayer {
        val result = TrustedDefinitionStore.loadTrusted(json)
        assertTrue("Unexpected errors: ${result.errors}", result.errors.isEmpty())
        return CustomEmulatorOverlayBuilder.buildLayer(result, DefinitionTier.Trusted)
    }

    private fun publishTrusted(json: String): EmulatorDefinitionLayer =
        trustedLayer(json).also { CustomEmulatorOverlays.publish(CustomEmulatorOverlay(it, EmulatorDefinitionLayer.EMPTY)) }

    private val replacingBundle = """
        {
          "schemaVersion": 1,
          // ---- Game Boy Advance ----
          "emulators": [
            {
              "id": "pizza_boy_gba",
              "displayName": "Pizza Replaced",
              "platforms": ["gba"],
              "packageName": "it.dbtecno.pizzaboygba",
              "saves": { "handler": "sram_file", "defaultPaths": ["/data/data/it.dbtecno.pizzaboygba/saves"] },
              "states": { "handler": "pizzaboy_state", "maxSlots": 3 },
            },
            {
              "id": "citra_mmj",
              "displayName": "Citra Replaced",
              "platforms": ["3ds"],
              "packageName": "org.example.citrammj",
              "saves": { "handler": "3ds_sdmc", "defaultPaths": ["{extStorage}/citra-replaced/sdmc"] }
            }
          ],
          "families": [
            { "baseId": "vita3k", "displayNamePrefix": "Vita Replaced", "packagePatterns": ["org.vita3k.emulator*"], "platforms": ["vita"] }
          ]
        }
    """.trimIndent()

    @Test
    fun `a trusted definition replaces the Kotlin entry with its id in every registry`() {
        val before = EmulatorRegistry.getAll().map { it.id }
        val kotlinLayout = SigilSaveHandler.layoutFor("citra_mmj", "3ds")

        publishTrusted(replacingBundle)

        assertEquals("Pizza Replaced", EmulatorRegistry.getById("pizza_boy_gba")?.displayName)
        assertEquals("Pizza Replaced", EmulatorRegistry.getByPackage("it.dbtecno.pizzaboygba")?.displayName)
        assertEquals(before, EmulatorRegistry.getAll().map { it.id })
        assertEquals(
            listOf("/data/data/it.dbtecno.pizzaboygba/saves"),
            SavePathRegistry.getConfig("pizza_boy_gba")?.defaultPaths
        )
        assertEquals(3, StatePathRegistry.getConfig("pizza_boy_gba")?.maxSlots)
        assertEquals("Vita Replaced", EmulatorRegistry.findFamilyForPackage("org.vita3k.emulator.nightly")?.displayNamePrefix)
        assertEquals(1, EmulatorRegistry.getEmulatorFamilies().count { it.baseId == "vita3k" })
        assertEquals("citra", kotlinLayout)
        assertEquals("azahar", SigilSaveHandler.layoutFor("citra_mmj", "3ds"))
        assertFalse(EmulatorRegistry.isCustom("pizza_boy_gba"))
    }

    @Test
    fun `trusted definitions skip the user-tier rules but keep structural checks`() {
        val result = TrustedDefinitionStore.loadTrusted(
            """
            {
              "schemaVersion": 1,
              "emulators": [
                { "id": "Bad Id", "displayName": "Bad", "platforms": ["gba"], "packageName": "org.example.bad" },
                { "id": "trusted-ok", "displayName": "Ok", "platforms": ["xbox"], "packageName": "org.example.ok",
                  "packagePatterns": ["skyline.*"],
                  "saves": { "handler": "xbox_udata", "defaultPaths": ["/data/data/org.example.ok"] } }
              ]
            }
            """.trimIndent()
        )

        assertEquals(listOf("trusted-ok"), result.definitions.map { it.id })
        assertEquals(DefinitionErrorCode.INVALID_ID, result.errors.single().code)
    }

    @Test
    fun `a user file cannot claim an id, package or pattern the trusted tier defines`() {
        val trusted = trustedLayer(
            """
            {
              "schemaVersion": 1,
              "emulators": [
                { "id": "custom-trusted", "displayName": "Trusted", "platforms": ["gba"], "packageName": "org.example.trustedonly" }
              ],
              "families": [
                { "baseId": "trusted-fam", "displayNamePrefix": "Fam", "packagePatterns": ["org.example.trustedfam.*"], "platforms": ["gba"] }
              ]
            }
            """.trimIndent()
        )
        fun user(id: String, packageName: String, extra: String = "") = """
            { "schemaVersion": 1, "id": "$id", "displayName": "User", "platforms": ["gba"], "packageName": "$packageName"$extra }
        """.trimIndent()
        fun codeWith(layer: EmulatorDefinitionLayer?, json: String): DefinitionErrorCode? =
            EmulatorDefinitionLoader.parseFile("user.json", json, DefinitionTier.User(layer)).errors.singleOrNull()?.code

        val sameId = user("custom-trusted", "org.example.userapp")
        val samePackage = user("custom-user", "org.example.trustedonly")
        val familyMember = user("custom-user", "org.example.trustedfam.fork")
        val overlappingPattern = user("custom-user", "org.example.userapp", ", \"packagePatterns\": [\"org.example.trustedfam.*\"]")

        assertEquals(DefinitionErrorCode.RESERVED_ID, codeWith(trusted, sameId))
        assertEquals(DefinitionErrorCode.BUILTIN_PACKAGE_CONFLICT, codeWith(trusted, samePackage))
        assertEquals(DefinitionErrorCode.BUILTIN_PACKAGE_CONFLICT, codeWith(trusted, familyMember))
        assertEquals(DefinitionErrorCode.BUILTIN_PATTERN_CONFLICT, codeWith(trusted, overlappingPattern))
        listOf(sameId, samePackage, familyMember, overlappingPattern).forEach { json ->
            assertEquals(json, null, codeWith(null, json))
        }
    }

    @Test
    fun `the default user tier counts the published trusted tier as built-in`() {
        publishTrusted(
            """
            {
              "schemaVersion": 1,
              "emulators": [
                { "id": "custom-trusted", "displayName": "Trusted", "platforms": ["gba"], "packageName": "org.example.trustedonly" }
              ]
            }
            """.trimIndent()
        )

        val error = EmulatorDefinitionLoader.parseFile(
            "user.json",
            """{ "schemaVersion": 1, "id": "custom-user", "displayName": "User", "platforms": ["gba"], "packageName": "org.example.trustedonly" }"""
        ).errors.single()

        assertEquals(DefinitionErrorCode.BUILTIN_PACKAGE_CONFLICT, error.code)
        assertEquals("Trusted", error.detail)
        assertTrue(EmulatorRegistry.isBuiltinId("custom-trusted"))
        assertFalse(EmulatorRegistry.isCustom("custom-trusted"))
    }

    @Test
    fun `an emulator and a family may share an id in the trusted tier only`() {
        val bundle = """
            {
              "schemaVersion": 1,
              "emulators": [ { "id": "custom-shared", "displayName": "Shared", "platforms": ["gba"], "packageName": "org.example.shared" } ],
              "families": [ { "baseId": "custom-shared", "displayNamePrefix": "Shared", "packagePatterns": ["org.example.sharedfam.*"], "platforms": ["gba"] } ]
            }
        """.trimIndent()

        assertTrue(TrustedDefinitionStore.loadTrusted(bundle).errors.isEmpty())
        val user = EmulatorDefinitionLoader.load(listOf(DefinitionFileContent("b.json", bundle)), DefinitionTier.User(null))
        assertEquals(DefinitionErrorCode.DUPLICATE_ID, user.errors.single().code)
    }
}
