package com.nendo.argosy.data.preferences

import com.nendo.argosy.core.input.SoundConfig
import com.nendo.argosy.core.input.SoundType

internal fun parseSoundConfigs(raw: String?): Map<SoundType, SoundConfig> {
    if (raw.isNullOrBlank()) return emptyMap()
    return raw.split(";")
        .mapNotNull { entry ->
            val parts = entry.split("=", limit = 2)
            if (parts.size != 2) return@mapNotNull null
            val soundType = try { SoundType.valueOf(parts[0]) } catch (_: Exception) { return@mapNotNull null }
            val value = parts[1]
            val config = when {
                value.startsWith("romm:") -> SoundConfig(
                    presetName = SoundConfig.ROMM_SOURCE,
                    customFilePath = value.removePrefix("romm:")
                )
                value.startsWith("custom:") -> SoundConfig(customFilePath = value.removePrefix("custom:"))
                else -> SoundConfig(presetName = value)
            }
            soundType to config
        }
        .toMap()
}

internal fun serializeSoundConfigs(configs: Map<SoundType, SoundConfig>): String {
    return configs.entries.joinToString(";") { (type, config) ->
        val value = when {
            config.customFilePath != null && config.presetName == SoundConfig.ROMM_SOURCE ->
                "romm:${config.customFilePath}"
            config.customFilePath != null -> "custom:${config.customFilePath}"
            config.presetName != null -> config.presetName
            else -> return@joinToString ""
        }
        "${type.name}=$value"
    }
}
