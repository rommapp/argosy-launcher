package com.nendo.argosy.ui.components

import com.nendo.argosy.ui.input.InputHandler
import com.nendo.argosy.ui.input.InputResult

/**
 * Sends each button to the handler in [pageHandlers] for [controller]'s active page and falls back
 * to [panelHandler] for anything that page leaves unhandled, such as page switching and closing
 * the panel. While the rail holds focus every button goes straight to [panelHandler]. A Right
 * press a page did not move on is settled by [QuickSettingsController.settleRight].
 */
class QuickSettingsInputRouter(
    private val panelHandler: InputHandler,
    private val pageHandlers: Map<QuickSettingsPage, InputHandler>,
    private val controller: QuickSettingsController
) : InputHandler {

    private fun pageHandler(): InputHandler? =
        if (controller.railFocused.value) null else pageHandlers[controller.activePage()]

    private inline fun route(press: (InputHandler) -> InputResult): InputResult {
        val pageHandler = pageHandler()
        if (pageHandler != null) {
            val result = press(pageHandler)
            if (result.handled) return result
        }
        return press(panelHandler)
    }

    override fun onUp() = route { it.onUp() }
    override fun onDown() = route { it.onDown() }
    override fun onLeft() = route { it.onLeft() }

    override fun onRight(): InputResult {
        val pageHandler = pageHandler() ?: return panelHandler.onRight()
        return controller.settleRight(pageHandler.onRight())
    }

    override fun onConfirm() = route { it.onConfirm() }
    override fun onBack() = route { it.onBack() }
    override fun onMenu() = route { it.onMenu() }
    override fun onSecondaryAction() = route { it.onSecondaryAction() }
    override fun onContextMenu() = route { it.onContextMenu() }
    override fun onPrevSection() = route { it.onPrevSection() }
    override fun onNextSection() = route { it.onNextSection() }
    override fun onPrevTrigger() = route { it.onPrevTrigger() }
    override fun onNextTrigger() = route { it.onNextTrigger() }
    override fun onSelect() = route { it.onSelect() }
    override fun onLeftStickClick() = route { it.onLeftStickClick() }
    override fun onRightStickClick() = route { it.onRightStickClick() }
    override fun onRightStickUp() = route { it.onRightStickUp() }
    override fun onRightStickDown() = route { it.onRightStickDown() }
    override fun onRightStickLeft() = route { it.onRightStickLeft() }
    override fun onRightStickRight() = route { it.onRightStickRight() }
    override fun onLongConfirm() = route { it.onLongConfirm() }
    override fun onLongSelect() = route { it.onLongSelect() }
}
