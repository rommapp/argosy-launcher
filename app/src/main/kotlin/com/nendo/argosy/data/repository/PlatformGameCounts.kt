package com.nendo.argosy.data.repository

import com.nendo.argosy.data.local.dao.GameDao
import com.nendo.argosy.data.local.dao.PlatformDao
import com.nendo.argosy.data.preferences.SyncPreferencesRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class PlatformGameCounts @Inject constructor(
    private val gameDao: GameDao,
    private val platformDao: PlatformDao,
    private val syncPreferencesRepository: SyncPreferencesRepository
) {
    suspend fun refresh(platformIds: Collection<Long>) {
        if (platformIds.isEmpty()) return
        withContext(Dispatchers.IO) {
            val ownerUserId = syncPreferencesRepository.getRommUserId()
            platformIds.distinct().forEach { platformId ->
                platformDao.updateGameCount(platformId, gameDao.countByPlatform(platformId, ownerUserId))
            }
        }
    }
}
