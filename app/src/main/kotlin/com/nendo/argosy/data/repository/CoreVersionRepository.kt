package com.nendo.argosy.data.repository

import com.nendo.argosy.data.local.dao.CoreVersionDao
import com.nendo.argosy.data.preferences.BuiltinEmulatorPreferencesRepository
import com.nendo.argosy.libretro.LibretroCoreManager
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class CoreVersionRepository @Inject constructor(
    private val coreVersionDao: CoreVersionDao,
    private val builtinPrefs: BuiltinEmulatorPreferencesRepository
) {
    /**
     * How many downloaded cores have an update to install. Zero while the built-in emulator is
     * turned off.
     */
    fun observeUpdateCount(): Flow<Int> =
        combine(
            coreVersionDao.observeWithUpdatesAvailable(),
            builtinPrefs.isBuiltinLibretroEnabled()
        ) { rows, enabled ->
            if (enabled) rows.count { LibretroCoreManager.pendingUpdateOf(it) != null } else 0
        }.distinctUntilChanged()

    /**
     * The buildbot stamp of the downloaded build of [coreId], or null when no build was
     * downloaded.
     */
    suspend fun installedBuild(coreId: String): String? =
        coreVersionDao.getByCoreId(coreId)?.installedVersion
}
