package com.nendo.argosy.data.sync

import com.nendo.argosy.data.emulator.EmulatorResolver
import com.nendo.argosy.data.local.entity.GameEntity
import com.nendo.argosy.data.preferences.SessionPreferencesRepository
import com.nendo.argosy.data.sync.snapshot.SnapshotSyncRouter
import dagger.Lazy
import kotlinx.coroutines.flow.first
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Whether background sync may work on the saves of one version right now.
 */
@Singleton
class VersionWork @Inject constructor(
    private val versionFiles: VersionFileResolver,
    private val saveVersionKeys: SaveVersionKeys,
    private val sharedSaves: SharedVersionSaves,
    private val emulatorResolver: EmulatorResolver,
    private val sessionPreferences: SessionPreferencesRepository,
    private val snapshotRouter: Lazy<SnapshotSyncRouter>
) {
    /**
     * Whether [version] is being played, or a version that keeps its save in the same place is.
     */
    suspend fun isHeldByPlay(version: SaveVersion): Boolean {
        val session = sessionPreferences.activeSessionFlow.first()?.takeIf { it.gameId == version.gameId } ?: return false
        val played = saveVersionKeys.versionOfSession(session.gameId, session.variantFileId)
        if (versionFiles.areSame(played, version)) return true
        val game = versionFiles.resolve(played)?.game ?: return true
        val emulatorId = emulatorResolver.getEmulatorIdForGame(game.id, game.platformId, game.platformSlug) ?: return true
        return sharedSaves.sharingWith(played, emulatorId).any { versionFiles.areSame(it, version) }
    }

    /**
     * Whether RomM has a place for [version]'s saves. A server without snapshots only has one for the
     * main file, and so does an upload that never goes as a snapshot ([takesSnapshots] false).
     */
    suspend fun hasPlaceOnServer(version: SaveVersion, takesSnapshots: Boolean): Boolean {
        if (versionFiles.olderEndpointsCarry(version)) return true
        return takesSnapshots && snapshotRouter.get().handles(version) && versionFiles.resolve(version) != null
    }

    suspend fun isOnDevice(version: SaveVersion): Boolean = versionFiles.resolve(version)?.game?.runsOnThisDevice == true

    suspend fun isAnyVersionOnDevice(game: GameEntity): Boolean =
        game.runsOnThisDevice || versionFiles.downloadedVersions(game.id).isNotEmpty()

    /**
     * Whether the save on this device where [version] keeps its own is not another version's.
     */
    suspend fun ownsSaveOnDevice(version: SaveVersion, emulatorId: String): Boolean = sharedSaves.ownsSave(version, emulatorId)
}
