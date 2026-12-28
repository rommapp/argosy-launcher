package com.nendo.argosy.libretro

import com.nendo.argosy.data.local.dao.CoreVersionDao
import com.nendo.argosy.util.Logger
import java.time.Instant
import javax.inject.Inject

/**
 * Asks where a core comes from whether there is a newer build than the installed one.
 */
class CoreUpdateCheck @Inject constructor(
    private val coreManager: LibretroCoreManager,
    private val coreVersionDao: CoreVersionDao
) {
    /**
     * Whether [coreInfo] has an update, which is also remembered. Null when its source couldn't be
     * asked.
     */
    suspend fun hasUpdate(coreInfo: LibretroCoreRegistry.CoreInfo): Boolean? {
        val latest = coreManager.latestVersion(coreInfo)
        if (latest == null) {
            Logger.warn(TAG, "Failed to check version for ${coreInfo.displayName}")
            return null
        }
        val existing = coreVersionDao.getByCoreId(coreInfo.coreId)
        val hasUpdate = LibretroCoreManager.isUpdateAvailable(existing?.installedVersion, latest, existing?.blockedVersion)
        if (hasUpdate) Logger.info(TAG, "Update available for ${coreInfo.displayName}: ${existing?.installedVersion} -> $latest")
        coreVersionDao.updateVersionCheck(coreInfo.coreId, latest, checkedAt = Instant.now(), updateAvailable = hasUpdate)
        return hasUpdate
    }

    private companion object {
        const val TAG = "CoreUpdateCheck"
    }
}
