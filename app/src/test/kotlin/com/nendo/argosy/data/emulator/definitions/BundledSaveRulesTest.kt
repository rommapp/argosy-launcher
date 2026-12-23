package com.nendo.argosy.data.emulator.definitions

import com.nendo.argosy.data.emulator.BananaNative
import com.nendo.argosy.data.emulator.PeanutsNative
import com.nendo.argosy.data.emulator.SaveRules
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class BundledSaveRulesTest {

    private val emulators = JSONObject(Jsonc.toJson(BundledEmulatorDefinitions.text()))
    private val saveRules = JSONObject(Jsonc.toJson(BundledEmulatorDefinitions.text(TrustedFile.SAVE_RULES)))
    private val rules: SaveRules = BundledEmulatorDefinitions.result().saveRules.rules

    private val schema: JSONObject by lazy {
        val file = listOf("../docs/save-rules.schema.json", "docs/save-rules.schema.json")
            .map(::File)
            .first { it.isFile }
        JSONObject(file.readText())
    }

    private fun JSONArray.strings(): Set<String> = (0 until length()).map { getString(it) }.toSet()

    private fun JSONArray.objects(): List<JSONObject> = (0 until length()).map { getJSONObject(it) }

    private fun schemaDef(name: String) = schema.getJSONObject("\$defs").getJSONObject(name)

    private fun schemaEnum(name: String, property: String): Set<String> =
        schemaDef(name).getJSONObject("properties").getJSONObject(property).getJSONArray("enum").strings()

    @Test
    fun `both bundled files load without an error`() {
        assertEquals(emptyList<DefinitionLoadError>(), BundledEmulatorDefinitions.result().errors)
    }

    @Test
    fun `no built-in emulator carries its save rules inline`() {
        val entries = emulators.getJSONArray("emulators").objects() + emulators.getJSONArray("families").objects()

        val inline = entries.filter { entry -> SaveRulesLoader.EMULATOR_FIELDS.any(entry::has) }

        assertEquals(emptyList<JSONObject>(), inline)
    }

    @Test
    fun `every save rule belongs to a defined emulator, RetroArch or Lime3DS`() {
        val defined = emulators.getJSONArray("emulators").objects().map { it.getString("id") }.toSet()

        val undefined = saveRules.getJSONObject("emulators").keys().asSequence().toSet() - defined

        assertEquals(setOf("retroarch", "retroarch_64", "retroarch_32", "lime3ds"), undefined)
    }

    @Test
    fun `an app older than the split refuses the emulator list that has no save paths`() {
        val file = DefinitionFileContent(TrustedFile.EMULATORS.assetName, BundledEmulatorDefinitions.text())

        listOf("3.8.0", "3.9.0", "3.10.0", "3.11.0", "3.11.9").forEach { appVersion ->
            val result = EmulatorDefinitionLoader.load(listOf(file), DefinitionTier.Trusted, appVersion)

            assertEquals(appVersion, DefinitionErrorCode.UNSUPPORTED_SCHEMA_VERSION, result.errors.single().code)
            assertTrue(appVersion, result.definitions.isEmpty())
        }
    }

    @Test
    fun `the folders limited to one app name the native build packages`() {
        assertEquals(setOf(PeanutsNative.PACKAGE, BananaNative.PACKAGE), rules.layouts["peanuts"]?.packages)
    }

    @Test
    fun `the schema lists the handlers and patterns the loader reads`() {
        assertEquals(CustomSaveHandler.entries.map { it.token }.toSet(), schemaEnum("saves", "handler"))
        assertEquals(CustomStateHandler.entries.map { it.token }.toSet(), schemaEnum("states", "handler"))
        assertEquals(CustomStatePattern.entries.map { it.token }.toSet(), schemaEnum("states", "pattern"))
    }

    @Test
    fun `the schema allows every field the bundled file uses`() {
        fun allowed(name: String) = schemaDef(name).getJSONObject("properties").keys().asSequence().toSet()
        fun JSONObject.fields() = keys().asSequence().toSet()
        fun JSONObject.children() = fields().map(::getJSONObject)
        fun check(name: String, objects: List<JSONObject>) {
            assertEquals(name, emptySet<String>(), objects.flatMap { it.fields() }.toSet() - allowed(name))
        }

        val entries = saveRules.getJSONObject("emulators").children()
        check("emulator", entries)
        check(
            "saves",
            entries.mapNotNull { it.optJSONObject("saves") } +
                entries.mapNotNull { it.optJSONObject("platformSaves") }.flatMap { it.children() }
        )
        check("states", entries.mapNotNull { it.optJSONObject("states") })
        check("layout", saveRules.getJSONObject("layouts").children())
        check("core", saveRules.getJSONObject("cores").children())
        check("platform", saveRules.getJSONObject("platforms").children())
    }
}
