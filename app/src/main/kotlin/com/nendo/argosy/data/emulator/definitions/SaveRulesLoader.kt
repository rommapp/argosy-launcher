package com.nendo.argosy.data.emulator.definitions

import com.nendo.argosy.data.emulator.SaveCoreRule
import com.nendo.argosy.data.emulator.SaveLayoutRule
import com.nendo.argosy.data.emulator.SavePathConfig
import com.nendo.argosy.data.emulator.SavePlatformRule
import com.nendo.argosy.data.emulator.SaveRules
import com.nendo.argosy.data.emulator.StatePathConfig
import com.nendo.argosy.data.platform.PlatformDefinitions
import org.json.JSONObject

/**
 * A parsed save rules file. [emulators] holds each entry of its `emulators` section as written,
 * by emulator id.
 */
class ParsedSaveRules(
    val rules: SaveRules = SaveRules.EMPTY,
    val emulators: Map<String, JSONObject> = emptyMap(),
    val errors: List<DefinitionLoadError> = emptyList()
) {
    companion object {
        val EMPTY = ParsedSaveRules()
    }
}

/**
 * What the save rules file adds beside the emulator definitions: the save and state configs of
 * the ids no definition has, such as RetroArch, with their Sigil layouts keyed by canonical
 * platform slug and config key.
 */
data class LoadedSaveRules(
    val rules: SaveRules = SaveRules.EMPTY,
    val saveConfigs: Map<String, SavePathConfig> = emptyMap(),
    val stateConfigs: Map<String, StatePathConfig> = emptyMap(),
    val sigilLayouts: Map<Pair<String, String>, String> = emptyMap()
) {
    companion object {
        val EMPTY = LoadedSaveRules()
    }
}

object SaveRulesLoader {

    private const val CORE_TOKEN = "{core}"

    /**
     * The save fields an entry gives an emulator, in place of any the definition file has.
     */
    val EMULATOR_FIELDS = listOf("saves", "platformSaves", "states")

    /**
     * Reads [root], the whole file. A null [appVersion] accepts any `schemaVersion`.
     */
    fun parse(fileName: String, root: JSONObject, appVersion: String?): ParsedSaveRules {
        if (!EmulatorDefinitionLoader.isSupportedSchemaVersion(root.opt("schemaVersion"), appVersion)) {
            val error = DefinitionLoadError(fileName, DefinitionErrorCode.UNSUPPORTED_SCHEMA_VERSION, appVersion)
            return ParsedSaveRules(errors = listOf(error))
        }
        val errors = mutableListOf<DefinitionLoadError>()
        fun <T> section(name: String, read: (String, JSONObject) -> T?): Map<String, T> {
            val section = root.optJSONObject(name)
            if (section == null) {
                errors += DefinitionLoadError(fileName, DefinitionErrorCode.INVALID_STRUCTURE, name)
                return emptyMap()
            }
            val out = linkedMapOf<String, T>()
            for (key in section.keys()) {
                val entry = section.optJSONObject(key)?.let { read(key, it) }
                if (entry == null) {
                    errors += DefinitionLoadError(fileName, DefinitionErrorCode.INVALID_STRUCTURE, "$name.$key")
                } else {
                    out[key] = entry
                }
            }
            return out
        }

        val emulators = section("emulators") { _, entry -> entry }
        val rules = SaveRules(
            layouts = section("layouts") { _, entry -> layoutRule(entry) },
            cores = section("cores") { _, entry -> coreRule(entry) },
            platforms = section("platforms", ::platformRule)
        )
        return ParsedSaveRules(rules, emulators, errors)
    }

    private fun layoutRule(entry: JSONObject) = SaveLayoutRule(
        folders = entry.optJSONArray("folders").toNonBlankStrings(),
        packages = entry.optJSONArray("packages").toNonBlankStrings().toSet(),
        coreFolder = entry.optStringOrNull("coreFolder")
    )

    private fun coreRule(entry: JSONObject) = SaveCoreRule(
        folder = entry.optStringOrNull("folder"),
        layout = entry.optStringOrNull("layout"),
        sync = entry.optBoolean("sync", true)
    )

    private fun platformRule(slug: String, entry: JSONObject): SavePlatformRule? {
        val canonical = PlatformDefinitions.getCanonicalSlug(slug) == slug && PlatformDefinitions.getBySlug(slug) != null
        if (!canonical) return null
        return SavePlatformRule(
            cores = entry.optJSONArray("cores").toNonBlankStrings().toSet(),
            builtinCores = entry.optJSONArray("builtinCores").toNonBlankStrings().toSet()
        )
    }

    /**
     * [obj], an emulator entry of a definition file, with the save fields [rules] has for its id.
     */
    fun withSaveFields(obj: JSONObject, rules: ParsedSaveRules): JSONObject {
        val entry = obj.optStringOrNull("id")?.trim()?.let(rules.emulators::get) ?: return obj
        return JSONObject().apply {
            obj.keys().forEach { key -> put(key, obj.get(key)) }
            EMULATOR_FIELDS.forEach { field -> entry.opt(field)?.let { put(field, it) } }
        }
    }

    /**
     * Builds the configs of every entry in [parsed] whose id is not in [definedIds], and the error
     * of each entry that has a field it cannot read.
     */
    fun standalone(
        fileName: String,
        parsed: ParsedSaveRules,
        definedIds: Set<String>
    ): Pair<LoadedSaveRules, List<DefinitionLoadError>> {
        val saveConfigs = linkedMapOf<String, SavePathConfig>()
        val stateConfigs = linkedMapOf<String, StatePathConfig>()
        val layouts = linkedMapOf<Pair<String, String>, String>()
        val errors = mutableListOf<DefinitionLoadError>()
        for ((id, entry) in parsed.emulators) {
            if (id in definedIds) continue
            val (saves, savesError) = SaveSpecParser.parseSaves(entry.optJSONObject("saves"), "saves")
            val (platformSaves, platformError) =
                SaveSpecParser.parsePlatformSavesAsWritten(entry.optJSONObject("platformSaves"))
            val (states, statesError) = SaveSpecParser.parseStates(entry.optJSONObject("states"))
            val refused = listOfNotNull(
                (savesError ?: platformError)?.let { DefinitionErrorCode.INVALID_SAVES to it },
                statesError?.let { DefinitionErrorCode.INVALID_STATES to it }
            )
            if (refused.isNotEmpty()) {
                errors += refused.map { (code, field) -> DefinitionLoadError(fileName, code, "emulators.$id.$field") }
                continue
            }
            saves.toSavePathConfig(id)?.let { saveConfigs[id] = it.withCoreFolder() }
            saves.layout?.let { layout ->
                entry.optJSONArray("platforms").toNonBlankStrings().forEach { slug ->
                    layouts[PlatformDefinitions.getCanonicalSlug(slug) to id] = layout
                }
            }
            platformSaves.forEach { (slug, spec) ->
                val key = "${id}_$slug"
                spec.toSavePathConfig(key)?.let { saveConfigs[key] = it.withCoreFolder() }
            }
            states?.toStatePathConfig(id)?.let { config ->
                stateConfigs[id] = config.copy(usesCore = config.defaultPaths.any { CORE_TOKEN in it })
            }
        }
        return LoadedSaveRules(parsed.rules, saveConfigs, stateConfigs, layouts) to errors
    }

    private fun SavePathConfig.withCoreFolder(): SavePathConfig =
        copy(usesCore = defaultPaths.any { CORE_TOKEN in it })
}
