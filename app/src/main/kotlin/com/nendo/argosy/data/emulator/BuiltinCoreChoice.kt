package com.nendo.argosy.data.emulator

import com.nendo.argosy.data.local.dao.EmulatorConfigDao
import com.nendo.argosy.data.preferences.BuiltinEmulatorPreferencesRepository
import javax.inject.Inject

data class CorePlatform(val id: Long, val slug: String)

/**
 * The core the player picked for a whole platform.
 */
class BuiltinCoreChoice @Inject constructor(
    private val preferences: BuiltinEmulatorPreferencesRepository,
    private val emulatorConfigDao: EmulatorConfigDao
) {
    suspend fun use(platform: CorePlatform, coreId: String) {
        preferences.setBuiltinCoreForPlatform(platform.slug, coreId)
        clearPlatformConfig(platform) { true }
    }

    suspend fun reset(platform: CorePlatform) {
        preferences.setBuiltinCoreForPlatform(platform.slug, null)
        clearPlatformConfig(platform) { true }
    }

    /**
     * Takes back every platform pick of [coreId]. Picks made for single games stay.
     */
    suspend fun forget(coreId: String, platforms: List<CorePlatform>) {
        preferences.removeBuiltinCoreSelectionsByCore(coreId)
        platforms.forEach { platform -> clearPlatformConfig(platform) { it == coreId } }
    }

    private suspend fun clearPlatformConfig(platform: CorePlatform, matches: (String) -> Boolean) {
        val config = emulatorConfigDao.getDefaultForPlatform(platform.id) ?: return
        val coreName = config.coreName ?: return
        if (config.packageName == EmulatorRegistry.BUILTIN_PACKAGE && matches(coreName)) {
            emulatorConfigDao.updateCoreNameForPlatform(platform.id, null)
        }
    }
}
