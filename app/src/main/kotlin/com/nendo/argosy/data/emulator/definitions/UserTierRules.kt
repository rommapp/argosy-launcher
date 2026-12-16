package com.nendo.argosy.data.emulator.definitions

import com.nendo.argosy.data.emulator.CustomEmulatorOverlays
import com.nendo.argosy.data.emulator.EmulatorDefinitionLayer
import com.nendo.argosy.data.emulator.EmulatorRegistry
import com.nendo.argosy.data.emulator.SavePathRegistry
import com.nendo.argosy.data.emulator.StatePathRegistry
import com.nendo.argosy.data.platform.PlatformDefinitions
import com.nendo.argosy.data.sync.platform.SigilSaveHandler

/**
 * What a definition in the shared-storage emulator folder may claim. A user file only adds
 * emulators: it never reuses a built-in id, config key, package, family or save package prefix,
 * and its save and state paths stay inside shared storage.
 */
object UserTierRules {

    const val ID_PREFIX = "custom-"
    const val ADHOC_PREFIX = "adhoc_"
    const val MAX_FILE_BYTES = 256L * 1024L
    const val MIN_LITERAL_PATTERN_SEGMENTS = 2

    private const val STORAGE_ROOT = "/storage/"
    val PATH_ROOTS = listOf("{extStorage}/", "{anyStorage}/", STORAGE_ROOT)
    val PATH_TOKENS = setOf("{extStorage}", "{anyStorage}", "{package}", "{core}")

    private const val EMULATED_VOLUME = "emulated"
    private const val ARGOSY_FOLDER = "Argosy"
    private const val ANDROID_FOLDER = "Android"
    private const val DATA_FOLDER = "data"
    private const val PACKAGE_TOKEN = "{package}"
    private val TOKEN = Regex("""\{[A-Za-z]+\}""")

    /**
     * Every `builtin` check here counts the Kotlin built-ins and [trusted], the trusted-tier
     * definitions, as built-in. [trusted] defaults to the published trusted tier.
     */
    fun isReservedId(id: String, trusted: EmulatorDefinitionLayer? = CustomEmulatorOverlays.trusted): Boolean =
        id.startsWith(ADHOC_PREFIX) ||
            EmulatorRegistry.isBuiltinId(id, trusted) ||
            SavePathRegistry.isBuiltinConfigKey(id, trusted) ||
            StatePathRegistry.isBuiltinConfigKey(id, trusted) ||
            SigilSaveHandler.isBuiltinLayoutEmulator(id, trusted) ||
            EmulatorRegistry.builtinFamilyBaseIds(trusted).any { id == it || id.startsWith("${it}_") } ||
            isBuiltinPlatformKey(id, trusted)

    private fun isBuiltinPlatformKey(id: String, trusted: EmulatorDefinitionLayer?): Boolean {
        val split = id.lastIndexOf('_')
        if (split <= 0 || split == id.length - 1) return false
        return EmulatorRegistry.isBuiltinId(id.substring(0, split), trusted) &&
            PlatformDefinitions.getBySlug(id.substring(split + 1)) != null
    }

    /**
     * The display name of the built-in emulator that owns [packageName], or null when no
     * built-in emulator, family or save package prefix claims it.
     */
    fun builtinOwnerOf(packageName: String, trusted: EmulatorDefinitionLayer? = CustomEmulatorOverlays.trusted): String? {
        EmulatorRegistry.builtinByPackage(packageName, trusted)?.let { return it.displayName }
        EmulatorRegistry.builtinFamilyForPackage(packageName, trusted)?.let { return it.displayNamePrefix }
        return SavePathRegistry.builtinConfigIdForPackage(packageName, trusted)?.let { configId ->
            EmulatorRegistry.builtinById(configId, trusted)?.displayName ?: configId
        }
    }

    fun hasLiteralPrefix(pattern: String): Boolean {
        val segments = pattern.split('.')
        if (segments.size < MIN_LITERAL_PATTERN_SEGMENTS) return false
        return segments.take(MIN_LITERAL_PATTERN_SEGMENTS).all { it.isNotEmpty() && '*' !in it }
    }

    /**
     * The display name of the built-in emulator whose package, family pattern or save package
     * prefix [pattern] overlaps, or null when it overlaps none.
     */
    fun builtinPatternOwnerOf(
        pattern: String,
        trusted: EmulatorDefinitionLayer? = CustomEmulatorOverlays.trusted
    ): String? {
        if ('*' !in pattern) return builtinOwnerOf(pattern, trusted)
        val regex = globRegex(pattern)
        val literal = pattern.substringBefore('*')
        (EmulatorRegistry.builtinPackages(trusted) + SavePathRegistry.builtinSavePackages(trusted))
            .firstOrNull { regex.matches(it) }
            ?.let { return builtinOwnerOf(it, trusted) ?: it }
        EmulatorRegistry.builtinFamilyPatterns(trusted)
            .firstOrNull { builtin -> prefixesOverlap(literal, builtin.substringBefore('*')) }
            ?.let { builtin -> return builtinOwnerOf(builtin.substringBefore('*'), trusted) ?: builtin }
        return SavePathRegistry.builtinSavePackagePrefixes()
            .firstOrNull { prefixesOverlap(literal, it) }
            ?.let { prefix -> builtinOwnerOf(prefix, trusted) ?: prefix }
    }

    private fun prefixesOverlap(first: String, second: String): Boolean =
        first.startsWith(second) || second.startsWith(first)

    private fun globRegex(pattern: String): Regex =
        Regex(pattern.split("*").joinToString(".*") { Regex.escape(it) })

    /**
     * Whether [raw] names a folder a user definition may read and write: under shared storage,
     * free of `..`, outside Argosy's own folders, and inside `Android/data` only for the
     * definition's own [packageName].
     */
    fun isAllowedPath(raw: String, packageName: String): Boolean {
        val path = normalizeDefinitionPath(raw)
        val root = PATH_ROOTS.firstOrNull { path.startsWith(it) } ?: return false
        if (TOKEN.findAll(path).any { it.value !in PATH_TOKENS }) return false
        val allSegments = path.removePrefix(root).split('/').filter { it.isNotEmpty() }
        if (allSegments.any { it == ".." || it == "." }) return false
        val segments = allSegments.drop(volumeSegmentCount(root, allSegments))
        if (segments.firstOrNull().equals(ARGOSY_FOLDER, ignoreCase = true)) return false
        val android = segments.indexOfFirst { it.equals(ANDROID_FOLDER, ignoreCase = true) }
        if (android < 0) return true
        val owner = segments.getOrNull(android + 2) ?: return false
        return segments[android + 1].equals(DATA_FOLDER, ignoreCase = true) &&
            (owner == PACKAGE_TOKEN || owner == packageName)
    }

    private fun volumeSegmentCount(root: String, segments: List<String>): Int = when {
        root != STORAGE_ROOT -> 0
        segments.firstOrNull() == EMULATED_VOLUME -> 2
        else -> 1
    }
}
