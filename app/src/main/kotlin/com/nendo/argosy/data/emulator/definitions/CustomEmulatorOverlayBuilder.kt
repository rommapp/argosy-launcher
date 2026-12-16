package com.nendo.argosy.data.emulator.definitions

import com.nendo.argosy.data.emulator.CustomEmulatorOverlay
import com.nendo.argosy.data.emulator.EmulatorDefinitionLayer
import com.nendo.argosy.data.emulator.SavePathConfig
import com.nendo.argosy.data.emulator.StatePathConfig
import com.nendo.argosy.data.sync.platform.SigilSaveHandler

internal object CustomEmulatorOverlayBuilder {

    fun build(trusted: EmulatorDefinitionLayer, user: DefinitionLoadResult): CustomEmulatorOverlay =
        CustomEmulatorOverlay(trusted = trusted, user = buildLayer(user, DefinitionTier.User(trusted)))

    /**
     * The registry layer [result] adds. A [DefinitionTier.Trusted] layer keys each Sigil layout by
     * its save config key only, as the Kotlin built-ins do; a user layer also keys it by the
     * emulator id.
     */
    fun buildLayer(result: DefinitionLoadResult, tier: DefinitionTier): EmulatorDefinitionLayer {
        val definitions = result.definitions
        val saveConfigs = linkedMapOf<String, SavePathConfig>()
        val savePackages = linkedMapOf<String, String>()
        val savePackagePatterns = mutableListOf<Pair<String, String>>()
        val saveConfigPackages = linkedMapOf<String, String>()
        val sigilLayouts = linkedMapOf<Pair<String, String>, String>()
        val stateConfigs = linkedMapOf<String, StatePathConfig>()
        val aliasDefinitionId = tier is DefinitionTier.User

        for (def in definitions) {
            val mappings = def.toSaveMappings()
            if (mappings.isNotEmpty()) {
                savePackages[def.packageName] = def.id
                def.packagePatterns.forEach { pattern -> savePackagePatterns += pattern to def.id }
            }
            for (mapping in mappings) {
                saveConfigs[mapping.configKey] = mapping.config
                saveConfigPackages[mapping.configKey] = def.packageName
                val layout = mapping.sigilLayout ?: continue
                for (slug in mapping.platformSlugs) {
                    val platform = SigilSaveHandler.layoutPlatformKey(slug)
                    sigilLayouts[platform to mapping.configKey] = layout
                    if (aliasDefinitionId) sigilLayouts[platform to def.id] = layout
                }
            }
            def.toStatePathConfig()?.let { stateConfigs[def.id] = it }
        }

        return EmulatorDefinitionLayer(
            emulators = definitions.map { it.toEmulatorDef() },
            families = result.families.map { it.toEmulatorFamily() } +
                definitions.mapNotNull { it.toEmulatorFamilyOrNull() },
            saveConfigs = saveConfigs,
            savePackages = savePackages,
            savePackagePatterns = savePackagePatterns,
            saveConfigPackages = saveConfigPackages,
            stateConfigs = stateConfigs,
            sigilLayouts = sigilLayouts
        )
    }
}
