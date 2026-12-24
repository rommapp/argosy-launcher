package com.nendo.argosy.ui.screens.common

import com.nendo.argosy.data.emulator.LaunchOrigin
import com.nendo.argosy.data.emulator.LaunchResult
import com.nendo.argosy.libretro.LaunchMode

/**
 * One launch of one game, carried unchanged from the press through any disc, version or memory card
 * question to the game window. A null [launchMode] lets the game's save decide.
 */
data class LaunchRequest(
    val start: GameStart,
    val origin: LaunchOrigin = LaunchOrigin.INTERNAL,
    val launchMode: LaunchMode? = null,
    val discId: Long? = null,
    val channelName: String? = null,
    val version: LaunchVersion = LaunchVersion.Active
) {
    val gameId: Long get() = start.gameId
}

/**
 * What the screen that asked for a launch hears back. [onProblem] gets a result that stopped the
 * launch and returns true when the screen answered it, false to show the error. [onFailed] runs
 * once when no game opens.
 */
class LaunchCallbacks(
    val onProblem: (LaunchResult) -> Boolean = { false },
    val onFailed: () -> Unit = {}
)
