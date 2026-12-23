package com.nendo.argosy.data.emulator.definitions

import com.nendo.argosy.data.emulator.BiosPathConfig
import com.nendo.argosy.data.emulator.CustomEmulatorOverlay
import com.nendo.argosy.data.emulator.EmulatorDefinitionLayer
import com.nendo.argosy.data.emulator.SavePathConfig
import com.nendo.argosy.data.emulator.StatePathConfig
import com.nendo.argosy.data.sync.platform.SigilSaveHandler

internal object CustomEmulatorOverlayBuilder {

    const val NO_LAYOUT = "none"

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
                savePackages.putIfAbsent(def.packageName, def.saveKey)
                def.packagePatterns.forEach { pattern -> savePackagePatterns += pattern to def.saveKey }
                def.savePackagePatterns.forEach { pattern -> savePackagePatterns += pattern to def.saveKey }
            }
            for (mapping in mappings) {
                saveConfigs.putIfAbsent(mapping.configKey, mapping.config)
                saveConfigPackages.putIfAbsent(mapping.configKey, def.packageName)
                val layout = mapping.sigilLayout?.takeUnless { it == NO_LAYOUT } ?: continue
                for (slug in mapping.platformSlugs) {
                    val platform = SigilSaveHandler.layoutPlatformKey(slug)
                    sigilLayouts[platform to if (mapping.layoutByEmulator) def.id else mapping.configKey] = layout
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
        result.saveRules.saveConfigs.forEach { (key, config) -> saveConfigs.putIfAbsent(key, config) }
        result.saveRules.stateConfigs.forEach { (key, config) -> stateConfigs.putIfAbsent(key, config) }
        result.saveRules.sigilLayouts.forEach { (key, layout) -> sigilLayouts.putIfAbsent(key, layout) }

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
            preferredFor = definitions.filter { it.preferredFor.isNotEmpty() }.associate { it.id to it.preferredFor },
            lastFor = definitions.filter { it.lastFor.isNotEmpty() }.associate { it.id to it.lastFor },
            unrecommended = definitions.filterNot { it.recommended }.map { it.id }.toSet(),
            downloadsNotOffered = definitions.filterNot { it.offerDownload }.map { it.id }.toSet(),
            saveKeysById = definitions.filter { it.saveKey != it.id && it.saveKey in saveConfigs }
                .associate { it.id to it.saveKey },
            saveIdsById = rootSaveIds(definitions, saveConfigs.keys),
            saveRules = result.saveRules.rules
        )
    }

    private fun rootSaveIds(definitions: List<EmulatorDefinition>, saveConfigIds: Set<String>): Map<String, String> {
        val byId = definitions.associateBy { it.id }
        return definitions.mapNotNull { def ->
            val rootId = def.rootId ?: return@mapNotNull null
            val rootKey = byId[rootId]?.saveKey?.takeIf { it in saveConfigIds } ?: rootId
            def.id to rootKey
        }.toMap()
    }
}
