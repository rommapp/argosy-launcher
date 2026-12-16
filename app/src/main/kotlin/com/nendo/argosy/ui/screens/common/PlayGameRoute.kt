package com.nendo.argosy.ui.screens.common

/**
 * Starts a game through its details page. A display id starts it on that screen, and null starts it
 * on the screen the game is set to.
 */
fun interface PlayGameRoute {
    fun play(gameId: Long, displayId: Int?)

    operator fun invoke(gameId: Long) = play(gameId, null)
}
