package com.nendo.argosy.libretro.shader

import com.nendo.argosy.core.input.SoundType
import com.nendo.argosy.ui.components.TextEntryRow
import com.nendo.argosy.ui.input.InputHandler
import com.nendo.argosy.ui.input.InputResult

/**
 * Gamepad input for the shader catalogue while it is open, shared by every host that shows it. The
 * Add from GitHub entry and the source removal confirm sit above it and take input first.
 */
class ShaderPickerInputHandler(private val manager: ShaderChainManager) : InputHandler {

    private val stack get() = manager.shaderStack

    override fun onUp(): InputResult {
        when {
            stack.sourceEntry != null -> manager.moveSourceEntryRow(TextEntryRow.FIELD)
            stack.sourceRemoval != null -> Unit
            else -> manager.moveShaderPickerFocus(-1)
        }
        return InputResult.HANDLED
    }

    override fun onDown(): InputResult {
        when {
            stack.sourceEntry != null -> manager.moveSourceEntryRow(TextEntryRow.BUTTONS)
            stack.sourceRemoval != null -> Unit
            else -> manager.moveShaderPickerFocus(1)
        }
        return InputResult.HANDLED
    }

    override fun onLeft(): InputResult = horizontal(-1)

    override fun onRight(): InputResult = horizontal(1)

    private fun horizontal(delta: Int): InputResult {
        when {
            stack.sourceEntry != null -> manager.moveSourceEntryButton(delta)
            stack.sourceRemoval != null -> manager.moveSourceRemovalFocus(delta)
            else -> manager.jumpShaderPickerSection(delta)
        }
        return InputResult.HANDLED
    }

    override fun onPrevSection(): InputResult = section(-1)

    override fun onNextSection(): InputResult = section(1)

    private fun section(delta: Int): InputResult {
        if (stack.sourceEntry == null && stack.sourceRemoval == null) manager.jumpShaderPickerSection(delta)
        return InputResult.HANDLED
    }

    override fun onConfirm(): InputResult {
        when {
            stack.sourceEntry != null -> manager.confirmSourceEntry()
            stack.sourceRemoval != null -> manager.confirmSourceRemovalSelection()
            else -> manager.confirmShaderPickerSelection()
        }
        return InputResult.HANDLED
    }

    override fun onBack(): InputResult = when {
        stack.sourceEntry != null -> {
            manager.closeSourceEntry()
            InputResult.handled(SoundType.CLOSE_MODAL)
        }
        stack.sourceRemoval != null -> {
            manager.cancelSourceRemoval()
            InputResult.handled(SoundType.CLOSE_MODAL)
        }
        else -> {
            manager.navigateBackInShaderPicker()
            InputResult.HANDLED
        }
    }

    override fun onContextMenu(): InputResult = removeFocusedSource()

    override fun onLongConfirm(): InputResult = removeFocusedSource()

    private fun removeFocusedSource(): InputResult {
        val blocked = stack.sourceEntry != null || stack.sourceRemoval != null
        return if (blocked || manager.requestRemoveFocusedSource()) {
            InputResult.HANDLED
        } else {
            InputResult.handled(SoundType.BOUNDARY)
        }
    }

    override fun onSecondaryAction(): InputResult = InputResult.HANDLED

    override fun onSelect(): InputResult = InputResult.HANDLED

    override fun onMenu(): InputResult = InputResult.HANDLED

    override fun onPrevTrigger(): InputResult = InputResult.HANDLED

    override fun onNextTrigger(): InputResult = InputResult.HANDLED
}
