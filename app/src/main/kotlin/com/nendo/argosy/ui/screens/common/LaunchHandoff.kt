package com.nendo.argosy.ui.screens.common

import android.content.Intent
import com.nendo.argosy.core.input.SoundType
import com.nendo.argosy.data.cache.ImageCacheManager
import com.nendo.argosy.data.emulator.EXTRA_ALREADY_LAUNCHED
import com.nendo.argosy.data.emulator.ExternalSessionStart
import com.nendo.argosy.data.emulator.LaunchProgressTracker
import com.nendo.argosy.data.emulator.PlaySessionTracker
import com.nendo.argosy.data.emulator.startExternal
import com.nendo.argosy.libretro.LibretroActivity
import com.nendo.argosy.ui.common.backdropPath
import com.nendo.argosy.ui.components.launch.LaunchHeroOrigins
import com.nendo.argosy.ui.notification.ExternalLaunchCover
import com.nendo.argosy.ui.input.SoundFeedbackManager
import com.nendo.argosy.ui.theme.generated.ComponentDefaults
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import javax.inject.Inject

/**
 * The last step of a successful launch. Publishes Launching, which starts the veil or the
 * single-screen fade, plays the launch sound, and holds for [holdMs] so the fade has landed
 * before the game's window is requested.
 */
class LaunchHandoff internal constructor(
    private val tracker: LaunchProgressTracker,
    private val soundManager: SoundFeedbackManager,
    private val startRouter: GameStartRouter,
    private val playSessionTracker: PlaySessionTracker,
    private val externalCover: ExternalLaunchCover,
    private val heroOrigins: LaunchHeroOrigins,
    private val holdMs: Long,
    private val backdropOf: (gameId: Long) -> String?
) {

    @Inject constructor(
        tracker: LaunchProgressTracker,
        soundManager: SoundFeedbackManager,
        startRouter: GameStartRouter,
        playSessionTracker: PlaySessionTracker,
        externalCover: ExternalLaunchCover,
        heroOrigins: LaunchHeroOrigins,
        imageCacheManager: ImageCacheManager
    ) : this(
        tracker,
        soundManager,
        startRouter,
        playSessionTracker,
        externalCover,
        heroOrigins,
        ComponentDefaults.LaunchOverlay.veilMs.toLong(),
        { gameId -> imageCacheManager.artFor(gameId)?.backdropPath }
    )

    /**
     * Places [start]'s game, finishes [ticket] as launched and requests [intent]'s window with that
     * placement after the hold, which a game the launch already opened skips, and after the cover
     * over an external emulator is up; [session] starts once
     * the window is requested. A cancelled ticket opens nothing. A failed placement or start, or a cut-short
     * hold, clears Launching at once; a failure also cancels the game's session and reaches [GameStart.onFailure].
     */
    suspend fun handOff(
        ticket: LaunchProgressTracker.Ticket,
        intent: Intent,
        start: GameStart,
        session: ExternalSessionStart?
    ) {
        val request = startRouter.place(start.gameId, intent, start.overrideDisplayId)
        if (ticket.isCancelled) return
        tracker.holdForWindow(ticket)
        val placed = request.getOrElse { return fail(ticket, it, start) }
        val alreadyLaunched = intent.getBooleanExtra(EXTRA_ALREADY_LAUNCHED, false)
        val builtIn = !alreadyLaunched && opensBuiltInGame(intent)
        val covered = !alreadyLaunched && !builtIn && session != null && externalCover.canCover()
        tracker.finish(ticket, launched = true, heldByGame = builtIn || covered)
        soundManager.play(SoundType.LAUNCH_GAME)
        if (!alreadyLaunched) {
            try {
                delay(holdMs)
            } catch (cancelled: CancellationException) {
                tracker.openFailed(ticket)
                throw cancelled
            }
        }
        val backdropPath = heroOrigins.takeover.value?.origin?.takeIf { it.gameId == start.gameId }?.artPath
            ?: backdropOf(start.gameId)
        if (builtIn && backdropPath != null) intent.putExtra(LibretroActivity.EXTRA_LAUNCH_BACKDROP, backdropPath)
        if (covered && session != null) {
            try {
                externalCover.begin(start.gameId, ticket.gameTitle, session.emulatorPackage, backdropPath)
            } catch (cancelled: CancellationException) {
                externalCover.cancel()
                tracker.openFailed(ticket)
                throw cancelled
            }
        }
        val failure = startRouter.startPlaced(placed).exceptionOrNull()
        if (failure == null) {
            session?.let(playSessionTracker::startExternal)
            tracker.windowRequested(ticket)
            return
        }
        if (covered) externalCover.cancel()
        fail(ticket, failure, start)
    }

    private fun opensBuiltInGame(intent: Intent): Boolean {
        val className = intent.component?.className ?: return false
        val builtIn = LibretroActivity::class.java
        return runCatching { builtIn.isAssignableFrom(Class.forName(className, false, builtIn.classLoader)) }
            .getOrDefault(false)
    }

    private fun fail(ticket: LaunchProgressTracker.Ticket, failure: Throwable, start: GameStart) {
        tracker.openFailed(ticket)
        startRouter.cancelSessionOf(start.gameId)
        start.onFailure?.invoke(failure)
    }
}
