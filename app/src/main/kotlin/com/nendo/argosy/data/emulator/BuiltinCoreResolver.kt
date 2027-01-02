package com.nendo.argosy.data.emulator

import com.nendo.argosy.data.local.dao.EmulatorConfigDao
import com.nendo.argosy.data.platform.PlatformDefinitions
import com.nendo.argosy.data.preferences.BuiltinEmulatorPreferencesRepository
import com.nendo.argosy.libretro.InstalledCores
import com.nendo.argosy.libretro.LibretroCoreRegistry
import kotlinx.coroutines.flow.first
import javax.inject.Inject
import javax.inject.Singleton

/**
 * The core the built-in emulator loads: the game's own, then the platform's, then the Manage Cores
 * pick, then the registry default or an installed core of the platform when the default isn't there.
 * A choice that isn't registered for the platform is reported as rejected.
 */
@Singleton
class BuiltinCoreResolver @Inject constructor(
    private val emulatorConfigDao: EmulatorConfigDao,
    private val builtinPreferences: BuiltinEmulatorPreferencesRepository,
    private val biosFiles: BuiltinBiosFiles,
    private val installedCores: InstalledCores
) {
    /**
     * [isPicked] is true when the player chose the core for the game or the platform.
     */
    data class Resolution(
        val coreId: String?,
        val rejectedCoreId: String? = null,
        val isPicked: Boolean = false
    )

    suspend fun resolve(gameId: Long?, platformId: Long, platformSlug: String): Resolution {
        val validCoreIds = LibretroCoreRegistry.getCoresForPlatform(platformSlug)
            .map { it.coreId }
            .toSet()
        var rejected: String? = null

        fun accept(coreId: String?): String? {
            if (coreId.isNullOrBlank()) return null
            if (coreId !in validCoreIds) {
                if (rejected == null) rejected = coreId
                return null
            }
            return coreId
        }

        if (gameId != null) {
            accept(emulatorConfigDao.getByGameId(gameId)?.coreName)
                ?.let { return Resolution(it, rejected, isPicked = true) }
        }
        accept(emulatorConfigDao.getDefaultForPlatform(platformId)?.coreName)
            ?.let { return Resolution(it, rejected, isPicked = true) }
        accept(builtinPreferences.getBuiltinCoreSelections().first()[platformSlug])
            ?.let { return Resolution(it, rejected, isPicked = true) }

        return Resolution(unpickedCoreFor(platformSlug)?.coreId, rejected)
    }

    suspend fun resolveCoreId(gameId: Long?, platformId: Long, platformSlug: String): String? =
        resolve(gameId, platformId, platformSlug).coreId

    /**
     * The core Argosy recommends for the platform with the BIOS files at hand.
     */
    suspend fun defaultCoreFor(platformSlug: String): LibretroCoreRegistry.CoreInfo? {
        val default = LibretroCoreRegistry.getDefaultCoreForPlatform(platformSlug) ?: return null
        val fallbackId = default.biosFallbackCoreId ?: return default
        if (biosFiles.hasAny(platformSlug, default.requiresBios)) return default
        return LibretroCoreRegistry.getCoreById(fallbackId) ?: default
    }

    private suspend fun unpickedCoreFor(platformSlug: String): LibretroCoreRegistry.CoreInfo? {
        val default = defaultCoreFor(platformSlug) ?: return null
        if (installedCores.has(default.coreId)) return default
        val usable = installedCores.usableIds()
        val canonical = PlatformDefinitions.getCanonicalSlug(platformSlug)
        return LibretroCoreRegistry.getCoresForPlatform(platformSlug)
            .filter { it.coreId in usable }
            .sortedBy { canonical in it.nonDefaultPlatforms }
            .firstOrNull { biosFiles.missingFor(platformSlug, it) == null }
            ?: default
    }
}
