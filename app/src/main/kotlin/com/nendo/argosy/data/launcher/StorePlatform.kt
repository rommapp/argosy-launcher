package com.nendo.argosy.data.launcher

import com.nendo.argosy.data.platform.LocalPlatformIds

/**
 * The launcher-local storefront platforms filled from Frontend Sync markers. [slug] keys the
 * platform's PlatformDef and routes launches. [markerExtension] and [launchSource] are DroidDeck's
 * upstream-exact marker extension and `game_source` token; GameNative uses the same extension and
 * token for GOG, Epic and Amazon.
 */
enum class StorePlatform(
    val slug: String,
    val platformId: Long,
    val markerExtension: String,
    val launchSource: String
) {
    GOG("gog", LocalPlatformIds.GOG, ".gog", "GOG"),
    EPIC("epic", LocalPlatformIds.EPIC, ".epic", "EPIC"),
    AMAZON("amazon", LocalPlatformIds.AMAZON, ".amazon", "AMAZON"),
    XBOX("xbox-pc", LocalPlatformIds.XBOX_PC, ".xbox", "XBOX"),
    UBISOFT("ubisoft", LocalPlatformIds.UBISOFT, ".ubisoft", "UBISOFT"),
    EA("ea", LocalPlatformIds.EA, ".ea", "EA"),
    ROCKSTAR("rockstar", LocalPlatformIds.ROCKSTAR, ".rockstar", "ROCKSTAR"),
    BATTLENET("battlenet", LocalPlatformIds.BATTLENET, ".battlenet", "BATTLENET"),
    ITCH("itch", LocalPlatformIds.ITCH, ".itch", "ITCH"),
    GAMEJOLT("gamejolt", LocalPlatformIds.GAMEJOLT, ".gamejolt", "GAMEJOLT");

    companion object {
        fun forSlug(slug: String): StorePlatform? = entries.find { it.slug == slug }
    }
}
