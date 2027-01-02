package com.nendo.argosy.libretro

import com.nendo.argosy.data.local.dao.CoreVersionDao
import com.nendo.argosy.util.Logger
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import java.time.Instant
import javax.inject.Inject

data class CoreCheckResult(val checked: Int, val updates: Int, val unanswered: Int, val damaged: Int)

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

    /**
     * Looks for a newer build of every downloaded core and for files that changed on disk.
     */
    suspend fun checkAll(): CoreCheckResult = coroutineScope {
        val slots = Semaphore(AT_ONCE)
        val answers = coreManager.getDownloadedCores().map { core ->
            async {
                slots.withPermit { (coreManager.verifyDownloadedCore(core) == false) to hasUpdate(core) }
            }
        }.awaitAll()
        CoreCheckResult(
            checked = answers.size,
            updates = answers.count { (_, update) -> update == true },
            unanswered = answers.count { (_, update) -> update == null },
            damaged = answers.count { (damaged, _) -> damaged }
        )
    }

    private companion object {
        const val TAG = "CoreUpdateCheck"
        const val AT_ONCE = 4
    }
}
