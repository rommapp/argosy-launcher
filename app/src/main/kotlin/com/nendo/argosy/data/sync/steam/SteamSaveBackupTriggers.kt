package com.nendo.argosy.data.sync.steam

import com.nendo.argosy.data.emulator.ActiveSession
import com.nendo.argosy.data.emulator.PlaySessionTracker
import com.nendo.argosy.data.local.dao.GameDao
import com.nendo.argosy.data.local.entity.GameEntity
import com.nendo.argosy.data.model.GameSource
import com.nendo.argosy.data.remote.romm.RomMSteamBinding
import com.nendo.argosy.util.SafeCoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChangedBy
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Starts Steam Cloud backups for Steam games with a RomM record, none of which a launch or a
 * session waits on: one [LAUNCH_DELAY_MS] after launch and one when the session ends.
 */
@Singleton
class SteamSaveBackupTriggers @Inject constructor(
    private val gameDao: GameDao,
    private val binding: RomMSteamBinding,
    private val backupService: SteamSaveBackupService,
    private val playSessionTracker: PlaySessionTracker
) {
    private val scope = SafeCoroutineScope(Dispatchers.IO, "SteamSaveBackupTriggers")

    fun start() {
        scope.launch { watch(playSessionTracker.activeSession) }
    }

    fun onLaunch(game: GameEntity) {
        if (game.source != GameSource.STEAM) return
        scope.launch { backUpAfterLaunch(game.id) }
    }

    internal suspend fun backUpAfterLaunch(gameId: Long) {
        delay(LAUNCH_DELAY_MS)
        backupService.backup(gameId, SteamBackupTrigger.LAUNCH)
    }

    internal suspend fun watch(sessions: Flow<ActiveSession?>) = coroutineScope {
        var runningGameId: Long? = null
        sessions.distinctUntilChangedBy { it?.startTime }.collect { session ->
            runningGameId?.let { ended ->
                launch { backupService.backup(ended, SteamBackupTrigger.SESSION_END) }
            }
            runningGameId = session?.gameId?.takeIf { isBackedUp(it) }
        }
    }

    private suspend fun isBackedUp(gameId: Long): Boolean =
        gameDao.getById(gameId)?.let { binding.recordFor(it) } != null

    companion object {
        const val LAUNCH_DELAY_MS = 15_000L
    }
}
