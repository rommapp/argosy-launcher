package com.nendo.argosy.data.emulator.definitions

import android.content.Intent
import com.nendo.argosy.data.emulator.LaunchMethod
import com.nendo.argosy.data.emulator.ReleaseSource
import com.nendo.argosy.data.platform.PlatformDefinitions
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

object EmulatorDefinitionLoader {

    const val SUPPORTED_SCHEMA_VERSION = 1

    private val ID_PATTERN = Regex("^[a-z0-9][a-z0-9_-]{1,49}$")
    private val PACKAGE_PATTERN = Regex("^[a-zA-Z][a-zA-Z0-9_]*(\\.[a-zA-Z][a-zA-Z0-9_]*)+$")
    private val PACKAGE_PATTERN_GLOB = Regex("^[a-zA-Z0-9_.*]+$")
    private const val ADHOC_PREFIX = "adhoc_"

    /**
     * Parses one JSON definition file in either bundle or standalone emulator shape.
     */
    fun parseFile(fileName: String, rawJson: String): ParsedDefinitionFile {
        val root = try {
            JSONObject(rawJson)
        } catch (_: JSONException) {
            return ParsedDefinitionFile(
                emulators = emptyList(),
                families = emptyList(),
                errors = listOf(DefinitionLoadError(fileName, DefinitionErrorCode.INVALID_JSON))
            )
        }

        val version = root.optInt("schemaVersion", -1)
        if (!root.has("schemaVersion") || version != SUPPORTED_SCHEMA_VERSION) {
            return ParsedDefinitionFile(
                emulators = emptyList(),
                families = emptyList(),
                errors = listOf(
                    DefinitionLoadError(
                        fileName = fileName,
                        code = DefinitionErrorCode.UNSUPPORTED_SCHEMA_VERSION,
                        detail = SUPPORTED_SCHEMA_VERSION.toString()
                    )
                )
            )
        }

        return if (root.has("emulators")) {
            parseBundle(fileName, root)
        } else {
            parseStandalone(fileName, root)
        }
    }

    /**
     * Orders parsed definitions so bundles load before standalone files while preserving
     * per-group filename order, allowing individual profiles to override packs.
     */
    fun orderDefinitions(
        files: List<Pair<String, ParsedDefinitionFile>>
    ): List<Pair<String, EmulatorDefinition>> {
        val bundles = mutableListOf<Pair<String, EmulatorDefinition>>()
        val standalone = mutableListOf<Pair<String, EmulatorDefinition>>()
        for ((fileName, parsed) in files) {
            val target = if (parsed.isBundle) bundles else standalone
            parsed.emulators.forEach { target += fileName to it }
        }
        return bundles + standalone
    }

    /**
     * Resolves user definitions against built-in ids and packages: matching id overrides,
     * conflicting packageName under a different id is rejected.
     */
    fun filterAgainstBuiltins(
        definitions: List<Pair<String, EmulatorDefinition>>,
        isBuiltinId: (String) -> Boolean,
        isBuiltinPackage: (String) -> Boolean
    ): Pair<List<EmulatorDefinition>, List<DefinitionLoadError>> {
        val accepted = LinkedHashMap<String, EmulatorDefinition>()
        val errors = mutableListOf<DefinitionLoadError>()

        for ((fileName, def) in definitions) {
            if (!isBuiltinId(def.id) && isBuiltinPackage(def.packageName)) {
                errors += DefinitionLoadError(
                    fileName = fileName,
                    code = DefinitionErrorCode.BUILTIN_PACKAGE_CONFLICT,
                    detail = def.packageName,
                    platformSlugs = def.platforms
                )
                continue
            }
            accepted[def.id] = def
        }

        return accepted.values.toList() to errors
    }

    private fun parseBundle(fileName: String, root: JSONObject): ParsedDefinitionFile {
        val emulatorsArray = root.optJSONArray("emulators")
            ?: return ParsedDefinitionFile(
                emulators = emptyList(),
                families = emptyList(),
                errors = listOf(
                    DefinitionLoadError(fileName, DefinitionErrorCode.INVALID_STRUCTURE, "emulators")
                )
            )

        val emulators = mutableListOf<EmulatorDefinition>()
        val families = mutableListOf<EmulatorFamilyDefinition>()
        val errors = mutableListOf<DefinitionLoadError>()

        for (i in 0 until emulatorsArray.length()) {
            val obj = emulatorsArray.optJSONObject(i)
            if (obj == null) {
                errors += DefinitionLoadError(fileName, DefinitionErrorCode.INVALID_STRUCTURE, "emulators[$i]")
                continue
            }
            parseEmulatorObject(fileName, obj, emulators, errors)
        }

        root.optJSONArray("families")?.let { familiesArray ->
            for (i in 0 until familiesArray.length()) {
                val obj = familiesArray.optJSONObject(i)
                if (obj == null) {
                    errors += DefinitionLoadError(fileName, DefinitionErrorCode.INVALID_STRUCTURE, "families[$i]")
                    continue
                }
                parseFamilyObject(fileName, obj, families, errors)
            }
        }

        return ParsedDefinitionFile(emulators, families, errors, isBundle = true)
    }

    private fun parseStandalone(fileName: String, root: JSONObject): ParsedDefinitionFile {
        val emulators = mutableListOf<EmulatorDefinition>()
        val errors = mutableListOf<DefinitionLoadError>()
        parseEmulatorObject(fileName, root, emulators, errors)
        return ParsedDefinitionFile(emulators, emptyList(), errors)
    }

    private fun parseEmulatorObject(
        fileName: String,
        obj: JSONObject,
        out: MutableList<EmulatorDefinition>,
        errors: MutableList<DefinitionLoadError>
    ) {
        val (platformSlugs, platformError) = parsePlatforms(obj)

        val id = obj.optStringOrNull("id")?.trim()
        if (id.isNullOrEmpty() || !ID_PATTERN.matches(id) || id.startsWith(ADHOC_PREFIX)) {
            errors += DefinitionLoadError(fileName, DefinitionErrorCode.INVALID_ID, platformSlugs = platformSlugs)
            return
        }

        val displayName = obj.optStringOrNull("displayName")?.trim()
        if (displayName.isNullOrEmpty() || displayName.length > 64) {
            errors += DefinitionLoadError(
                fileName,
                DefinitionErrorCode.INVALID_DISPLAY_NAME,
                platformSlugs = platformSlugs
            )
            return
        }

        if (platformError != null) {
            errors += DefinitionLoadError(fileName, platformError.first, platformError.second, platformSlugs)
            return
        }

        val packageName = obj.optStringOrNull("packageName")?.trim()
        if (packageName.isNullOrEmpty() || !PACKAGE_PATTERN.matches(packageName)) {
            errors += DefinitionLoadError(
                fileName,
                DefinitionErrorCode.INVALID_PACKAGE_NAME,
                platformSlugs = platformSlugs
            )
            return
        }

        val (launch, launchError) = parseLaunch(obj.optJSONObject("launch"))
        if (launchError != null) {
            errors += DefinitionLoadError(fileName, DefinitionErrorCode.INVALID_LAUNCH, launchError, platformSlugs)
            return
        }

        val (saves, savesError) = parseSaveSpec(obj.optJSONObject("saves"))
        if (savesError != null) {
            errors += DefinitionLoadError(fileName, DefinitionErrorCode.INVALID_SAVES, savesError, platformSlugs)
            return
        }

        val (platformSaves, platformSavesError) = parsePlatformSaves(obj.optJSONObject("platformSaves"))
        if (platformSavesError != null) {
            errors += DefinitionLoadError(
                fileName,
                DefinitionErrorCode.INVALID_SAVES,
                platformSavesError,
                platformSlugs
            )
            return
        }

        val (states, statesError) = parseStateSpec(obj.optJSONObject("states"))
        if (statesError != null) {
            errors += DefinitionLoadError(fileName, DefinitionErrorCode.INVALID_STATES, statesError, platformSlugs)
            return
        }

        val (releaseSource, releaseError) = parseReleaseSource(obj.optJSONObject("releaseSource"))
        if (releaseError != null) {
            errors += DefinitionLoadError(
                fileName,
                DefinitionErrorCode.INVALID_RELEASE_SOURCE,
                releaseError,
                platformSlugs
            )
            return
        }

        val packagePatterns = obj.optJSONArray("packagePatterns").toNonBlankStrings()
        if (packagePatterns.any { !PACKAGE_PATTERN_GLOB.matches(it) }) {
            errors += DefinitionLoadError(
                fileName,
                DefinitionErrorCode.INVALID_PACKAGE_NAME,
                platformSlugs = platformSlugs
            )
            return
        }

        out += EmulatorDefinition(
            id = id,
            displayName = displayName,
            platforms = platformSlugs,
            packageName = packageName,
            packagePatterns = packagePatterns,
            drawsBothScreens = obj.optBoolean("drawsBothScreens", false),
            downloadUrl = obj.optStringOrNull("downloadUrl")?.trim()?.takeIf { it.isNotEmpty() },
            releaseSource = releaseSource,
            launch = launch,
            saves = saves,
            platformSaves = platformSaves,
            states = states
        )
    }

    private fun parseFamilyObject(
        fileName: String,
        obj: JSONObject,
        out: MutableList<EmulatorFamilyDefinition>,
        errors: MutableList<DefinitionLoadError>
    ) {
        val baseId = obj.optStringOrNull("baseId")?.trim()
        val displayNamePrefix = obj.optStringOrNull("displayNamePrefix")?.trim()
        val patterns = obj.optJSONArray("packagePatterns").toNonBlankStrings()
        val (platforms, platformError) = parsePlatforms(obj)
        if (baseId.isNullOrEmpty() || !ID_PATTERN.matches(baseId)) {
            errors += DefinitionLoadError(fileName, DefinitionErrorCode.INVALID_STRUCTURE, "families.baseId", platforms)
            return
        }
        if (displayNamePrefix.isNullOrEmpty()) {
            errors += DefinitionLoadError(
                fileName,
                DefinitionErrorCode.INVALID_STRUCTURE,
                "families.displayNamePrefix",
                platforms
            )
            return
        }
        if (patterns.isEmpty() || patterns.any { !PACKAGE_PATTERN_GLOB.matches(it) }) {
            errors += DefinitionLoadError(
                fileName,
                DefinitionErrorCode.INVALID_STRUCTURE,
                "families.packagePatterns",
                platforms
            )
            return
        }
        if (platformError != null) {
            errors += DefinitionLoadError(fileName, platformError.first, platformError.second, platforms)
            return
        }
        val (launch, launchError) = parseLaunch(obj.optJSONObject("launch"))
        if (launchError != null) {
            errors += DefinitionLoadError(fileName, DefinitionErrorCode.INVALID_LAUNCH, launchError, platforms)
            return
        }
        out += EmulatorFamilyDefinition(
            baseId = baseId,
            displayNamePrefix = displayNamePrefix,
            packagePatterns = patterns,
            platforms = platforms,
            drawsBothScreens = obj.optBoolean("drawsBothScreens", false),
            downloadUrl = obj.optStringOrNull("downloadUrl")?.trim()?.takeIf { it.isNotEmpty() },
            launch = launch
        )
    }

    private fun parsePlatforms(obj: JSONObject): Pair<Set<String>, Pair<DefinitionErrorCode, String?>?> {
        val rawList = when {
            obj.has("platforms") -> obj.optJSONArray("platforms").toNonBlankStrings()
            obj.has("platform") -> listOfNotNull(obj.optStringOrNull("platform")?.trim()?.takeIf { it.isNotEmpty() })
            else -> emptyList()
        }
        if (rawList.isEmpty()) return emptySet<String>() to (DefinitionErrorCode.INVALID_PLATFORMS to null)

        val resolved = linkedSetOf<String>()
        for (raw in rawList) {
            val canonical = PlatformDefinitions.getCanonicalSlug(raw)
            if (PlatformDefinitions.getBySlug(canonical) == null) {
                return resolved to (DefinitionErrorCode.UNKNOWN_PLATFORM to raw)
            }
            resolved += canonical
        }
        return resolved to null
    }

    private fun parseLaunch(obj: JSONObject?): Pair<LaunchDefinition, String?> {
        if (obj == null) return LaunchDefinition() to null

        val typeToken = obj.optStringOrNull("type")?.trim()
        val type = if (typeToken.isNullOrEmpty()) {
            CustomLaunchType.CUSTOM
        } else {
            CustomLaunchType.fromToken(typeToken)
                ?: return LaunchDefinition() to "launch.type"
        }

        val action = obj.optStringOrNull("action")?.trim()?.takeIf { it.isNotEmpty() } ?: Intent.ACTION_VIEW
        val activity = obj.optStringOrNull("activity")?.trim()?.takeIf { it.isNotEmpty() }

        val uriTypeToken = obj.optStringOrNull("uriType")?.trim()
        val uriType = if (uriTypeToken.isNullOrEmpty()) {
            CustomUriType.FILE_PROVIDER
        } else {
            CustomUriType.fromToken(uriTypeToken)
                ?: return LaunchDefinition() to "launch.uriType"
        }

        val methodToken = obj.optStringOrNull("launchMethod")?.trim()
        val launchMethod = when {
            methodToken.isNullOrEmpty() -> LaunchMethod.INTENT
            methodToken.equals("intent", ignoreCase = true) -> LaunchMethod.INTENT
            methodToken.equals("shell", ignoreCase = true) -> LaunchMethod.SHELL
            else -> return LaunchDefinition() to "launch.launchMethod"
        }

        val scheme = obj.optStringOrNull("scheme")?.trim()?.takeIf { it.isNotEmpty() }
        val authority = obj.optStringOrNull("authority")?.trim()?.takeIf { it.isNotEmpty() }
        val pathPrefix = obj.optStringOrNull("pathPrefix")?.trim().orEmpty()
        if (type == CustomLaunchType.CUSTOM_SCHEME && (scheme == null || authority == null)) {
            return LaunchDefinition() to "launch.scheme"
        }

        val extras = mutableMapOf<String, Any>()
        obj.optJSONObject("extras")?.let { extrasObj ->
            val keys = extrasObj.keys()
            while (keys.hasNext()) {
                val key = keys.next()
                val value = extrasObj.opt(key)
                when (value) {
                    is Boolean -> extras[key] = value
                    is String -> extras[key] = value
                    else -> return LaunchDefinition() to "launch.extras.$key"
                }
            }
        }

        return LaunchDefinition(
            type = type,
            action = action,
            activity = activity,
            uriType = uriType,
            mimeType = obj.optStringOrNull("mimeType")?.trim()?.takeIf { it.isNotEmpty() },
            extraRomKey = obj.optStringOrNull("extraRomKey")?.trim()?.takeIf { it.isNotEmpty() },
            extraRomAsString = obj.optBoolean("extraRomAsString", false),
            launchMethod = launchMethod,
            extras = extras,
            scheme = scheme,
            authority = authority,
            pathPrefix = pathPrefix
        ) to null
    }

    private fun parseSaveSpec(obj: JSONObject?): Pair<SaveSpecDefinition, String?> {
        if (obj == null) return SaveSpecDefinition() to null
        val handlerToken = obj.optStringOrNull("handler")?.trim()
        val handler = if (handlerToken.isNullOrEmpty()) {
            CustomSaveHandler.NONE
        } else {
            CustomSaveHandler.fromToken(handlerToken)
                ?: return SaveSpecDefinition() to "saves.handler"
        }
        val paths = parsePaths(obj)
        val extensions = if (obj.has("extensions") && !obj.isNull("extensions")) {
            obj.optJSONArray("extensions").toNonBlankStrings().map { it.trimStart('.') }
        } else {
            null
        }
        return SaveSpecDefinition(
            handler = handler,
            defaultPaths = paths,
            extensions = extensions,
            savesBesideRom = obj.optBoolean("savesBesideRom", false)
        ) to null
    }

    private fun parsePlatformSaves(obj: JSONObject?): Pair<Map<String, SaveSpecDefinition>, String?> {
        if (obj == null) return emptyMap<String, SaveSpecDefinition>() to null
        val result = linkedMapOf<String, SaveSpecDefinition>()
        val keys = obj.keys()
        while (keys.hasNext()) {
            val rawSlug = keys.next()
            val canonical = PlatformDefinitions.getCanonicalSlug(rawSlug)
            if (PlatformDefinitions.getBySlug(canonical) == null) {
                return emptyMap<String, SaveSpecDefinition>() to "platformSaves.$rawSlug"
            }
            val specObj = obj.optJSONObject(rawSlug)
                ?: return emptyMap<String, SaveSpecDefinition>() to "platformSaves.$rawSlug"
            val (spec, err) = parseSaveSpec(specObj)
            if (err != null) return emptyMap<String, SaveSpecDefinition>() to "platformSaves.$rawSlug.$err"
            result[canonical] = spec
        }
        return result to null
    }

    private fun parseStateSpec(obj: JSONObject?): Pair<StateSpecDefinition?, String?> {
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

        if (handler == CustomStateHandler.CUSTOM) {
            if (pattern == null) return null to "states.pattern"
            if (extension == null) return null to "states.extension"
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
            maxSlots = maxSlots
        ) to null
    }

    private fun parseReleaseSource(obj: JSONObject?): Pair<ReleaseSource?, String?> {
        if (obj == null) return null to null
        val type = obj.optStringOrNull("type")?.trim()
            ?: return null to "releaseSource.type"
        return when (type.lowercase()) {
            "github" -> obj.optStringOrNull("repo")?.trim()?.takeIf { it.isNotEmpty() }
                ?.let { ReleaseSource.GitHub(it) to null }
                ?: (null to "releaseSource.repo")
            "gitea" -> {
                val baseUrl = obj.optStringOrNull("baseUrl")?.trim()?.takeIf { it.isNotEmpty() }
                val repo = obj.optStringOrNull("repo")?.trim()?.takeIf { it.isNotEmpty() }
                if (baseUrl != null && repo != null) ReleaseSource.Gitea(baseUrl, repo) to null
                else null to "releaseSource.repo"
            }
            "gitlab" -> {
                val baseUrl = obj.optStringOrNull("baseUrl")?.trim()?.takeIf { it.isNotEmpty() }
                val projectPath = obj.optStringOrNull("projectPath")?.trim()?.takeIf { it.isNotEmpty() }
                if (baseUrl != null && projectPath != null) ReleaseSource.GitLab(baseUrl, projectPath) to null
                else null to "releaseSource.projectPath"
            }
            "release_feed" -> obj.optStringOrNull("latestUrl")?.trim()?.takeIf { it.isNotEmpty() }
                ?.let { ReleaseSource.ReleaseFeed(it) to null }
                ?: (null to "releaseSource.latestUrl")
            else -> null to "releaseSource.type"
        }
    }

    private fun parsePaths(obj: JSONObject): List<String> {
        val list = obj.optJSONArray("defaultPaths").toNonBlankStrings()
        if (list.isNotEmpty()) return list
        return listOfNotNull(obj.optStringOrNull("defaultRelativePath")?.trim()?.takeIf { it.isNotEmpty() })
    }

    private fun JSONObject.optStringOrNull(name: String): String? =
        if (has(name) && !isNull(name)) optString(name) else null

    private fun JSONArray?.toNonBlankStrings(): List<String> {
        if (this == null) return emptyList()
        return buildList {
            for (i in 0 until length()) {
                val value = optString(i)?.trim()
                if (!value.isNullOrEmpty()) add(value)
            }
        }
    }
}
