package com.nendo.argosy.data.emulator

/**
 * The folders Sigil layout anchors sit in. [folders] are looked for inside a save root, only in
 * [packages] when it is not empty. [coreFolder] is the folder a libretro core adds inside its save
 * directory.
 */
data class SaveLayoutRule(
    val folders: List<String> = emptyList(),
    val packages: Set<String> = emptySet(),
    val coreFolder: String? = null
)

/**
 * One libretro core. [folder] is its RetroArch save folder and [layout] its Sigil layout name,
 * each null when it equals the core id. [sync] is false for a core whose RetroArch saves Argosy
 * does not sync.
 */
data class SaveCoreRule(
    val folder: String? = null,
    val layout: String? = null,
    val sync: Boolean = true
)

/**
 * The Sigil layout names that cover libretro saves on one platform: [cores] under either
 * frontend, [builtinCores] only in the built-in player.
 */
data class SavePlatformRule(
    val cores: Set<String> = emptySet(),
    val builtinCores: Set<String> = emptySet()
)

/**
 * The layout, core and platform sections of the save rules file, keyed by Sigil layout name, core
 * id and canonical platform slug.
 */
data class SaveRules(
    val layouts: Map<String, SaveLayoutRule> = emptyMap(),
    val cores: Map<String, SaveCoreRule> = emptyMap(),
    val platforms: Map<String, SavePlatformRule> = emptyMap()
) {
    companion object {
        val EMPTY = SaveRules()
    }
}
