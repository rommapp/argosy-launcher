package com.nendo.argosy.ui.screens.common

import com.nendo.argosy.data.emulator.ActiveSession
import com.nendo.argosy.data.emulator.GameLauncher
import com.nendo.argosy.data.emulator.LaunchProgressTracker
import com.nendo.argosy.data.emulator.PlaySessionTracker
import com.nendo.argosy.data.emulator.SessionEndResult
import com.nendo.argosy.domain.model.LaunchStep
import com.nendo.argosy.domain.model.SyncProgress
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.merge
import javax.inject.Inject

/**
 * Ends the session a launch finds running, with its save and any conflict question, before the
 * launch reads or syncs a save.
 */
class RunningSessionEnd @Inject constructor(
    private val sessionEndCoordinator: SessionEndCoordinator,
    private val playSessionTracker: PlaySessionTracker,
    private val launchProgressTracker: LaunchProgressTracker,
    private val backgroundGameLaunch: BackgroundGameLaunch,
    private val gameLauncher: GameLauncher
) {
    val running: Flow<Boolean> = combine(
        sessionEndCoordinator.sessionEndRunning,
        playSessionTracker.sessionEnding
    ) { coordinating, ending -> coordinating || ending }

    val isRunning: Boolean
        get() = sessionEndCoordinator.sessionEndRunning.value || playSessionTracker.sessionEnding.value

    val isSyncing: Boolean get() = sessionEndCoordinator.syncOverlayState.value != null

    /**
     * Waits while the last session still saves or asks about a conflict. False when the launch
     * can't go on.
     */
    suspend fun awaitLast(ticket: LaunchProgressTracker.Ticket, channelName: String?): Boolean {
        if (!isRunning && playSessionTracker.pendingSessionConflict.value == null) return true
        ticket.step(LaunchStep.Save(SyncProgress.PreLaunch.CheckingSave(channelName)))
        combine(
            running,
            playSessionTracker.pendingSessionConflict,
            launchProgressTracker.progress
        ) { running, conflict, shown ->
            (!running && conflict == null) || shown == null
        }.first { it }
        return !ticket.isCancelled && !isSyncing
    }

    /**
     * Ends [session] and stops its emulator unless it is kept alive. Returns the package it stopped.
     */
    suspend fun evictReturningStopped(session: ActiveSession, endBehindSwitch: Boolean = false): String? {
        if (session.isStream) {
            playSessionTracker.endSession()
            return null
        }
        if (endBehindSwitch && backgroundGameLaunch.keepsAlive(session.emulatorPackage)) {
            endBehindSwitch(session)
            backgroundGameLaunch.remember(session)
            return null
        }
        endAndAwaitConflictAnswer()
        if (backgroundGameLaunch.keepsAlive(session.emulatorPackage)) {
            backgroundGameLaunch.remember(session)
            return null
        }
        gameLauncher.forceStopEmulator(session.emulatorPackage)
        delay(EMULATOR_KILL_DELAY_MS)
        return session.emulatorPackage
    }

    private suspend fun endBehindSwitch(session: ActiveSession) {
        val ending = playSessionTracker.endSessionInBackground()
        merge(
            playSessionTracker.activeSession.filter { it == null || it.startTime != session.startTime }.map { },
            flow { ending.join(); emit(Unit) }
        ).first()
    }

    suspend fun endAndAwaitConflictAnswer(): SessionEndResult {
        val result = playSessionTracker.endSession()
        playSessionTracker.pendingSessionConflict.first { it == null }
        return result
    }

    companion object {
        const val EMULATOR_KILL_DELAY_MS = 500L
    }
}
