package com.nendo.argosy.ui.components.launch

import androidx.compose.ui.geometry.Rect
import com.nendo.argosy.domain.model.LaunchPhase
import com.nendo.argosy.domain.model.LaunchProgress
import com.nendo.argosy.domain.model.LaunchStep
import com.nendo.argosy.domain.model.phase
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import javax.inject.Inject
import javax.inject.Singleton

/**
 * The art a surface shows for the game it would launch, and where: [bounds] in root coordinates of
 * the window on [displayId]. The offering surface grows this art to full screen while that game's
 * launch runs.
 */
data class LaunchHeroOrigin(
    val gameId: Long,
    val displayId: Int,
    val bounds: Rect,
    val artPath: String,
    val artIsScreenshot: Boolean
)

/**
 * A launch growing [origin] on its offering surface. [handedOff] once the launch has asked for
 * its game screen.
 */
data class LaunchHeroTakeover(
    val origin: LaunchHeroOrigin,
    val handedOff: Boolean
)

/**
 * The [LaunchHeroOrigin] the visible surface currently offers, or null when none does, and the
 * [LaunchHeroTakeover] the launch overlay has engaged from it.
 */
@Singleton
class LaunchHeroOrigins @Inject constructor() {
    private val _origin = MutableStateFlow<LaunchHeroOrigin?>(null)
    val origin: StateFlow<LaunchHeroOrigin?> = _origin.asStateFlow()

    private val _takeover = MutableStateFlow<LaunchHeroTakeover?>(null)
    val takeover: StateFlow<LaunchHeroTakeover?> = _takeover.asStateFlow()

    fun offer(origin: LaunchHeroOrigin?) {
        _origin.value = origin
    }

    fun withdraw(displayId: Int) {
        _origin.update { current -> current?.takeUnless { it.displayId == displayId } }
    }

    fun engage(takeover: LaunchHeroTakeover) {
        _takeover.value = takeover
    }

    fun release(displayId: Int) {
        _takeover.update { current -> current?.takeUnless { it.origin.displayId == displayId } }
    }
}

/**
 * The origin to grow for a launch of [gameId] drawn on [displayId], when the game opens there.
 */
fun heroOriginFor(origin: LaunchHeroOrigin?, gameId: Long?, displayId: Int, gameOpensHere: Boolean): LaunchHeroOrigin? =
    origin?.takeIf { gameOpensHere && gameId != null && it.gameId == gameId && it.displayId == displayId }

/**
 * The takeover [progress] runs from [origin], null while either is absent.
 */
fun launchHeroTakeover(origin: LaunchHeroOrigin?, progress: LaunchProgress?): LaunchHeroTakeover? {
    if (origin == null || progress == null) return null
    return LaunchHeroTakeover(origin, handedOff = progress.step.phase == LaunchPhase.LAUNCHING)
}

/**
 * Whether the launch overlay shows its content for [step]. Over a surface's takeover it waits for
 * the art to finish growing, unless [step] asks the player something.
 */
fun launchContentRevealed(overTakeover: Boolean, takeoverExpanded: Boolean, step: LaunchStep): Boolean =
    !overTakeover || takeoverExpanded || step.phase == LaunchPhase.QUESTION
