package com.nendo.argosy.data.emulator

/**
 * One published set of user-tier custom emulators, read whole by [EmulatorRegistry],
 * [SavePathRegistry], [StatePathRegistry] and the Sigil layout lookup. Custom entries only add:
 * every built-in id, package, family and config key wins over them.
 */
class CustomEmulatorOverlay(
    val emulators: List<EmulatorDef>,
    val families: List<EmulatorFamily>,
    val saveConfigs: Map<String, SavePathConfig>,
    val savePackages: Map<String, String>,
    savePackagePatterns: List<Pair<String, String>>,
    val saveConfigPackages: Map<String, String>,
    val stateConfigs: Map<String, StatePathConfig>,
    val sigilLayouts: Map<Pair<String, String>, String>
) {
    val emulatorsById: Map<String, EmulatorDef> = emulators.associateBy { it.id }
    val emulatorsByPackage: Map<String, EmulatorDef> = emulators.associateBy { it.packageName }
    val customIds: Set<String> = emulatorsById.keys + families.map { it.baseId }
    val savePackagePatterns: List<Pair<Regex, String>> = savePackagePatterns.map { (pattern, configId) ->
        Regex(pattern.split("*").joinToString(".*") { Regex.escape(it) }) to configId
    }

    val isEmpty: Boolean
        get() = emulators.isEmpty() && families.isEmpty()
}

object CustomEmulatorOverlays {
    @Volatile
    var current: CustomEmulatorOverlay? = null
        private set

    fun publish(overlay: CustomEmulatorOverlay) {
        current = overlay.takeUnless { it.isEmpty }
    }

    fun clear() {
        current = null
    }
}
