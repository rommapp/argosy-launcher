package com.nendo.argosy.libretro.slot

import com.nendo.argosy.data.emulator.EmulatorRegistry
import com.nendo.argosy.data.emulator.LaunchOrigin
import com.nendo.argosy.data.emulator.PlaySessionTracker
import com.nendo.argosy.hardware.PerformanceProfileSession
import com.nendo.argosy.hardware.pad.PadSessionReport
import com.nendo.argosy.hardware.pad.VpadSessionPublisher
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.CoroutineScope
import java.time.Instant

data class SessionStartRequest(
    val gameId: Long,
    val coreName: String?,
    val isHardcore: Boolean,
    val isNewGame: Boolean,
    val isNetplayGuest: Boolean,
    val variantFileId: Long?,
    val origin: LaunchOrigin
)

/**
 * The emulator's line to the play session that Argosy's main process owns. A game in slot 0 holds
 * the tracker directly; a game in a slot process reaches the same tracker over [SlotHostService].
 */
interface GameSessionLink {
    /**
     * The play session's start moved later by the time the screen spent off, as
     * [com.nendo.argosy.data.emulator.PlaySessionTracker.playClockStart] gives it; null without a
     * session.
     */
    val playClockStart: StateFlow<Instant?>
    val saveWrites: Flow<Unit>

    fun startSession(request: SessionStartRequest)
    fun hasActiveSession(): Boolean
    fun onResumed()
    fun onPaused()
    fun onSpectatingChanged(spectating: Boolean)
    fun updateHardcore(gameId: Long, variantFileId: Long?, isHardcore: Boolean)
    fun reportSaveWritten()
    suspend fun cacheForQuit()

    /**
     * Tells Performance Tuning the frame rate [gameId] presents, or null when it sets no bound,
     * so Auto offers no target the game cannot reach.
     */
    fun reportContentFps(gameId: Long, fps: Int?)

    /**
     * Tells Performance Tuning whether [gameId] is paused behind a menu, when its window keeps
     * drawing frames that say nothing about the game.
     */
    fun reportMenuPause(gameId: Long, paused: Boolean)

    /**
     * Tells the main process whether this game holds the screen and the keys, and the mapping of
     * each physical pad, so the pad daemon applies it while the game is in front.
     */
    fun reportPadSession(report: PadSessionReport)

    /**
     * Ends the session when it is still the built-in session of [gameId] running [variantFileId],
     * null for its main file; the session of another game or another version is left alone.
     */
    fun endSessionIfOwned(gameId: Long, variantFileId: Long?, skipSaveSync: Boolean)

    /**
     * Gives the quick panel this game opened the rate it draws at; null clears it.
     */
    fun reportFrameRate(fps: Int?)

    /**
     * Opens [overlay] over [displayId] in the main process. [onClosed] runs once: with false when
     * the overlay cannot open, with true when it closes.
     */
    fun showOverlay(overlay: GameOverlay, displayId: Int, onClosed: (shown: Boolean) -> Unit)

    /**
     * Closes the quick panel at once when this game opened it.
     */
    fun hideQuickPanel()

    fun release()
}

class LocalGameSessionLink(
    private val tracker: PlaySessionTracker,
    private val tuning: PerformanceProfileSession,
    private val scope: CoroutineScope,
    private val calls: ResumedGameCalls,
    private val overlays: () -> GameOverlays,
    private val padSessions: () -> VpadSessionPublisher
) : GameSessionLink {

    override val playClockStart: StateFlow<Instant?> = tracker.playClockStart

    override val saveWrites: Flow<Unit> = tracker.saveWrites

    override fun startSession(request: SessionStartRequest) {
        tracker.startSession(
            gameId = request.gameId,
            emulatorPackage = EmulatorRegistry.BUILTIN_PACKAGE,
            coreName = request.coreName,
            isHardcore = request.isHardcore,
            isNewGame = request.isNewGame,
            isNetplayGuest = request.isNetplayGuest,
            variantFileId = request.variantFileId,
            origin = request.origin
        )
    }

    override fun hasActiveSession(): Boolean = tracker.activeSession.value != null

    override fun onResumed() {
        ResumedGameRouter.claim(this, calls)
        tracker.onBuiltInGameResumed()
    }

    override fun onPaused() {
        ResumedGameRouter.release(this)
        tracker.onBuiltInGamePaused()
    }

    override fun onSpectatingChanged(spectating: Boolean) = tracker.onSpectatingChanged(spectating)

    override fun updateHardcore(gameId: Long, variantFileId: Long?, isHardcore: Boolean) =
        tracker.updateSessionHardcore(gameId, variantFileId, isHardcore)

    override fun reportSaveWritten() = tracker.reportSaveWritten()

    override suspend fun cacheForQuit() = cacheSessionForQuit(tracker)

    override fun reportContentFps(gameId: Long, fps: Int?) {
        scope.launch { tuning.reportContentFps(gameId, fps) }
    }

    override fun reportMenuPause(gameId: Long, paused: Boolean) {
        scope.launch { tuning.reportMenuPause(gameId, paused) }
    }

    override fun reportPadSession(report: PadSessionReport) = padSessions().onSlotReport(LOCAL_SLOT, report)

    override fun endSessionIfOwned(gameId: Long, variantFileId: Long?, skipSaveSync: Boolean) =
        endBuiltInSessionIfOwned(tracker, gameId, variantFileId, skipSaveSync)

    override fun reportFrameRate(fps: Int?) = overlays().reportFrameRate(this, fps)

    override fun showOverlay(overlay: GameOverlay, displayId: Int, onClosed: (shown: Boolean) -> Unit) =
        overlays().show(this, overlay, displayId, onClosed)

    override fun hideQuickPanel() = overlays().onGameGone(this)

    override fun release() {
        ResumedGameRouter.release(this)
        padSessions().onSlotGone(LOCAL_SLOT)
    }

    private companion object {
        const val LOCAL_SLOT = 0
    }
}

internal suspend fun cacheSessionForQuit(tracker: PlaySessionTracker) {
    runCatching { tracker.cacheCurrentSessionForQuit() }
        .onFailure { com.nendo.argosy.util.Logger.warn(LINK_TAG, "Pre-quit save cache failed", it) }
    runCatching { tracker.cacheCurrentSessionStatesForQuit() }
        .onFailure { com.nendo.argosy.util.Logger.warn(LINK_TAG, "Pre-quit state cache failed", it) }
}

internal fun endBuiltInSessionIfOwned(
    tracker: PlaySessionTracker,
    gameId: Long,
    variantFileId: Long?,
    skipSaveSync: Boolean
) {
    val owned = tracker.activeSession.value?.let {
        it.gameId == gameId && it.variantFileId == variantFileId && it.emulatorPackage == EmulatorRegistry.BUILTIN_PACKAGE
    } ?: false
    if (!owned || gameId == -1L) return
    com.nendo.argosy.DualScreenManagerHolder.instance?.onSessionChanged(-1L)
    tracker.endSessionInBackground(skipSaveSync = skipSaveSync)
}

private const val LINK_TAG = "GameSessionLink"
