package com.nendo.argosy.data.emulator

import com.nendo.argosy.data.repository.ActiveSaveRepository
import com.nendo.argosy.data.sync.SaveVersion
import com.nendo.argosy.data.sync.SaveVersionKeys
import com.nendo.argosy.data.sync.VersionFile
import com.nendo.argosy.data.sync.VersionFileResolver
import com.nendo.argosy.data.sync.snapshot.SnapshotSyncRouter
import dagger.Lazy
import javax.inject.Inject
import javax.inject.Singleton

/**
 * The version a play session runs, by the session's game and `game_files` row, along with its file
 * and the channel its saves belong to. A null row is the main file.
 */
@Singleton
class SessionVersions @Inject constructor(
    private val saveVersionKeys: SaveVersionKeys,
    private val versionFiles: VersionFileResolver,
    private val activeSaveRepository: ActiveSaveRepository,
    private val snapshotRouter: Lazy<SnapshotSyncRouter>
) {
    suspend fun versionOf(gameId: Long, variantFileId: Long?): SaveVersion =
        saveVersionKeys.versionOfSession(gameId, variantFileId)

    suspend fun fileOf(gameId: Long, variantFileId: Long?): VersionFile? =
        versionFiles.resolve(versionOf(gameId, variantFileId))

    /**
     * The channel of the save the session resumed from.
     */
    suspend fun resumedChannel(gameId: Long, variantFileId: Long?, isHardcore: Boolean): String? {
        val version = versionOf(gameId, variantFileId)
        return snapshotRouter.get().sessionChannel(version, isHardcore, activeSaveRepository.getActiveRow(version)?.channelName)
    }

    /**
     * The channel saves made during the session go to, a chosen slot that is still empty included.
     */
    suspend fun liveChannel(gameId: Long, variantFileId: Long?, isHardcore: Boolean): String? {
        val version = versionOf(gameId, variantFileId)
        return snapshotRouter.get().sessionChannel(version, isHardcore, activeSaveRepository.getActiveChannel(version))
    }
}
