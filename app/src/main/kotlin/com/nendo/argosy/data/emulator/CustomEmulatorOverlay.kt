package com.nendo.argosy.data.emulator

/**
 * The emulators, families and save, state and Sigil layout mappings one tier of emulator
 * definitions adds to the registries.
 */
class EmulatorDefinitionLayer(
    val emulators: List<EmulatorDef>,
    val families: List<EmulatorFamily>,
    val saveConfigs: Map<String, SavePathConfig>,
    val savePackages: Map<String, String>,
    savePackagePatterns: List<Pair<String, String>>,
    val saveConfigPackages: Map<String, String>,
    val stateConfigs: Map<String, StatePathConfig>,
    val sigilLayouts: Map<Pair<String, String>, String>,
    val biosConfigs: Map<String, BiosPathConfig> = emptyMap(),
    val preferredFor: Map<String, Set<String>> = emptyMap(),
    val lastFor: Map<String, Set<String>> = emptyMap(),
    val unrecommended: Set<String> = emptySet(),
    val downloadsNotOffered: Set<String> = emptySet(),
    val saveKeysById: Map<String, String> = emptyMap(),
    val saveIdsById: Map<String, String> = emptyMap(),
    val saveRules: SaveRules = SaveRules.EMPTY
) {
    val emulatorsById: Map<String, EmulatorDef> = emulators.associateBy { it.id }
    val emulatorsByPackage: Map<String, EmulatorDef> = emulators.associateBy { it.packageName }
    val familiesByBaseId: Map<String, EmulatorFamily> = families.associateBy { it.baseId }
    val ids: Set<String> = emulatorsById.keys + familiesByBaseId.keys
    private val savePatternLiterals: List<Pair<String, String>> = savePackagePatterns.map { (pattern, configId) ->
        pattern.substringBefore('*') to configId
    }
    val savePackagePrefixes: Set<String> = savePatternLiterals.mapTo(LinkedHashSet()) { it.first }
    val savePackagePatterns: List<Pair<Regex, String>> = savePackagePatterns.map { (pattern, configId) ->
        Regex(pattern.split("*").joinToString(".*") { Regex.escape(it) }) to configId
    }

    fun configIdForPackage(packageName: String): String? =
        savePackages[packageName] ?: patternMatchForPackage(packageName)?.second

    /**
     * The save config whose package pattern matches [packageName], with the length of that
     * pattern's literal prefix, so a caller can weigh it against other prefix matches.
     */
    fun patternMatchForPackage(packageName: String): Pair<Int, String>? =
        savePackagePatterns.indices
            .filter { savePackagePatterns[it].first.matches(packageName) }
            .maxByOrNull { savePatternLiterals[it].first.length }
            ?.let { savePatternLiterals[it].first.length to savePackagePatterns[it].second }

    val isEmpty: Boolean
        get() = emulators.isEmpty() && families.isEmpty()

    companion object {
        val EMPTY = EmulatorDefinitionLayer(
            emulators = emptyList(),
            families = emptyList(),
            saveConfigs = emptyMap(),
            savePackages = emptyMap(),
            savePackagePatterns = emptyList(),
            saveConfigPackages = emptyMap(),
            stateConfigs = emptyMap(),
            sigilLayouts = emptyMap()
        )
    }
}

/**
 * One published set of emulator definitions, read whole by [EmulatorRegistry],
 * [SavePathRegistry], [StatePathRegistry] and the Sigil layout lookup. Every registry consults
 * [trusted] first, then its Kotlin built-ins, then [user]: a [trusted] entry replaces the
 * built-in with its id, and a [user] entry only adds.
 */
class CustomEmulatorOverlay(
    val trusted: EmulatorDefinitionLayer,
    val user: EmulatorDefinitionLayer
) {
    val isEmpty: Boolean
        get() = trusted.isEmpty && user.isEmpty
}

object CustomEmulatorOverlays {
    @Volatile
    var current: CustomEmulatorOverlay? = null
        private set

    val trusted: EmulatorDefinitionLayer?
        get() = current?.trusted

    val user: EmulatorDefinitionLayer?
        get() = current?.user

    val saveRules: SaveRules
        get() = trusted?.saveRules ?: SaveRules.EMPTY

    fun publish(overlay: CustomEmulatorOverlay) {
        current = overlay.takeUnless { it.isEmpty }
    }

    fun clear() {
        current = null
    }
}
