package com.nendo.argosy.data.emulator.definitions

import com.nendo.argosy.data.platform.PlatformDefinitions
import org.json.JSONArray
import org.json.JSONObject

internal object SaveSpecParser {

    fun parseSaves(obj: JSONObject?, field: String): Pair<SaveSpecDefinition, String?> {
        if (obj == null) return SaveSpecDefinition() to null
        val handlerToken = obj.optStringOrNull("handler")?.trim()
        val handler = if (handlerToken.isNullOrEmpty()) {
            CustomSaveHandler.NONE
        } else {
            CustomSaveHandler.fromToken(handlerToken)
                ?: return SaveSpecDefinition() to "$field.handler"
        }
        val extensions = if (obj.has("extensions") && !obj.isNull("extensions")) {
            obj.optJSONArray("extensions").toNonBlankStrings().map { it.trimStart('.') }
        } else {
            null
        }
        return SaveSpecDefinition(
            handler = handler,
            defaultPaths = parsePaths(obj),
            extensions = extensions,
            savesBesideRom = obj.optBoolean("savesBesideRom", false),
            sync = obj.optBoolean("sync", true),
            requiresRoot = obj.optBoolean("requiresRoot", false),
            layout = obj.optStringOrNull("layout")?.trim()?.takeIf { it.isNotEmpty() },
            settingsKey = obj.optStringOrNull("settingsKey")?.trim()?.takeIf { it.isNotEmpty() },
            sharedMemoryCard = obj.optBoolean("sharedMemoryCard", false),
            coreSubpath = obj.optStringOrNull("coreSubpath")?.trim()?.takeIf { it.isNotEmpty() }
        ) to null
    }

    fun parsePlatformSaves(obj: JSONObject?): Pair<Map<String, SaveSpecDefinition>, String?> {
        val (bySlug, error) = parsePlatformSavesAsWritten(obj)
        return bySlug.mapKeys { (slug, _) -> PlatformDefinitions.getCanonicalSlug(slug) } to error
    }

    fun parsePlatformSavesAsWritten(obj: JSONObject?): Pair<Map<String, SaveSpecDefinition>, String?> {
        if (obj == null) return emptyMap<String, SaveSpecDefinition>() to null
        val result = linkedMapOf<String, SaveSpecDefinition>()
        for (slug in obj.keys()) {
            val field = "platformSaves.$slug"
            val known = PlatformDefinitions.getBySlug(PlatformDefinitions.getCanonicalSlug(slug)) != null
            val specObj = obj.optJSONObject(slug)
            if (!known || specObj == null) return emptyMap<String, SaveSpecDefinition>() to field
            val (spec, error) = parseSaves(specObj, field)
            if (error != null) return emptyMap<String, SaveSpecDefinition>() to error
            result[slug] = spec
        }
        return result to null
    }

    fun parseStates(obj: JSONObject?): Pair<StateSpecDefinition?, String?> {
        if (obj == null) return null to null
        val handlerToken = obj.optStringOrNull("handler")?.trim()
        val handler = if (handlerToken.isNullOrEmpty()) {
            CustomStateHandler.NONE
        } else {
            CustomStateHandler.fromToken(handlerToken)
                ?: return null to "states.handler"
        }
        if (handler == CustomStateHandler.NONE) return null to null

        val patternToken = obj.optStringOrNull("pattern")?.trim()
        val pattern = if (patternToken.isNullOrEmpty()) {
            null
        } else {
            CustomStatePattern.fromToken(patternToken)
                ?: return null to "states.pattern"
        }
        val extension = obj.optStringOrNull("extension")?.trim()?.trimStart('.')?.takeIf { it.isNotEmpty() }
        val separator = obj.optStringOrNull("separator")?.takeIf { it.isNotEmpty() }
        val autoSlotSuffix = obj.optStringOrNull("autoSlotSuffix")?.trim()?.takeIf { it.isNotEmpty() }
        val maxSlots = if (obj.has("maxSlots") && !obj.isNull("maxSlots")) {
            val raw = obj.opt("maxSlots")
            if (raw !is Number) return null to "states.maxSlots"
            raw.toInt()
        } else {
            null
        }
        if (maxSlots != null && maxSlots < -1) {
            return null to "states.maxSlots"
        }

        val sync = obj.optBoolean("sync", true)
        if (handler == CustomStateHandler.CUSTOM) {
            if (pattern == null) return null to "states.pattern"
            if (extension == null && sync) return null to "states.extension"
            if (pattern != CustomStatePattern.SUFFIX_NUMBER && separator == null) {
                return null to "states.separator"
            }
        }

        return StateSpecDefinition(
            handler = handler,
            pattern = pattern,
            extension = extension,
            separator = separator,
            autoSlotSuffix = autoSlotSuffix,
            defaultPaths = parsePaths(obj),
            maxSlots = maxSlots,
            sync = sync
        ) to null
    }

    private fun parsePaths(obj: JSONObject): List<String> {
        val list = obj.optJSONArray("defaultPaths").toNonBlankStrings()
        if (list.isNotEmpty()) return list
        return listOfNotNull(obj.optStringOrNull("defaultRelativePath")?.trim()?.takeIf { it.isNotEmpty() })
    }
}

internal fun JSONObject.optStringOrNull(name: String): String? =
    if (has(name) && !isNull(name)) optString(name) else null

internal fun JSONArray?.toNonBlankStrings(): List<String> {
    if (this == null) return emptyList()
    return buildList {
        for (i in 0 until length()) {
            val value = optString(i)?.trim()
            if (!value.isNullOrEmpty()) add(value)
        }
    }
}
