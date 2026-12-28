package com.nendo.argosy.libretro.linkplay

import com.nendo.argosy.data.platform.PlatformDefinitions

/**
 * A core that can link two consoles, with the options both devices run it with. [interpreting] makes
 * a core that generates code interpret the game instead.
 */
enum class LinkCore(
    val coreId: String,
    private val platforms: Set<String>,
    val variables: Map<String, String>,
    val interpreting: Pair<String, String>? = null
) {
    GAMBATTE(
        coreId = "gambatte",
        platforms = setOf("gb", "gbc"),
        variables = mapOf("gambatte_gb_link_mode" to "Link Cable", "gambatte_gb_bootloader" to "disabled")
    ),
    GPSP(
        coreId = "gpsp",
        platforms = setOf("gba"),
        variables = mapOf(
            "gpsp_serial" to "cable",
            "gpsp_bios" to "builtin",
            "gpsp_drc" to "enabled",
            "gpsp_rtc_time_source" to "deterministic"
        ),
        interpreting = "gpsp_drc" to "disabled"
    );

    val framesPerSecond: Double get() = 4_194_304.0 / 70_224.0

    fun supports(platformSlug: String): Boolean = PlatformDefinitions.getCanonicalSlug(platformSlug) in platforms

    companion object {
        fun forPlatform(platformSlug: String): LinkCore? = entries.firstOrNull { it.supports(platformSlug) }
        fun of(coreId: String): LinkCore? = entries.firstOrNull { it.coreId == coreId }
    }
}
