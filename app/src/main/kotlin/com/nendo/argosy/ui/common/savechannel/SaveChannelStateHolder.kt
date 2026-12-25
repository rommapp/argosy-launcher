package com.nendo.argosy.ui.common.savechannel

import com.nendo.argosy.data.remote.romm.RomMSnapshot
import com.nendo.argosy.data.sync.SaveVersion
import com.nendo.argosy.data.sync.SaveVersionKeys
import com.nendo.argosy.data.sync.snapshot.SnapshotLibrary
import com.nendo.argosy.domain.model.UnifiedSaveEntry
import com.nendo.argosy.ui.screens.gamedetail.components.SaveStatusEvent
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class SaveChannelStateHolder @Inject constructor() {
    val state = MutableStateFlow(SaveChannelState())

    /**
     * The version of the game on screen, whose saves and states every action here applies to.
     */
    var currentVersion: SaveVersion = SaveVersionKeys.mainOf(gameId = 0)
    val currentGameId: Long get() = currentVersion.gameId
    var loadJob: Job? = null
    var rawEntries: List<UnifiedSaveEntry> = emptyList()
    var pendingSaveStatusChanged: ((SaveStatusEvent) -> Unit)? = null
    val snapshotLibrary = MutableStateFlow<SnapshotLibrary?>(null)
    val snapshotHistories = MutableStateFlow<Map<String, List<RomMSnapshot>>>(emptyMap())

    /**
     * Save status changes made away from the game detail screen, for the game detail screen to
     * apply when it is next on top.
     */
    val saveStatusEvents = MutableSharedFlow<SaveStatusEvent>(extraBufferCapacity = 1)

    private val gamesInAction = MutableStateFlow<List<Long>>(emptyList())

    /**
     * Whether an action on the saves of the game on screen is running, in either saves view.
     */
    val isSaveActionRunning: Boolean
        get() = state.value.snapshot?.isBusy == true || currentGameId in gamesInAction.value

    /**
     * Counts [action] as running for [gameId] until it returns, fails or is cancelled.
     */
    suspend fun whileActing(gameId: Long, action: suspend () -> Unit) {
        gamesInAction.update { it + gameId }
        try {
            action()
        } finally {
            gamesInAction.update { it - gameId }
        }
    }
}
