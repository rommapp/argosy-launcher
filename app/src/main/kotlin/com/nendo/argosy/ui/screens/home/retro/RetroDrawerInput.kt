package com.nendo.argosy.ui.screens.home.retro

import com.nendo.argosy.core.input.SoundType
import com.nendo.argosy.ui.input.InputHandler
import com.nendo.argosy.ui.input.InputResult
import com.nendo.argosy.ui.screens.home.HomeGameUi
import kotlinx.coroutines.CoroutineScope

/**
 * The buttons while the drawer is open. It takes every one, so nothing reaches the games behind it.
 * [game] is the one the drawer is about, [isRunning] whether it was left running, [start] plays or
 * downloads it, and [details] opens its page.
 */
class RetroDrawerInput(
    private val drawer: RetroDrawerController,
    private val scope: CoroutineScope,
    private val game: () -> HomeGameUi?,
    private val isRunning: (gameId: Long) -> Boolean,
    private val start: (HomeGameUi) -> Unit,
    private val details: (gameId: Long) -> Unit
) : InputHandler {

    private val open: RetroDrawer? get() = drawer.drawer.value

    override fun onUp(): InputResult = close()

    override fun onDown(): InputResult = boundary

    override fun onLeft(): InputResult = resultOf(drawer.move(scope, -1))

    override fun onRight(): InputResult = resultOf(drawer.move(scope, 1))

    override fun onConfirm(): InputResult {
        val shown = game() ?: return close()
        if (open?.page != RetroDrawerPage.SAVES) {
            play(shown)
            return InputResult.HANDLED
        }
        if (open?.save != null && open?.canCarryOn == false) return openDetails()
        if (open?.save?.isActive != true && isRunning(shown.id)) return boundary
        return resultOf(drawer.carryOn(scope) { play(shown) })
    }

    private fun play(game: HomeGameUi) {
        if (game.isDownloaded) drawer.close()
        start(game)
    }

    override fun onBack(): InputResult = if (drawer.keepSave()) InputResult.HANDLED else close()

    private fun close(): InputResult {
        drawer.close()
        return InputResult.handled(SoundType.CLOSE_MODAL)
    }

    override fun onSecondaryAction(): InputResult {
        if (drawer.togglePin(scope)) return InputResult.handled(SoundType.TOGGLE)
        if (open?.page == RetroDrawerPage.SAVES) return boundary
        return openDetails()
    }

    override fun onContextMenu(): InputResult = openDetails()

    override fun onLongConfirm(): InputResult = openDetails()

    private fun openDetails(): InputResult {
        val id = open?.gameId ?: return boundary
        drawer.close()
        details(id)
        return InputResult.HANDLED
    }

    override fun onPrevSection(): InputResult = turn(-1)

    override fun onNextSection(): InputResult = turn(1)

    override fun onPrevTrigger(): InputResult = turn(-1)

    override fun onNextTrigger(): InputResult = turn(1)

    private fun turn(delta: Int): InputResult =
        if (drawer.turnChannel(scope, delta)) InputResult.handled(SoundType.SECTION_CHANGE) else boundary

    override fun onMenu(): InputResult = close()

    override fun onSelect(): InputResult = InputResult.HANDLED

    override fun onLeftStickClick(): InputResult = InputResult.HANDLED

    override fun onRightStickClick(): InputResult = InputResult.HANDLED

    private val boundary = InputResult.handled(SoundType.BOUNDARY)

    private fun resultOf(done: Boolean): InputResult = if (done) InputResult.HANDLED else boundary
}
