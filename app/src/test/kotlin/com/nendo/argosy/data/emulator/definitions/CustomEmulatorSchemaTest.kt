package com.nendo.argosy.data.emulator.definitions

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class CustomEmulatorSchemaTest {

    private val schema: JSONObject by lazy {
        val file = listOf("../docs/custom-emulator.schema.json", "docs/custom-emulator.schema.json")
            .map(::File)
            .firstOrNull { it.isFile }
            ?: error("docs/custom-emulator.schema.json not found from ${File(".").absolutePath}")
        JSONObject(file.readText())
    }

    private fun def(name: String): JSONObject = schema.getJSONObject("\$defs").getJSONObject(name)

    private fun JSONObject.property(path: String): JSONObject =
        path.split('.').fold(this) { obj, key -> obj.getJSONObject("properties").getJSONObject(key) }

    private fun JSONArray.strings(): Set<String> = (0 until length()).map { getString(it) }.toSet()

    private fun enumOf(defName: String, path: String): Set<String> =
        def(defName).property(path).getJSONArray("enum").strings()

    @Test
    fun `launch enums match the loader tokens`() {
        assertEquals(CustomLaunchType.entries.map { it.token }.toSet(), enumOf("launch", "type"))
        assertEquals(CustomUriType.entries.map { it.token }.toSet(), enumOf("launch", "uriType"))
        assertEquals(EmulatorDefinitionLoader.LAUNCH_METHODS.toSet(), enumOf("launch", "launchMethod"))
    }

    @Test
    fun `save handler enum lists exactly the handlers user files may use`() {
        assertEquals(
            CustomSaveHandler.entries.filterNot { it.requiresBuiltin }.map { it.token }.toSet(),
            enumOf("saves", "handler")
        )
    }

    @Test
    fun `state enums match the loader tokens`() {
        assertEquals(CustomStateHandler.entries.map { it.token }.toSet(), enumOf("states", "handler"))
        assertEquals(CustomStatePattern.entries.map { it.token }.toSet(), enumOf("states", "pattern"))
    }

    @Test
    fun `release source types match the loader`() {
        assertEquals(EmulatorDefinitionLoader.RELEASE_SOURCE_TYPES.toSet(), enumOf("releaseSource", "type"))
        assertEquals(setOf("type"), def("releaseSource").getJSONArray("required").strings())
    }

    @Test
    fun `required fields and limits match the loader`() {
        assertEquals(
            setOf("id", "displayName", "packageName"),
            def("emulatorRequired").getJSONArray("required").strings()
        )
        assertEquals(
            setOf("baseId", "displayNamePrefix", "packagePatterns"),
            def("familyRequired").getJSONArray("required").strings()
        )
        assertEquals(setOf("schemaVersion", "emulators"), def("bundleFile").getJSONArray("required").strings())
        assertEquals(setOf("schemaVersion"), def("standaloneFile").getJSONArray("required").strings())
        assertEquals(
            EmulatorDefinitionLoader.MAX_DISPLAY_NAME_LENGTH,
            def("emulatorFields").property("displayName").getInt("maxLength")
        )
    }

    @Test
    fun `schemaVersion accepts the legacy integer and release versions the loader accepts`() {
        val branches = def("schemaVersion").getJSONArray("oneOf")
        val branchList = (0 until branches.length()).map { branches.getJSONObject(it) }
        val legacy = branchList.single { it.getString("type") == "integer" }
        assertEquals(EmulatorDefinitionLoader.LEGACY_SCHEMA_VERSION, legacy.getInt("const"))

        val release = Regex(branchList.single { it.getString("type") == "string" }.getString("pattern"))
        listOf("3.8.0", "3.8.0-beta.2").forEach { version ->
            assertTrue(version, release.containsMatchIn(version))
            assertTrue(version, EmulatorDefinitionLoader.isSupportedSchemaVersion(version, null))
        }
        assertFalse(release.containsMatchIn("1"))
        assertFalse(EmulatorDefinitionLoader.isSupportedSchemaVersion("1", null))
    }

    @Test
    fun `bios and preferredFor carry the loader rules`() {
        assertEquals(setOf("defaultPaths"), def("bios").getJSONArray("required").strings())
        assertEquals(1, def("bios").property("defaultPaths").getInt("minItems"))
        assertEquals(0, def("emulatorFields").property("preferredFor").getInt("maxItems"))
    }

    @Test
    fun `id pattern carries the user-tier prefix`() {
        val pattern = def("id").getString("pattern")
        assertTrue(pattern, pattern.startsWith("^${UserTierRules.ID_PREFIX}"))
        assertEquals(50, def("id").getInt("maxLength"))
        assertEquals(EmulatorDefinitionLoader.PACKAGE_PATTERN.pattern, def("packageName").getString("pattern"))
    }

    @Test
    fun `path pattern names every root the loader allows`() {
        val pattern = def("path").getString("pattern")
        UserTierRules.PATH_ROOTS.forEach { root ->
            val escaped = root.replace("{", "\\{").replace("}", "\\}")
            assertTrue("$root missing from $pattern", escaped in pattern)
        }
    }
}
