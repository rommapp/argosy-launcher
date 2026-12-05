package com.nendo.argosy.data.sync.steam

import com.nendo.argosy.data.emulator.ActiveSession
import com.nendo.argosy.data.emulator.PlaySessionTracker
import com.nendo.argosy.data.local.dao.GameDao
import com.nendo.argosy.data.local.entity.GameEntity
import com.nendo.argosy.data.model.GameSource
import com.nendo.argosy.data.remote.romm.RomMSteamBinding
import com.nendo.argosy.util.SafeCoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChangedBy
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Starts Steam Cloud backups for Steam games with a RomM record, none of which a launch or a
 * session waits on: one at launch, one [MID_SESSION_DELAY_MS] into the session unless it ends
 * first, one when the session ends and one [AFTER_SESSION_DELAY_MS] after that.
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
        scope.launch { backupService.backup(game.id, SteamBackupTrigger.PRELAUNCH) }
    }

    private class Running(val gameId: Long, val midSession: Job)

    internal suspend fun watch(sessions: Flow<ActiveSession?>) = coroutineScope {
        var running: Running? = null
        sessions.distinctUntilChangedBy { it?.startTime }.collect { session ->
            running?.let { ended ->
                ended.midSession.cancel()
                launch { backupService.backup(ended.gameId, SteamBackupTrigger.SESSION_END) }
                launch {
                    delay(AFTER_SESSION_DELAY_MS)
                    backupService.backup(ended.gameId, SteamBackupTrigger.AFTER_SESSION)
                }
            }
            running = session?.takeIf { isBackedUp(it.gameId) }?.let { started ->
                Running(
                    started.gameId,
                    launch {
                        delay(MID_SESSION_DELAY_MS)
                        backupService.backup(started.gameId, SteamBackupTrigger.MID_SESSION)
                    }
                )
            }
        }
    }

    private suspend fun isBackedUp(gameId: Long): Boolean =
        gameDao.getById(gameId)?.let { binding.recordFor(it) } != null

    companion object {
        const val MID_SESSION_DELAY_MS = 2 * 60 * 1000L
        const val AFTER_SESSION_DELAY_MS = 5 * 60 * 1000L
    }
}
