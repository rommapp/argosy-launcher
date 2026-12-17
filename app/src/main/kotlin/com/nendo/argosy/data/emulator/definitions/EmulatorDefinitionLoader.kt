package com.nendo.argosy.data.emulator.definitions

import android.content.Intent
import com.nendo.argosy.BuildConfig
import com.nendo.argosy.data.emulator.CustomEmulatorOverlays
import com.nendo.argosy.data.emulator.EmulatorDefinitionLayer
import com.nendo.argosy.data.emulator.LaunchMethod
import com.nendo.argosy.data.emulator.ReleaseSource
import com.nendo.argosy.data.emulator.RomBindingFormat
import com.nendo.argosy.data.platform.PlatformDefinitions
import com.nendo.argosy.data.remote.github.VersionInfo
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

/**
 * The rules a definition file loads under. [Trusted] definitions may claim built-in ids,
 * packages and patterns, any save path and any save handler, and an emulator and a family may
 * share an id; every structural check still applies. [User] definitions only add, under
 * [UserTierRules], with [User.trusted] counted as built-in.
 */
sealed interface DefinitionTier {
    data object Trusted : DefinitionTier

    data class User(val trusted: EmulatorDefinitionLayer? = CustomEmulatorOverlays.trusted) : DefinitionTier
}

object EmulatorDefinitionLoader {

    const val LEGACY_SCHEMA_VERSION = 1
    const val LEGACY_SCHEMA_RELEASE = "3.7.0"

    val ID_PATTERN = Regex("^[a-z0-9][a-z0-9_-]{1,49}$")
    val PACKAGE_PATTERN = Regex("^[a-zA-Z][a-zA-Z0-9_]*(\\.[a-zA-Z][a-zA-Z0-9_]*)+$")
    val PACKAGE_PATTERN_GLOB = Regex("^[a-zA-Z0-9_.*]+$")
    const val MAX_DISPLAY_NAME_LENGTH = 64

    private val JSON_ERROR_OFFSET = Regex("""at (?:character )?(\d+)""")

    /**
     * Validates every file under [tier]'s rules. The first file to define an id keeps it; a later
     * definition of the same id is refused with the file that holds it. A file whose
     * `schemaVersion` names a release newer than [appVersion] is refused; a null [appVersion]
     * accepts any release, for the asset bundled with this build.
     */
    fun load(
        files: List<DefinitionFileContent>,
        tier: DefinitionTier = DefinitionTier.User(),
        appVersion: String? = BuildConfig.VERSION_NAME
    ): DefinitionLoadResult {
        val owners = mutableMapOf<String, String>()
        val familyOwners = if (tier is DefinitionTier.Trusted) mutableMapOf<String, String>() else owners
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
            val parsed = parseFile(file.fileName, json, tier, appVersion)
            val errors = parsed.errors.toMutableList()
            val loaded = mutableListOf<String>()
            fun claim(id: String, platforms: Set<String>, claimed: MutableMap<String, String>): Boolean {
                val owner = claimed[id]
                if (owner == null) {
                    claimed[id] = file.fileName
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
            parsed.emulators.filter { claim(it.id, it.platforms, owners) }.forEach {
                definitions += it
                loaded += it.id
            }
            parsed.families.filter { claim(it.baseId, it.platforms, familyOwners) }.forEach {
                families += it
                loaded += it.baseId
            }
            DefinitionFileReport(file.fileName, loaded, errors)
        }
        return DefinitionLoadResult(definitions, families, reports)
    }

    /**
     * Parses one JSON or JSONC file. An [DefinitionErrorCode.INVALID_JSON] error carries the
     * `line:column` of the syntax error as its detail when the parser reports one.
     */
    fun parseFile(
        fileName: String,
        rawJson: String,
        tier: DefinitionTier = DefinitionTier.User(),
        appVersion: String? = BuildConfig.VERSION_NAME
    ): ParsedDefinitionFile {
        val json = Jsonc.toJson(rawJson)
        val root = try {
            JSONObject(json)
        } catch (e: JSONException) {
            val position = e.message?.let { JSON_ERROR_OFFSET.find(it) }?.groupValues?.get(1)?.toIntOrNull()
                ?.let { Jsonc.position(json, it) }
            return failed(DefinitionLoadError(fileName, DefinitionErrorCode.INVALID_JSON, position))
        }
        return parseRoot(fileName, root, tier, appVersion)
    }

    /**
     * Whether a file declaring [version] loads on [appVersion]: the legacy integer
     * [LEGACY_SCHEMA_VERSION], or a release version no newer than [appVersion]. A null
     * [appVersion] accepts any release version.
     */
    fun isSupportedSchemaVersion(version: Any?, appVersion: String?): Boolean {
        if (version is Int || version is Long) return (version as Number).toLong() == LEGACY_SCHEMA_VERSION.toLong()
        val declared = (version as? String)?.let(VersionInfo::parse) ?: return false
        if (appVersion == null) return true
        val running = VersionInfo.parse(appVersion) ?: return false
        return declared <= running
    }

    /**
     * The release [rawJson]'s `schemaVersion` names, the legacy integer counting as
     * [LEGACY_SCHEMA_RELEASE]; null when the file or its version cannot be read.
     */
    fun declaredRelease(rawJson: String): VersionInfo? {
        val version = runCatching { JSONObject(Jsonc.toJson(rawJson)).opt("schemaVersion") }.getOrNull()
        return when {
            (version is Int || version is Long) && (version as Number).toLong() == LEGACY_SCHEMA_VERSION.toLong() ->
                VersionInfo.parse(LEGACY_SCHEMA_RELEASE)
            version is String -> VersionInfo.parse(version)
            else -> null
        }
    }

    private fun parseRoot(
        fileName: String,
        root: JSONObject,
        tier: DefinitionTier,
        appVersion: String?
    ): ParsedDefinitionFile {
        if (!isSupportedSchemaVersion(root.opt("schemaVersion"), appVersion)) {
            return failed(
                DefinitionLoadError(
                    fileName = fileName,
                    code = DefinitionErrorCode.UNSUPPORTED_SCHEMA_VERSION,
                    detail = appVersion ?: LEGACY_SCHEMA_VERSION.toString()
                )
            )
        }

        return if (root.has("emulators")) {
            parseBundle(fileName, root, tier)
        } else {
            parseStandalone(fileName, root, tier)
        }
    }

    private fun failed(error: DefinitionLoadError) =
        ParsedDefinitionFile(emulators = emptyList(), families = emptyList(), errors = listOf(error))

    private fun parseBundle(fileName: String, root: JSONObject, tier: DefinitionTier): ParsedDefinitionFile {
        val emulatorsArray = root.optJSONArray("emulators")
            ?: return failed(DefinitionLoadError(fileName, DefinitionErrorCode.INVALID_STRUCTURE, "emulators"))

        val emulators = mutableListOf<EmulatorDefinition>()
        val families = mutableListOf<EmulatorFamilyDefinition>()
        val errors = mutableListOf<DefinitionLoadError>()

        val (templates, templateError) = parseTemplates(root.opt("templates"), tier)
        if (templateError != null) {
            return failed(DefinitionLoadError(fileName, DefinitionErrorCode.INVALID_TEMPLATE, templateError))
        }

        val emulatorsById = (0 until emulatorsArray.length())
            .mapNotNull { emulatorsArray.optJSONObject(it) }
            .mapNotNull { obj -> obj.optStringOrNull("id")?.trim()?.let { it to obj } }
            .toMap()
        val bases = BaseResolver(templates, emulatorsById)

        for (i in 0 until emulatorsArray.length()) {
            val obj = emulatorsArray.optJSONObject(i)
            if (obj == null) {
                errors += DefinitionLoadError(fileName, DefinitionErrorCode.INVALID_STRUCTURE, "emulators[$i]")
                continue
            }
            val applied = bases.apply(obj)
            if (applied == null) {
                errors += DefinitionLoadError(fileName, DefinitionErrorCode.INVALID_TEMPLATE, "emulators[$i].extends")
                continue
            }
            parseEmulatorObject(fileName, applied.obj, tier, emulators, errors, applied.saveKey, applied.rootId)
        }

        root.optJSONArray("families")?.let { familiesArray ->
            for (i in 0 until familiesArray.length()) {
                val obj = familiesArray.optJSONObject(i)
                if (obj == null) {
                    errors += DefinitionLoadError(fileName, DefinitionErrorCode.INVALID_STRUCTURE, "families[$i]")
                    continue
                }
                val applied = bases.apply(obj)
                if (applied == null) {
                    errors += DefinitionLoadError(fileName, DefinitionErrorCode.INVALID_TEMPLATE, "families[$i].extends")
                    continue
                }
                parseFamilyObject(fileName, applied.obj, tier, families, errors, applied.saveKey)
            }
        }

        return ParsedDefinitionFile(emulators, families, errors)
    }

    private class AppliedTemplate(val obj: JSONObject, val saveKey: String?, val rootId: String? = null)

    private fun parseTemplates(raw: Any?, tier: DefinitionTier): Pair<Map<String, JSONObject>, String?> {
        if (raw == null || raw == JSONObject.NULL) return emptyMap<String, JSONObject>() to null
        val obj = raw as? JSONObject ?: return emptyMap<String, JSONObject>() to "templates"
        val templates = linkedMapOf<String, JSONObject>()
        for (name in obj.keys()) {
            if (idError(name, "templates.$name", tier) != null) {
                return emptyMap<String, JSONObject>() to "templates.$name"
            }
            templates[name] = obj.optJSONObject(name) ?: return emptyMap<String, JSONObject>() to "templates.$name"
        }
        return templates to null
    }

    private class BaseResolver(
        private val templates: Map<String, JSONObject>,
        private val emulatorsById: Map<String, JSONObject>
    ) {
        fun apply(obj: JSONObject, visiting: Set<String> = emptySet()): AppliedTemplate? {
            if (!obj.has(EXTENDS)) return AppliedTemplate(obj, null)
            val name = obj.optStringOrNull(EXTENDS)?.trim() ?: return null
            val base = templates[name]?.let { template ->
                AppliedTemplate(template, name.takeIf { SAVE_FIELDS.any { template.has(it) } })
            } ?: run {
                val emulator = emulatorsById[name] ?: return null
                if (name in visiting) return null
                val resolved = apply(emulator, visiting + name) ?: return null
                val key = resolved.saveKey ?: name.takeIf { SAVE_FIELDS.any { resolved.obj.has(it) } }
                AppliedTemplate(inheritable(resolved.obj), key, resolved.rootId ?: name)
            }
            val ownSaves = SAVE_FIELDS.any { obj.has(it) }
            return AppliedTemplate(layered(base.obj, obj), base.saveKey.takeUnless { ownSaves }, base.rootId)
        }

        private fun inheritable(obj: JSONObject): JSONObject = JSONObject().apply {
            INHERITED_FIELDS.forEach { field -> obj.opt(field)?.let { put(field, it) } }
        }
    }

    private fun layered(base: JSONObject, overlay: JSONObject): JSONObject {
        val out = JSONObject(base.toString())
        for (key in overlay.keys()) {
            if (key == EXTENDS) continue
            val value = overlay.get(key)
            val inherited = out.opt(key)
            when {
                value == JSONObject.NULL -> out.remove(key)
                value is JSONObject && inherited is JSONObject -> out.put(key, layered(inherited, value))
                else -> out.put(key, value)
            }
        }
        return out
    }

    private fun parseStandalone(fileName: String, root: JSONObject, tier: DefinitionTier): ParsedDefinitionFile {
        val emulators = mutableListOf<EmulatorDefinition>()
        val errors = mutableListOf<DefinitionLoadError>()
        parseEmulatorObject(fileName, root, tier, emulators, errors)
        return ParsedDefinitionFile(emulators, emptyList(), errors)
    }

    private fun idError(id: String?, field: String, tier: DefinitionTier): Pair<DefinitionErrorCode, String>? {
        if (id.isNullOrEmpty() || !ID_PATTERN.matches(id)) return DefinitionErrorCode.INVALID_ID to field
        if (tier !is DefinitionTier.User) return null
        return when {
            UserTierRules.isReservedId(id, tier.trusted) -> DefinitionErrorCode.RESERVED_ID to id
            !id.startsWith(UserTierRules.ID_PREFIX) -> DefinitionErrorCode.INVALID_ID to field
            else -> null
        }
    }

    private fun patternError(
        patterns: List<String>,
        field: String,
        tier: DefinitionTier
    ): Pair<DefinitionErrorCode, String>? {
        val user = tier as? DefinitionTier.User
        patterns.forEach { pattern ->
            val malformed = !PACKAGE_PATTERN_GLOB.matches(pattern) ||
                (user != null && !UserTierRules.hasLiteralPrefix(pattern))
            if (malformed) return DefinitionErrorCode.INVALID_PACKAGE_PATTERN to "$field: $pattern"
            if (user == null) return@forEach
            UserTierRules.builtinPatternOwnerOf(pattern, user.trusted)?.let { owner ->
                return DefinitionErrorCode.BUILTIN_PATTERN_CONFLICT to owner
            }
        }
        return null
    }

    private fun parseEmulatorObject(
        fileName: String,
        obj: JSONObject,
        tier: DefinitionTier,
        out: MutableList<EmulatorDefinition>,
        errors: MutableList<DefinitionLoadError>,
        templateSaveKey: String? = null,
        rootId: String? = null
    ) {
        val (platformSlugs, platformError) = parsePlatforms(obj)
        fun refuse(code: DefinitionErrorCode, detail: String? = null) {
            errors += DefinitionLoadError(fileName, code, detail, platformSlugs)
        }

        val user = tier as? DefinitionTier.User
        val id = obj.optStringOrNull("id")?.trim()
        idError(id, "id", tier)?.let { (code, detail) -> return refuse(code, detail) }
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
        if (user != null) {
            UserTierRules.builtinOwnerOf(packageName, user.trusted)?.let { owner ->
                return refuse(DefinitionErrorCode.BUILTIN_PACKAGE_CONFLICT, owner)
            }
        }

        val packagePatterns = obj.optJSONArray("packagePatterns").toNonBlankStrings()
        patternError(packagePatterns, "packagePatterns", tier)?.let { (code, detail) -> return refuse(code, detail) }

        val (launch, launchError) = parseLaunch(obj.optJSONObject("launch"))
        if (launchError != null) return refuse(DefinitionErrorCode.INVALID_LAUNCH, launchError)

        val (saves, savesError) = parseSaveSpec(obj.optJSONObject("saves"), "saves")
        if (savesError != null) return refuse(DefinitionErrorCode.INVALID_SAVES, savesError)

        val (platformSaves, platformSavesError) = parsePlatformSaves(obj.optJSONObject("platformSaves"))
        if (platformSavesError != null) return refuse(DefinitionErrorCode.INVALID_SAVES, platformSavesError)

        saveRuleError(saves, platformSaves, platformSlugs, packageName, user != null)?.let { (code, detail) ->
            return refuse(code, detail)
        }

        val (states, statesError) = parseStateSpec(obj.optJSONObject("states"))
        if (statesError != null) return refuse(DefinitionErrorCode.INVALID_STATES, statesError)
        if (user != null) {
            states?.defaultPaths?.firstOrNull { !UserTierRules.isAllowedPath(it, packageName) }?.let { path ->
                return refuse(DefinitionErrorCode.INVALID_PATH, "states.defaultPaths: $path")
            }
        }

        val (releaseSource, releaseError) = parseReleaseSource(obj.optJSONObject("releaseSource"))
        if (releaseError != null) return refuse(DefinitionErrorCode.INVALID_RELEASE_SOURCE, releaseError)

        val (bios, biosError) = parseBiosSpec(obj.opt("bios"), platformSlugs)
        if (biosError != null) return refuse(DefinitionErrorCode.INVALID_BIOS, biosError)
        if (user != null) {
            bios?.defaultPaths?.firstOrNull { !UserTierRules.isAllowedPath(it, packageName) }?.let { path ->
                return refuse(DefinitionErrorCode.INVALID_PATH, "bios.defaultPaths: $path")
            }
        }

        val (preferredFor, preferredError) = parsePlatformSubset(obj.optJSONArray("preferredFor"), platformSlugs)
        if (preferredError != null) return refuse(DefinitionErrorCode.INVALID_PLATFORMS, "preferredFor: $preferredError")
        if (user != null && preferredFor.isNotEmpty()) {
            return refuse(DefinitionErrorCode.BUILTIN_ONLY_FIELD, "preferredFor")
        }
        val (lastFor, lastError) = parsePlatformSubset(obj.optJSONArray("lastFor"), platformSlugs)
        if (lastError != null) return refuse(DefinitionErrorCode.INVALID_PLATFORMS, "lastFor: $lastError")
        if (user != null && lastFor.isNotEmpty()) {
            return refuse(DefinitionErrorCode.BUILTIN_ONLY_FIELD, "lastFor")
        }

        val match = obj.opt("match")?.takeUnless { it == JSONObject.NULL }?.let { raw ->
            raw as? JSONObject ?: return refuse(DefinitionErrorCode.INVALID_STRUCTURE, "match")
        }
        val matchActivity = match?.optStringOrNull("activity")?.trim()?.let { activity ->
            activity.takeIf { PACKAGE_PATTERN.matches(it) }
                ?: return refuse(DefinitionErrorCode.INVALID_STRUCTURE, "match.activity")
        }
        val matchVersion = match?.optStringOrNull("version")?.let { version ->
            version.takeIf { runCatching { Regex(it) }.isSuccess }
                ?: return refuse(DefinitionErrorCode.INVALID_STRUCTURE, "match.version")
        }
        if (match != null && matchActivity == null && matchVersion == null) {
            return refuse(DefinitionErrorCode.INVALID_STRUCTURE, "match")
        }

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
            states = states,
            bios = bios,
            preferredFor = preferredFor,
            lastFor = lastFor,
            recommended = obj.optBoolean("recommended", true),
            offerDownload = user != null || obj.optBoolean("offerDownload", true),
            patternFamily = user != null || obj.optBoolean("patternFamily", true),
            savePackagePatterns = if (user == null) obj.optJSONArray("savePackagePatterns").toNonBlankStrings() else emptyList(),
            saveKey = templateSaveKey ?: definitionId,
            matchActivity = matchActivity,
            matchVersion = matchVersion,
            rootId = rootId
        )
    }

    private fun parseBiosSpec(raw: Any?, emulatorPlatforms: Set<String>): Pair<BiosSpecDefinition?, String?> {
        if (raw == null || raw == JSONObject.NULL) return null to null
        val obj = raw as? JSONObject ?: return null to "bios"
        val paths = obj.optJSONArray("defaultPaths").toNonBlankStrings()
        if (paths.isEmpty()) return null to "bios.defaultPaths"
        val platforms = if (obj.has("platforms")) {
            val (subset, error) = parsePlatformSubset(obj.optJSONArray("platforms"), emulatorPlatforms)
            if (error != null || subset.isEmpty()) return null to "bios.platforms"
            subset
        } else {
            emulatorPlatforms
        }
        val overrides = linkedMapOf<String, String>()
        obj.optJSONObject("fileNameOverrides")?.let { names ->
            for (source in names.keys()) {
                val target = names.optStringOrNull(source)?.trim()?.takeIf { it.isNotEmpty() }
                    ?: return null to "bios.fileNameOverrides.$source"
                overrides[source] = target
            }
        }
        return BiosSpecDefinition(paths, platforms, overrides) to null
    }

    private fun parsePlatformSubset(array: JSONArray?, allowed: Set<String>): Pair<Set<String>, String?> {
        val resolved = linkedSetOf<String>()
        for (raw in array.toNonBlankStrings()) {
            val canonical = PlatformDefinitions.getCanonicalSlug(raw)
            if (canonical !in allowed) return emptySet<String>() to raw
            resolved += canonical
        }
        return resolved to null
    }

    private fun saveRuleError(
        saves: SaveSpecDefinition,
        platformSaves: Map<String, SaveSpecDefinition>,
        platforms: Set<String>,
        packageName: String,
        userTier: Boolean
    ): Pair<DefinitionErrorCode, String>? {
        val basePlatforms = platforms - platformSaves.keys
        val specs = buildList {
            if (basePlatforms.isNotEmpty()) add(Triple("saves", saves, basePlatforms))
            platformSaves.forEach { (slug, spec) -> add(Triple("platformSaves.$slug", spec, setOf(slug))) }
        }
        specs.forEach { (field, spec, specPlatforms) ->
            if (userTier && spec.handler.requiresBuiltin) {
                return DefinitionErrorCode.HANDLER_NEEDS_BUILTIN to "$field.handler: ${spec.handler.token}"
            }
            if (userTier) {
                val trustedOnly = listOfNotNull(
                    "layout".takeIf { spec.layout != null },
                    "settingsKey".takeIf { spec.settingsKey != null },
                    "requiresRoot".takeIf { spec.requiresRoot },
                    "sharedMemoryCard".takeIf { spec.sharedMemoryCard }
                ).firstOrNull()
                if (trustedOnly != null) return DefinitionErrorCode.BUILTIN_ONLY_FIELD to "$field.$trustedOnly"
            }
            specPlatforms.firstOrNull { userTier && !spec.handler.isValidFor(it) }?.let { platform ->
                return DefinitionErrorCode.INVALID_SAVES to "$field.handler: ${spec.handler.token} ($platform)"
            }
            if (userTier) {
                spec.defaultPaths.firstOrNull { !UserTierRules.isAllowedPath(it, packageName) }?.let { path ->
                    return DefinitionErrorCode.INVALID_PATH to "$field.defaultPaths: $path"
                }
            }
        }
        return null
    }

    private fun parseFamilyObject(
        fileName: String,
        obj: JSONObject,
        tier: DefinitionTier,
        out: MutableList<EmulatorFamilyDefinition>,
        errors: MutableList<DefinitionLoadError>,
        templateSaveKey: String? = null
    ) {
        val (platforms, platformError) = parsePlatforms(obj)
        fun refuse(code: DefinitionErrorCode, detail: String? = null) {
            errors += DefinitionLoadError(fileName, code, detail, platforms)
        }

        val baseId = obj.optStringOrNull("baseId")?.trim()
        idError(baseId, "families.baseId", tier)?.let { (code, detail) -> return refuse(code, detail) }
        val displayNamePrefix = obj.optStringOrNull("displayNamePrefix")?.trim()
        if (displayNamePrefix.isNullOrEmpty()) {
            return refuse(DefinitionErrorCode.INVALID_STRUCTURE, "families.displayNamePrefix")
        }
        val patterns = obj.optJSONArray("packagePatterns").toNonBlankStrings()
        if (patterns.isEmpty()) {
            return refuse(DefinitionErrorCode.INVALID_STRUCTURE, "families.packagePatterns")
        }
        patternError(patterns, "families.packagePatterns", tier)?.let { (code, detail) -> return refuse(code, detail) }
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
            launch = launch,
            saveKey = templateSaveKey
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

        val bindingToken = obj.optStringOrNull("dataBinding")?.trim()?.takeIf { it.isNotEmpty() }
        val dataBinding = bindingToken?.let { token ->
            RomBindingFormat.entries.firstOrNull { it.name.equals(token, ignoreCase = true) }
                ?: return LaunchDefinition() to "launch.dataBinding"
        }
        val scheme = obj.optStringOrNull("scheme")?.trim()?.takeIf { it.isNotEmpty() }
        val authority = obj.optStringOrNull("authority")?.trim()?.takeIf { it.isNotEmpty() }
        val pathPrefix = obj.optStringOrNull("pathPrefix")?.trim().orEmpty()
        if (type == CustomLaunchType.CUSTOM_SCHEME && (scheme == null || authority == null)) {
            return LaunchDefinition() to "launch.scheme"
        }

        val extras = sortedMapOf<String, Any>()
        obj.optJSONObject("extras")?.let { extrasObj ->
            val keys = extrasObj.keys()
            while (keys.hasNext()) {
                val key = keys.next()
                when (val value = extrasObj.opt(key)) {
                    is Boolean -> extras[key] = value
                    is String -> extras[key] = value
                    is JSONObject -> extras[key] = extraKind(value) ?: return LaunchDefinition() to "launch.extras.$key"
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
            pathPrefix = pathPrefix,
            useAbsolutePath = obj.optBoolean("useAbsolutePath", false),
            useFileUri = obj.optBoolean("useFileUri", false),
            useShellLaunch = obj.optBoolean("useShellLaunch", false),
            dataBinding = dataBinding,
            documentInRomFolderTree = obj.optBoolean("documentInRomFolderTree", false)
        ) to null
    }

    private fun extraKind(obj: JSONObject): com.nendo.argosy.data.emulator.ExtraValue? =
        when (obj.optStringOrNull("type")?.trim()) {
            "file_path" -> com.nendo.argosy.data.emulator.ExtraValue.FilePath
            "file_uri" -> com.nendo.argosy.data.emulator.ExtraValue.FileUri
            "file_uri_string" -> com.nendo.argosy.data.emulator.ExtraValue.FileUriString
            "document_uri" -> com.nendo.argosy.data.emulator.ExtraValue.DocumentUri
            "platform" -> com.nendo.argosy.data.emulator.ExtraValue.Platform
            "path_from_build" -> (obj.opt("minBuild") as? Number)
                ?.let { com.nendo.argosy.data.emulator.ExtraValue.PathFromBuild(it.toInt()) }
            "path_or_installed_title" -> obj.optStringOrNull("titleIdKey")?.trim()?.takeIf { it.isNotEmpty() }
                ?.let { com.nendo.argosy.data.emulator.ExtraValue.PathOrInstalledTitle(it) }
            else -> null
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
            savesBesideRom = obj.optBoolean("savesBesideRom", false),
            sync = obj.optBoolean("sync", true),
            requiresRoot = obj.optBoolean("requiresRoot", false),
            layout = obj.optStringOrNull("layout")?.trim()?.takeIf { it.isNotEmpty() },
            settingsKey = obj.optStringOrNull("settingsKey")?.trim()?.takeIf { it.isNotEmpty() },
            sharedMemoryCard = obj.optBoolean("sharedMemoryCard", false)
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

    private const val EXTENDS = "extends"
    private val SAVE_FIELDS = listOf("saves", "platformSaves")
    private val INHERITED_FIELDS = listOf(
        "platforms", "launch", "saves", "platformSaves", "states", "bios", "drawsBothScreens"
    )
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
