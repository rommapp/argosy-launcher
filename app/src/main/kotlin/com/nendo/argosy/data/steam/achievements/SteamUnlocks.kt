package com.nendo.argosy.data.steam.achievements

import `in`.dragonbra.javasteam.types.KeyValue
import java.util.Locale

private const val STEAM_ENGLISH = "english"
private const val ACHIEVEMENTS_PER_STAT = 32

data class SteamAchievement(
    val apiName: String,
    val title: String,
    val description: String?,
    val isSecret: Boolean,
    val iconUrl: String?,
    val iconLockedUrl: String?,
    val globalPercent: Float?,
    val isUnlocked: Boolean,
    val unlockedAtSeconds: Long?
)

data class SteamProgress(val unlocked: Int, val total: Int)

internal data class SteamUnlock(val isUnlocked: Boolean, val unlockedAtSeconds: Long?, val description: String?)

internal fun unlocksOf(
    schema: KeyValue,
    valueByStat: Map<Int, Int>,
    unlockTimesByStat: Map<Int, List<Int>>,
    language: String
): Map<String, SteamUnlock> {
    val unlocks = mutableMapOf<String, SteamUnlock>()
    for (stat in schema["stats"].children) {
        val statId = stat.name?.toIntOrNull() ?: continue
        for (entry in stat["bits"].children) {
            val bit = entry.name?.toIntOrNull()?.takeIf { it in 0 until ACHIEVEMENTS_PER_STAT } ?: continue
            val apiName = entry["name"].value?.takeIf { it.isNotEmpty() } ?: continue
            val time = unlockTimesByStat[statId]?.getOrNull(bit)?.toUInt()?.toLong()?.takeIf { it > 0 }
            val isUnlocked = valueByStat[statId]?.let { it and (1 shl bit) != 0 } ?: (time != null)
            unlocks[apiName] = SteamUnlock(
                isUnlocked = isUnlocked,
                unlockedAtSeconds = time.takeIf { isUnlocked },
                description = entry["display"]["desc"].let { it[language].value ?: it[STEAM_ENGLISH].value ?: it.value }
                    ?.takeIf { it.isNotBlank() }
            )
        }
    }
    return unlocks
}

internal fun steamIconUrl(appId: Int, file: String): String? =
    file.takeIf { it.isNotBlank() }
        ?.let { "https://cdn.cloudflare.steamstatic.com/steamcommunity/public/images/apps/$appId/$it" }

internal fun steamLanguageOf(locale: Locale): String = when (locale.language) {
    "de" -> "german"
    "es" -> if (locale.country.isEmpty() || locale.country == "ES") "spanish" else "latam"
    "fr" -> "french"
    "it" -> "italian"
    "ja" -> "japanese"
    "ko" -> "koreana"
    "nl" -> "dutch"
    "pl" -> "polish"
    "pt" -> if (locale.country == "BR") "brazilian" else "portuguese"
    "ru" -> "russian"
    "tr" -> "turkish"
    "uk" -> "ukrainian"
    "zh" -> if (locale.script == "Hant" || locale.country in setOf("TW", "HK", "MO")) "tchinese" else "schinese"
    else -> STEAM_ENGLISH
}
