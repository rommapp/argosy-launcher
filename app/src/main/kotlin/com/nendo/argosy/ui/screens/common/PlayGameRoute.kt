package com.nendo.argosy.ui.screens.common

/**
 * A start asked for on a game list. A [displayId] starts the game on that screen, and null starts
 * it on the screen the game is set to. [allowStream] is false when the player chose to download,
 * which holds even where streaming comes first.
 */
data class GamePlayRequest(
    val gameId: Long,
    val displayId: Int? = null,
    val allowStream: Boolean = true
)

/**
 * Starts a game through its details page.
 */
fun interface PlayGameRoute {
    fun start(request: GamePlayRequest)

    operator fun invoke(gameId: Long) = start(GamePlayRequest(gameId))
}
