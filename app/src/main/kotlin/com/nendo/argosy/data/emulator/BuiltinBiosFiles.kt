package com.nendo.argosy.data.emulator

import android.content.Context
import com.nendo.argosy.data.local.dao.FirmwareDao
import com.nendo.argosy.data.local.dao.getDownloadedForPlatformFamily
import com.nendo.argosy.data.platform.PlatformDefinitions
import com.nendo.argosy.libretro.LibretroCoreRegistry
import com.nendo.argosy.util.AppPaths
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import javax.inject.Inject

/**
 * BIOS files a core can't start without. Any one of [names] is enough, and an empty list means any
 * BIOS file of the platform.
 */
data class MissingBios(val names: List<String>)

/**
 * Which BIOS files the built-in emulator has. A file counts when the system directory holds it or the
 * downloaded firmware library holds one that distribution would copy there under that name.
 */
class BuiltinBiosFiles(
    private val firmwareDao: FirmwareDao,
    private val systemDir: File
) {
    @Inject
    constructor(firmwareDao: FirmwareDao, @ApplicationContext context: Context) :
        this(firmwareDao, AppPaths.libretroSystemDir(context.filesDir))

    suspend fun hasAny(platformSlug: String, names: Collection<String>): Boolean {
        val library = firmwareDao.getDownloadedForPlatformFamily(platformSlug)
        val builtinSlug = PlatformDefinitions.getCanonicalSlug(platformSlug)
        val systemPaths = names.mapTo(mutableSetOf()) { BiosPathRegistry.exactSystemFileName(it, builtinSlug) { null } }
        return withContext(Dispatchers.IO) {
            systemPaths.any { File(systemDir, it).isFile } || library.any { firmware ->
                BiosPathRegistry.exactSystemFileName(firmware.fileName, builtinSlug) { firmware.md5Hash } in systemPaths
            }
        }
    }

    /**
     * What [core] still needs before it can start a game of this platform, or null when nothing is
     * missing.
     */
    suspend fun missingFor(platformSlug: String, core: LibretroCoreRegistry.CoreInfo): MissingBios? {
        val platformGroups = BiosPathRegistry.getBuiltinMandatoryBios(platformSlug).orEmpty()
            .map { group -> group.map { it.substringAfterLast('/') } }
        val unmet = (platformGroups + neededByCore[core.coreId].orEmpty()).firstOrNull { !hasAny(platformSlug, it) }
        if (unmet != null) return MissingBios(unmet)
        val folder = BiosPathRegistry.getBuiltinPlatformBiosDir(platformSlug) ?: return null
        return MissingBios(emptyList()).takeUnless { hasFileIn(folder, platformSlug) }
    }

    private suspend fun hasFileIn(folder: String, platformSlug: String): Boolean =
        firmwareDao.getDownloadedForPlatformFamily(platformSlug).isNotEmpty() || withContext(Dispatchers.IO) {
            File(systemDir, folder).listFiles()?.any { it.isFile } == true
        }

    private companion object {
        val neededByCore: Map<String, List<List<String>>> = mapOf(
            "mednafen_psx_hw" to listOf(listOf("scph5500.bin", "scph5501.bin", "scph5502.bin")),
            "mednafen_lynx" to listOf(listOf("lynxboot.img")),
            "freeintv" to listOf(listOf("exec.bin"), listOf("grom.bin")),
            "o2em" to listOf(listOf("o2rom.bin")),
            "neocd" to listOf(LibretroCoreRegistry.getCoreById("neocd")?.requiresBios.orEmpty())
        )
    }
}
