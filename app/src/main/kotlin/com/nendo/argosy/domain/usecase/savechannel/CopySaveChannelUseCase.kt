package com.nendo.argosy.domain.usecase.savechannel

import com.nendo.argosy.data.repository.SaveCacheManager
import com.nendo.argosy.data.repository.SaveSyncRepository
import com.nendo.argosy.data.sync.SaveVersion
import javax.inject.Inject

class CopySaveChannelUseCase @Inject constructor(
    private val saveCacheManager: SaveCacheManager,
    private val saveSyncRepository: SaveSyncRepository
) {
    suspend operator fun invoke(
        version: SaveVersion,
        targetChannel: String,
        localCacheId: Long?,
        serverSaveId: Long?,
        emulatorId: String?
    ): Boolean = when {
        localCacheId != null -> saveCacheManager.copyToChannel(localCacheId, targetChannel) != null
        serverSaveId != null ->
            saveSyncRepository.downloadSaveAsChannel(version, serverSaveId, targetChannel, emulatorId)
        else -> false
    }
}
