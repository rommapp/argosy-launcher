package com.nendo.argosy.ui.retro

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import com.nendo.argosy.core.input.SoundType
import com.nendo.argosy.ui.input.GamepadEvent
import com.nendo.argosy.ui.input.InputDispatcher
import com.nendo.argosy.ui.input.InputHandler
import com.nendo.argosy.ui.input.InputResult
import com.nendo.argosy.ui.navigation.AppPages
import com.nendo.argosy.ui.navigation.LocalAppPages
import com.nendo.argosy.ui.navigation.NavRing
import com.nendo.argosy.ui.theme.PixelLook
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * The highlighted slot of the top bar, or null while the bar has no focus.
 */
class RetroBarFocus {
    private val _slot = MutableStateFlow<Int?>(null)
    val slot: StateFlow<Int?> = _slot.asStateFlow()

    fun focus(slot: Int) {
        _slot.value = slot
    }

    fun release() {
        _slot.value = null
    }
}

/**
 * Where the page at [route] stands in the top bar.
 */
fun AppPages.indexOf(route: String): Int =
    items.indexOfFirst { NavRing.routeMatches(it.route, route) }.coerceAtLeast(0)

/**
 * Moves along the top bar over the page at [route]. The clock is the slot after the last page.
 * [onCurrent] runs when the player picks the page they are on.
 */
class RetroBarControls(
    val focus: RetroBarFocus,
    private val route: String,
    private val onCurrent: () -> Unit = {},
    private val pages: () -> AppPages
) {
    val slot: Int? get() = focus.slot.value

    fun enter(): InputResult {
        focus.focus(pages().indexOf(route))
        return InputResult.handled(SoundType.SECTION_CHANGE)
    }

    fun leave(): InputResult {
        focus.release()
        return InputResult.handled(SoundType.SECTION_CHANGE)
    }

    fun step(from: Int, delta: Int): InputResult {
        val target = from + delta
        if (target !in 0..pages().items.size) return InputResult.handled(SoundType.BOUNDARY)
        focus.focus(target)
        return InputResult.HANDLED
    }

    fun open(slot: Int): InputResult {
        focus.release()
        val here = pages()
        when (slot) {
            here.indexOf(route) -> onCurrent()
            in here.items.indices -> here.open(here.items[slot].route)
            else -> here.openQuickPanel()
        }
        return InputResult.handled(SoundType.SELECT)
    }
}

/**
 * A [page]'s own buttons, with the top bar above it: Up goes there once the page has nothing further
 * up, or once it says it [isAtTop]. [canLeave] is false while something is open over the page.
 */
class RetroPageInput(
    private val page: InputHandler,
    private val bar: RetroBarControls,
    private val isAtTop: () -> Boolean = { false },
    private val canLeave: () -> Boolean
) : InputHandler by page {

    override fun onUp(): InputResult {
        if (bar.slot != null) return boundary
        val mayLeave = PixelLook.isOn && !InputDispatcher.currentIsRepeat && canLeave()
        if (mayLeave && isAtTop()) return bar.enter()
        val moved = page.onUp()
        val atTop = !moved.handled || moved.soundOverride == SoundType.BOUNDARY
        return if (atTop && mayLeave) bar.enter() else moved
    }

    override fun onDown(): InputResult = if (bar.slot != null) bar.leave() else page.onDown()

    override fun onLeft(): InputResult = bar.slot?.let { bar.step(it, -1) } ?: page.onLeft()

    override fun onRight(): InputResult = bar.slot?.let { bar.step(it, 1) } ?: page.onRight()

    override fun onConfirm(): InputResult = bar.slot?.let(bar::open) ?: page.onConfirm()

    override fun onBack(): InputResult = if (bar.slot != null) bar.leave() else page.onBack()

    override fun onMenu(): InputResult = offBar { page.onMenu() }

    override fun onPrevSection(): InputResult = offBar { page.onPrevSection() }

    override fun onNextSection(): InputResult = offBar { page.onNextSection() }

    override fun onPrevTrigger(): InputResult = offBar { page.onPrevTrigger() }

    override fun onNextTrigger(): InputResult = offBar { page.onNextTrigger() }

    override fun onSecondaryAction(): InputResult = pageButton { page.onSecondaryAction() }

    override fun onLongSecondaryAction(): InputResult = pageButton { page.onLongSecondaryAction() }

    override fun onContextMenu(): InputResult = pageButton { page.onContextMenu() }

    override fun onLongContextMenu(): InputResult = pageButton { page.onLongContextMenu() }

    override fun onLongConfirm(): InputResult = pageButton { page.onLongConfirm() }

    override fun onSelect(): InputResult = pageButton { page.onSelect() }

    override fun armsHold(event: GamepadEvent): Boolean = bar.slot == null && page.armsHold(event)

    private fun offBar(press: () -> InputResult): InputResult {
        bar.focus.release()
        return press()
    }

    private fun pageButton(press: () -> InputResult): InputResult = if (bar.slot != null) boundary else press()

    private val boundary = InputResult.handled(SoundType.BOUNDARY)

    @Composable
    fun barOver(): RetroBarOver {
        val slot by bar.focus.slot.collectAsState()
        return RetroBarOver(slot, bar.focus::release)
    }
}

/**
 * The [slot] of the top bar that has focus over the page in view, or null while the page has it.
 */
class RetroBarOver(val slot: Int? = null, val release: () -> Unit = {})

val LocalRetroBarOver = compositionLocalOf { RetroBarOver() }

@Composable
fun rememberRetroPageInput(
    page: InputHandler,
    route: String,
    isAtTop: () -> Boolean = { false },
    onCurrent: () -> Unit = {},
    canLeave: () -> Boolean
): RetroPageInput {
    val pages by rememberUpdatedState(LocalAppPages.current)
    val currentOnCurrent by rememberUpdatedState(onCurrent)
    val currentIsAtTop by rememberUpdatedState(isAtTop)
    val currentCanLeave by rememberUpdatedState(canLeave)
    return remember(page, route) {
        val bar = RetroBarControls(RetroBarFocus(), route, onCurrent = { currentOnCurrent() }) { pages }
        RetroPageInput(page, bar, { currentIsAtTop() }) { currentCanLeave() }
    }
}
