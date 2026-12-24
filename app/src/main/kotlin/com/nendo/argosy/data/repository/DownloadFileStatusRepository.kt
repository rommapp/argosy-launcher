package com.nendo.argosy.data.repository

import com.nendo.argosy.data.local.dao.GameDao
import com.nendo.argosy.data.local.entity.GameEntity
import com.nendo.argosy.data.model.GameSource
import com.nendo.argosy.data.storage.FileAccessLayer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.shareIn
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

private const val DOWNLOAD_COMPLETE_MARKER = ".download_complete"

private const val SHARE_IDLE_MS = 5_000L

/**
 * Single source of truth for "is this game's payload present on disk." Routes every
 * filesystem probe through [FileAccessLayer] and forces the IO onto [Dispatchers.IO]
 * so callers can invoke from arbitrary contexts (ViewModels, observers) without
 * blocking the main thread. Every answer is one-shot rather than a hot stream.
 */
@Singleton
class DownloadFileStatusRepository @Inject constructor(
    private val fileAccessLayer: FileAccessLayer,
    private val gameDao: GameDao
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val otherVersionGames by lazy {
        gameDao.observeOtherVersionGameIds()
            .map { it.toSet() }
            .shareIn(scope, SharingStarted.WhileSubscribed(SHARE_IDLE_MS, replayExpirationMillis = 0), replay = 1)
    }

    /**
     * The games whose main file is not on the device while another version is.
     */
    suspend fun otherVersionGameIds(): Set<Long> = otherVersionGames.first()

    suspend fun hasOtherVersion(gameId: Long): Boolean = gameId in otherVersionGameIds()

    suspend fun pathExists(localPath: String?): Boolean {
        if (localPath.isNullOrBlank()) return false
        return withContext(Dispatchers.IO) { fileAccessLayer.exists(localPath) }
    }

    suspend fun isDownloadComplete(localPath: String?): Boolean {
        if (localPath.isNullOrBlank()) return false
        return withContext(Dispatchers.IO) {
            fileAccessLayer.exists(joinMarker(localPath, DOWNLOAD_COMPLETE_MARKER))
        }
    }

    /**
     * Whether a game's content is actually present, as opposed to merely known about.
     *
     * Steam is the trap: `source == STEAM` means the account owns it, not that it is
     * installed. A credentials sync writes every owned title with no `localPath` and
     * `steamLauncher = "native"`, which is the unspecified sentinel rather than a real
     * launcher, so [GameEntity.isExternallyManaged] is the test - never a null check on
     * `steamLauncher`. Anything asking "can the user play this right now" belongs here
     * so the answer cannot drift between screens.
     */
    suspend fun isContentAvailable(game: GameEntity): Boolean = when {
        game.source == GameSource.ANDROID_APP -> true
        game.steamAppId != null -> isSteamInstalled(game.isExternallyManaged, game.localPath)
        game.isExternallyManaged -> true
        game.playableInPeanuts -> true
        game.localPath != null -> pathExists(game.localPath)
        else -> hasOtherVersion(game.id)
    }

    /**
     * Whether a Steam game can be played: handed to another launcher, or carrying the completion
     * marker under its install path. The path column alone does not answer it. A download in
     * flight has a path and no marker, and an install removed behind the app's back keeps its
     * path until a validation pass clears it. Every tile and every home ordering reads this.
     */
    suspend fun isSteamInstalled(isExternallyManaged: Boolean, localPath: String?): Boolean =
        isExternallyManaged || isDownloadComplete(localPath)

    private fun joinMarker(localPath: String, marker: String): String =
        "${localPath.trimEnd('/')}/$marker"
}
