package com.nendo.argosy.data.emulator

import com.nendo.argosy.data.platform.PlatformDefinitions
import com.nendo.argosy.libretro.LibretroCoreRegistry

enum class LocalBiosPlacement {
    LIBRARY_BIOS_FOLDER,
    PLATFORM_BIOS_FOLDER,
    LOOSE_IN_PLATFORM_FOLDER
}

sealed interface LocalBiosVerdict {
    data class Verified(val fileName: String) : LocalBiosVerdict
    data class Unverified(val fileName: String) : LocalBiosVerdict
    data class WrongVersion(val fileName: String, val md5: String) : LocalBiosVerdict
    data object NoMatch : LocalBiosVerdict
}

/**
 * The firmware the built-in cores read, per canonical platform, and the verdict on a file found on
 * the device. A name with an MD5 in [BiosPathRegistry] is judged by content, any other by name.
 */
class LocalBiosCatalog(cores: List<LibretroCoreRegistry.CoreInfo>) {

    private val namesByPlatform: Map<String, List<String>> = buildMap<String, MutableList<String>> {
        for (core in cores) {
            for (platform in core.platforms) {
                val canonical = PlatformDefinitions.getCanonicalSlug(platform)
                val names = getOrPut(canonical) { mutableListOf() }
                names += core.requiresBios
                names += BiosPathRegistry.getBuiltinMandatoryBios(canonical).orEmpty().flatten()
                    .map { it.substringAfterLast('/') }
                names += BiosPathRegistry.getBiosRequirements(canonical).map { it.fileName }
            }
        }
    }.mapValues { (_, names) -> names.distinctBy { it.lowercase() } }
        .filterValues { it.isNotEmpty() }

    val platforms: Set<String> get() = namesByPlatform.keys

    fun knownNames(platformSlug: String): List<String> =
        namesByPlatform[PlatformDefinitions.getCanonicalSlug(platformSlug)].orEmpty()

    /**
     * Platforms whose firmware list holds [fileName], or, when none does, the platforms holding the
     * name [md5] is known by. [md5] is read only in the second case.
     */
    fun candidatePlatforms(fileName: String, md5: () -> String?): Set<String> {
        val byName = platformsListing(fileName)
        if (byName.isNotEmpty()) return byName
        val contentName = BiosPathRegistry.knownNameForMd5(md5()) ?: return emptySet()
        return platformsListing(contentName)
    }

    fun verdict(
        platformSlug: String,
        fileName: String,
        placement: LocalBiosPlacement,
        md5: () -> String?
    ): LocalBiosVerdict {
        val canonical = PlatformDefinitions.getCanonicalSlug(platformSlug)
        val names = namesByPlatform[canonical] ?: return LocalBiosVerdict.NoMatch
        val named = names.firstOrNull { it.equals(fileName, ignoreCase = true) }
        val loose = placement == LocalBiosPlacement.LOOSE_IN_PLATFORM_FOLDER
        if (named == null && loose) return LocalBiosVerdict.NoMatch
        if (named != null && !isCheckedByContent(named)) {
            return if (loose) LocalBiosVerdict.NoMatch else LocalBiosVerdict.Unverified(named)
        }

        val digest = md5()?.lowercase()
        val byContent = BiosPathRegistry.knownNameForMd5(digest)
            ?.let { contentName -> names.firstOrNull { it.equals(contentName, ignoreCase = true) } }
        return when {
            byContent != null -> LocalBiosVerdict.Verified(byContent)
            named != null && digest != null -> LocalBiosVerdict.WrongVersion(named, digest)
            named != null -> LocalBiosVerdict.NoMatch
            placement == LocalBiosPlacement.PLATFORM_BIOS_FOLDER &&
                BiosPathRegistry.getBuiltinPlatformBiosDir(canonical) != null ->
                LocalBiosVerdict.Unverified(fileName)
            else -> LocalBiosVerdict.NoMatch
        }
    }

    private fun platformsListing(fileName: String): Set<String> =
        namesByPlatform.filterValues { names -> names.any { it.equals(fileName, ignoreCase = true) } }.keys

    private fun isCheckedByContent(fileName: String): Boolean =
        BiosPathRegistry.knownMd5sFor(fileName).isNotEmpty() &&
            !fileName.endsWith(ZIP_SUFFIX, ignoreCase = true) &&
            PER_CONSOLE_DUMPS.none { it.equals(fileName, ignoreCase = true) }

    companion object {
        private const val ZIP_SUFFIX = ".zip"
        private val PER_CONSOLE_DUMPS = setOf("firmware.bin", "dsi_firmware.bin", "dsi_nand.bin")

        fun fromRegistry(): LocalBiosCatalog = LocalBiosCatalog(LibretroCoreRegistry.getAllCores())
    }
}
