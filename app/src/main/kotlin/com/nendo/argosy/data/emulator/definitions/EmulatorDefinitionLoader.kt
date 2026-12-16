package com.nendo.argosy.data.emulator.definitions

import android.content.Intent
import com.nendo.argosy.data.emulator.LaunchMethod
import com.nendo.argosy.data.emulator.ReleaseSource
import com.nendo.argosy.data.platform.PlatformDefinitions
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

/**
 * The text of one file in the custom emulator folder, or the [readError] that kept it from
 * being read.
 */
data class DefinitionFileContent(
    val fileName: String,
    val json: String?,
    val readError: DefinitionErrorCode? = null
)

object EmulatorDefinitionLoader {

    const val SUPPORTED_SCHEMA_VERSION = 1

    val ID_PATTERN = Regex("^[a-z0-9][a-z0-9_-]{1,49}$")
    val PACKAGE_PATTERN = Regex("^[a-zA-Z][a-zA-Z0-9_]*(\\.[a-zA-Z][a-zA-Z0-9_]*)+$")
    val PACKAGE_PATTERN_GLOB = Regex("^[a-zA-Z0-9_.*]+$")
    const val MAX_DISPLAY_NAME_LENGTH = 64

    /**
     * Validates every file under the user-tier rules. The first file to define an id keeps it;
     * a later definition of the same id is refused with the file that holds it.
     */
    fun load(files: List<DefinitionFileContent>): DefinitionLoadResult {
        val owners = mutableMapOf<String, String>()
        val definitions = mutableListOf<EmulatorDefinition>()
        val families = mutableListOf<EmulatorFamilyDefinition>()
        val reports = files.map { file ->
            val json = file.json ?: return@map DefinitionFileReport(
                fileName = file.fileName,
                loadedIds = emptyList(),
                errors = listOf(
                    DefinitionLoadError(file.fileName, file.readError ?: DefinitionErrorCode.UNREADABLE_FILE)
                )
            )
            val parsed = parseFile(file.fileName, json)
            val errors = parsed.errors.toMutableList()
            val loaded = mutableListOf<String>()
            fun claim(id: String, platforms: Set<String>): Boolean {
                val owner = owners[id]
                if (owner == null) {
                    owners[id] = file.fileName
                    return true
                }
                errors += DefinitionLoadError(
                    fileName = file.fileName,
                    code = DefinitionErrorCode.DUPLICATE_ID,
                    detail = id,
                    platformSlugs = platforms,
                    otherFileName = owner
                )
                return false
            }
            parsed.emulators.filter { claim(it.id, it.platforms) }.forEach {
                definitions += it
                loaded += it.id
            }
            parsed.families.filter { claim(it.baseId, it.platforms) }.forEach {
                families += it
                loaded += it.baseId
            }
            DefinitionFileReport(file.fileName, loaded, errors)
        }
        return DefinitionLoadResult(definitions, families, reports)
    }

    fun parseFile(fileName: String, rawJson: String): ParsedDefinitionFile {
        val root = try {
            JSONObject(rawJson)
        } catch (_: JSONException) {
            return failed(DefinitionLoadError(fileName, DefinitionErrorCode.INVALID_JSON))
        }

        val version = root.opt("schemaVersion")
        val isSupported = (version is Int || version is Long) &&
            (version as Number).toLong() == SUPPORTED_SCHEMA_VERSION.toLong()
        if (!isSupported) {
            return failed(
                DefinitionLoadError(
                    fileName = fileName,
                    code = DefinitionErrorCode.UNSUPPORTED_SCHEMA_VERSION,
                    detail = SUPPORTED_SCHEMA_VERSION.toString()
                )
            )
        }

        return if (root.has("emulators")) {
            parseBundle(fileName, root)
        } else {
            parseStandalone(fileName, root)
        }
    }

    private fun failed(error: DefinitionLoadError) =
        ParsedDefinitionFile(emulators = emptyList(), families = emptyList(), errors = listOf(error))

    private fun parseBundle(fileName: String, root: JSONObject): ParsedDefinitionFile {
        val emulatorsArray = root.optJSONArray("emulators")
            ?: return failed(DefinitionLoadError(fileName, DefinitionErrorCode.INVALID_STRUCTURE, "emulators"))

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

        return ParsedDefinitionFile(emulators, families, errors)
    }

    private fun parseStandalone(fileName: String, root: JSONObject): ParsedDefinitionFile {
        val emulators = mutableListOf<EmulatorDefinition>()
        val errors = mutableListOf<DefinitionLoadError>()
        parseEmulatorObject(fileName, root, emulators, errors)
        return ParsedDefinitionFile(emulators, emptyList(), errors)
    }

    private fun idError(id: String?, field: String): Pair<DefinitionErrorCode, String>? = when {
        id.isNullOrEmpty() || !ID_PATTERN.matches(id) -> DefinitionErrorCode.INVALID_ID to field
        UserTierRules.isReservedId(id) -> DefinitionErrorCode.RESERVED_ID to id
        !id.startsWith(UserTierRules.ID_PREFIX) -> DefinitionErrorCode.INVALID_ID to field
        else -> null
    }

    private fun patternError(patterns: List<String>, field: String): Pair<DefinitionErrorCode, String>? {
        patterns.forEach { pattern ->
            if (!PACKAGE_PATTERN_GLOB.matches(pattern) || !UserTierRules.hasLiteralPrefix(pattern)) {
                return DefinitionErrorCode.INVALID_PACKAGE_PATTERN to "$field: $pattern"
            }
            UserTierRules.builtinPatternOwnerOf(pattern)?.let { owner ->
                return DefinitionErrorCode.BUILTIN_PATTERN_CONFLICT to owner
            }
        }
        return null
    }

    private fun parseEmulatorObject(
        fileName: String,
        obj: JSONObject,
        out: MutableList<EmulatorDefinition>,
        errors: MutableList<DefinitionLoadError>
    ) {
        val (platformSlugs, platformError) = parsePlatforms(obj)
        fun refuse(code: DefinitionErrorCode, detail: String? = null) {
            errors += DefinitionLoadError(fileName, code, detail, platformSlugs)
        }

        val id = obj.optStringOrNull("id")?.trim()
        idError(id, "id")?.let { (code, detail) -> return refuse(code, detail) }
        val definitionId = id.orEmpty()

        val displayName = obj.optStringOrNull("displayName")?.trim()
        if (displayName.isNullOrEmpty() || displayName.length > MAX_DISPLAY_NAME_LENGTH) {
            return refuse(DefinitionErrorCode.INVALID_DISPLAY_NAME, "displayName")
        }

        if (platformError != null) return refuse(platformError.first, platformError.second)

        val packageName = obj.optStringOrNull("packageName")?.trim()
        if (packageName.isNullOrEmpty() || !PACKAGE_PATTERN.matches(packageName)) {
            return refuse(DefinitionErrorCode.INVALID_PACKAGE_NAME, "packageName")
        }
        UserTierRules.builtinOwnerOf(packageName)?.let { owner ->
            return refuse(DefinitionErrorCode.BUILTIN_PACKAGE_CONFLICT, owner)
        }

        val packagePatterns = obj.optJSONArray("packagePatterns").toNonBlankStrings()
        patternError(packagePatterns, "packagePatterns")?.let { (code, detail) -> return refuse(code, detail) }

        val (launch, launchError) = parseLaunch(obj.optJSONObject("launch"))
        if (launchError != null) return refuse(DefinitionErrorCode.INVALID_LAUNCH, launchError)

        val (saves, savesError) = parseSaveSpec(obj.optJSONObject("saves"), "saves")
        if (savesError != null) return refuse(DefinitionErrorCode.INVALID_SAVES, savesError)

        val (platformSaves, platformSavesError) = parsePlatformSaves(obj.optJSONObject("platformSaves"))
        if (platformSavesError != null) return refuse(DefinitionErrorCode.INVALID_SAVES, platformSavesError)

        saveRuleError(saves, platformSaves, platformSlugs, packageName)?.let { (code, detail) ->
            return refuse(code, detail)
        }

        val (states, statesError) = parseStateSpec(obj.optJSONObject("states"))
        if (statesError != null) return refuse(DefinitionErrorCode.INVALID_STATES, statesError)
        states?.defaultPaths?.firstOrNull { !UserTierRules.isAllowedPath(it, packageName) }?.let { path ->
            return refuse(DefinitionErrorCode.INVALID_PATH, "states.defaultPaths: $path")
        }

        val (releaseSource, releaseError) = parseReleaseSource(obj.optJSONObject("releaseSource"))
        if (releaseError != null) return refuse(DefinitionErrorCode.INVALID_RELEASE_SOURCE, releaseError)

        out += EmulatorDefinition(
            id = definitionId,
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

    private fun saveRuleError(
        saves: SaveSpecDefinition,
        platformSaves: Map<String, SaveSpecDefinition>,
        platforms: Set<String>,
        packageName: String
    ): Pair<DefinitionErrorCode, String>? {
        val basePlatforms = platforms - platformSaves.keys
        val specs = buildList {
            if (basePlatforms.isNotEmpty()) add(Triple("saves", saves, basePlatforms))
            platformSaves.forEach { (slug, spec) -> add(Triple("platformSaves.$slug", spec, setOf(slug))) }
        }
        specs.forEach { (field, spec, specPlatforms) ->
            if (spec.handler.requiresBuiltin) {
                return DefinitionErrorCode.HANDLER_NEEDS_BUILTIN to "$field.handler: ${spec.handler.token}"
            }
            specPlatforms.firstOrNull { !spec.handler.isValidFor(it) }?.let { platform ->
                return DefinitionErrorCode.INVALID_SAVES to "$field.handler: ${spec.handler.token} ($platform)"
            }
            spec.defaultPaths.firstOrNull { !UserTierRules.isAllowedPath(it, packageName) }?.let { path ->
                return DefinitionErrorCode.INVALID_PATH to "$field.defaultPaths: $path"
            }
        }
        return null
    }

    private fun parseFamilyObject(
        fileName: String,
        obj: JSONObject,
        out: MutableList<EmulatorFamilyDefinition>,
        errors: MutableList<DefinitionLoadError>
    ) {
        val (platforms, platformError) = parsePlatforms(obj)
        fun refuse(code: DefinitionErrorCode, detail: String? = null) {
            errors += DefinitionLoadError(fileName, code, detail, platforms)
        }

        val baseId = obj.optStringOrNull("baseId")?.trim()
        idError(baseId, "families.baseId")?.let { (code, detail) -> return refuse(code, detail) }
        val displayNamePrefix = obj.optStringOrNull("displayNamePrefix")?.trim()
        if (displayNamePrefix.isNullOrEmpty()) {
            return refuse(DefinitionErrorCode.INVALID_STRUCTURE, "families.displayNamePrefix")
        }
        val patterns = obj.optJSONArray("packagePatterns").toNonBlankStrings()
        if (patterns.isEmpty()) {
            return refuse(DefinitionErrorCode.INVALID_STRUCTURE, "families.packagePatterns")
        }
        patternError(patterns, "families.packagePatterns")?.let { (code, detail) -> return refuse(code, detail) }
        if (platformError != null) return refuse(platformError.first, platformError.second)
        val (launch, launchError) = parseLaunch(obj.optJSONObject("launch"))
        if (launchError != null) return refuse(DefinitionErrorCode.INVALID_LAUNCH, launchError)
        out += EmulatorFamilyDefinition(
            baseId = baseId.orEmpty(),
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
        if (rawList.isEmpty()) return emptySet<String>() to (DefinitionErrorCode.INVALID_PLATFORMS to "platforms")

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
            methodToken.equals(LAUNCH_METHOD_INTENT, ignoreCase = true) -> LaunchMethod.INTENT
            methodToken.equals(LAUNCH_METHOD_SHELL, ignoreCase = true) -> LaunchMethod.SHELL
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
                when (val value = extrasObj.opt(key)) {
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

    private fun parseSaveSpec(obj: JSONObject?, field: String): Pair<SaveSpecDefinition, String?> {
        if (obj == null) return SaveSpecDefinition() to null
        val handlerToken = obj.optStringOrNull("handler")?.trim()
        val handler = if (handlerToken.isNullOrEmpty()) {
            CustomSaveHandler.NONE
        } else {
            CustomSaveHandler.fromToken(handlerToken)
                ?: return SaveSpecDefinition() to "$field.handler"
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
            val (spec, err) = parseSaveSpec(specObj, "platformSaves.$rawSlug")
            if (err != null) return emptyMap<String, SaveSpecDefinition>() to err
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
            RELEASE_GITHUB -> obj.optStringOrNull("repo")?.trim()?.takeIf { it.isNotEmpty() }
                ?.let { ReleaseSource.GitHub(it) to null }
                ?: (null to "releaseSource.repo")
            RELEASE_GITEA -> {
                val baseUrl = obj.optStringOrNull("baseUrl")?.trim()?.takeIf { it.isNotEmpty() }
                val repo = obj.optStringOrNull("repo")?.trim()?.takeIf { it.isNotEmpty() }
                if (baseUrl != null && repo != null) ReleaseSource.Gitea(baseUrl, repo) to null
                else null to "releaseSource.repo"
            }
            RELEASE_GITLAB -> {
                val baseUrl = obj.optStringOrNull("baseUrl")?.trim()?.takeIf { it.isNotEmpty() }
                val projectPath = obj.optStringOrNull("projectPath")?.trim()?.takeIf { it.isNotEmpty() }
                if (baseUrl != null && projectPath != null) ReleaseSource.GitLab(baseUrl, projectPath) to null
                else null to "releaseSource.projectPath"
            }
            RELEASE_FEED -> obj.optStringOrNull("latestUrl")?.trim()?.takeIf { it.isNotEmpty() }
                ?.let { ReleaseSource.ReleaseFeed(it) to null }
                ?: (null to "releaseSource.latestUrl")
            else -> null to "releaseSource.type"
        }
    }

    const val LAUNCH_METHOD_INTENT = "intent"
    const val LAUNCH_METHOD_SHELL = "shell"
    const val RELEASE_GITHUB = "github"
    const val RELEASE_GITEA = "gitea"
    const val RELEASE_GITLAB = "gitlab"
    const val RELEASE_FEED = "release_feed"
    val LAUNCH_METHODS = listOf(LAUNCH_METHOD_INTENT, LAUNCH_METHOD_SHELL)
    val RELEASE_SOURCE_TYPES = listOf(RELEASE_GITHUB, RELEASE_GITEA, RELEASE_GITLAB, RELEASE_FEED)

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
