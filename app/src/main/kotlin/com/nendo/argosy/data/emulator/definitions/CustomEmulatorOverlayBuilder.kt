package com.nendo.argosy.data.emulator.definitions

import com.nendo.argosy.data.emulator.BiosPathConfig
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
        val biosConfigs = linkedMapOf<String, BiosPathConfig>()
        val aliasDefinitionId = tier is DefinitionTier.User

        for (def in definitions) {
            val mappings = def.toSaveMappings()
            if (mappings.isNotEmpty()) {
                savePackages[def.packageName] = def.saveKey
                def.packagePatterns.forEach { pattern -> savePackagePatterns += pattern to def.saveKey }
            }
            for (mapping in mappings) {
                saveConfigs.putIfAbsent(mapping.configKey, mapping.config)
                saveConfigPackages.putIfAbsent(mapping.configKey, def.packageName)
                val layout = mapping.sigilLayout ?: continue
                for (slug in mapping.platformSlugs) {
                    val platform = SigilSaveHandler.layoutPlatformKey(slug)
                    sigilLayouts[platform to mapping.configKey] = layout
                    if (aliasDefinitionId) sigilLayouts[platform to def.id] = layout
                }
            }
            def.toStatePathConfig()?.let { stateConfigs[def.id] = it }
            def.toBiosPathConfig()?.let { biosConfigs[def.id] = it }
        }
        for (family in result.families) {
            val saveKey = family.saveKey?.takeIf { it in saveConfigs } ?: continue
            family.packagePatterns.forEach { pattern -> savePackagePatterns += pattern to saveKey }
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
            sigilLayouts = sigilLayouts,
            biosConfigs = biosConfigs,
            preferredFor = definitions.filter { it.preferredFor.isNotEmpty() }.associate { it.id to it.preferredFor }
        )
    }
}
