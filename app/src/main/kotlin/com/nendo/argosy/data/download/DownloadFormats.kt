package com.nendo.argosy.data.download

import com.nendo.argosy.data.platform.PlatformDefinitions

/**
 * The formats RomM can convert a platform's games to, by the names RomM gives them.
 */
object DownloadFormats {
    /**
     * Asks for a game as RomM stores it, whatever its platform is set to.
     */
    const val ORIGINAL = ""

    private val disc = listOf("chd")
    private val byPlatform: Map<String, List<String>> = mapOf(
        "3ds" to listOf("cci", "cia", "z3ds"),
        "psx" to listOf("chd", "pbp"),
        "ps2" to listOf("chd", "iso", "cso", "zso"),
        "psp" to listOf("chd", "iso", "cso", "zso"),
        "saturn" to disc,
        "scd" to disc,
        "dreamcast" to disc,
        "gc" to listOf("rvz", "iso"),
        "wii" to listOf("rvz", "iso", "wbfs"),
        "switch" to listOf("nsp", "xci", "nsz", "xcz"),
        "switch2" to listOf("nsp", "xci", "nsz", "xcz"),
        "xbox" to listOf("xiso"),
        "xbox360" to listOf("zar")
    )

    fun forPlatform(platformSlug: String): List<String> =
        byPlatform[PlatformDefinitions.getCanonicalSlug(platformSlug)].orEmpty()

    /**
     * What a platform can be set to, null for the file as RomM stores it.
     */
    fun choicesFor(platformSlug: String): List<String?> = listOf(null) + forPlatform(platformSlug)

    /**
     * The format to ask RomM for, or null for the file as it is stored. [chosen] was picked for this
     * download, [platformFormat] is what the platform is set to and [offered] what RomM can make.
     */
    fun toRequest(chosen: String?, platformFormat: String?, offered: List<String>): String? =
        (chosen ?: platformFormat)?.takeIf { it in offered }

    fun label(format: String): String = format.uppercase()
}
