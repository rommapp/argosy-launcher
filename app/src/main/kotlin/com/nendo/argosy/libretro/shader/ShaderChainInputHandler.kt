package com.nendo.argosy.libretro.shader

import com.nendo.argosy.core.input.SoundType
import com.nendo.argosy.ui.input.InputHandler
import com.nendo.argosy.ui.input.InputResult
import com.nendo.argosy.ui.screens.settings.valuesFocused

/**
 * Gamepad input for the shader chain editor on every host that shows it. Focus sits on the tab
 * row, in the selected shader's values, in the catalogue or in a tab's Options menu. Back answers
 * unhandled from the tab row, where the host leaves the screen.
 */
class ShaderChainInputHandler(private val manager: ShaderChainManager) : InputHandler {

    private val stack get() = manager.shaderStack
    private val picker get() = manager.pickerInputHandler.takeIf { stack.showShaderPicker }
    private val optionsOpen get() = stack.optionsFocusIndex != null

    private fun moved(moved: Boolean): InputResult =
        if (moved) InputResult.HANDLED else InputResult.handled(SoundType.BOUNDARY)

    override fun onUp(): InputResult {
        picker?.let { return it.onUp() }
        return when {
            optionsOpen -> moved(manager.moveTabOptionsFocus(-1))
            !stack.valuesFocused -> InputResult.handled(SoundType.BOUNDARY)
            stack.paramFocusIndex == 0 -> {
                manager.leaveValues()
                InputResult.HANDLED
            }
            else -> moved(manager.moveShaderParamFocus(-1))
        }
    }

    override fun onDown(): InputResult {
        picker?.let { return it.onDown() }
        return when {
            optionsOpen -> moved(manager.moveTabOptionsFocus(1))
            stack.valuesFocused -> moved(manager.moveShaderParamFocus(1))
            else -> moved(manager.enterFocusedTab())
        }
    }

    override fun onLeft(): InputResult = horizontal(-1)

    override fun onRight(): InputResult = horizontal(1)

    private fun horizontal(delta: Int): InputResult {
        picker?.let { return if (delta < 0) it.onLeft() else it.onRight() }
        if (optionsOpen) return InputResult.handled(SoundType.SILENT)
        if (stack.valuesFocused) {
            manager.adjustShaderParam(delta)
            return InputResult.HANDLED
        }
        return moved(manager.moveTabFocus(delta))
    }

    override fun onConfirm(): InputResult {
        picker?.let { return it.onConfirm() }
        return when {
            optionsOpen -> moved(manager.confirmTabOption())
            stack.valuesFocused -> InputResult.handled(SoundType.SILENT)
            else -> moved(manager.enterFocusedTab())
        }
    }

    override fun onLongConfirm(): InputResult {
        picker?.let { return it.onLongConfirm() }
        if (optionsOpen || stack.valuesFocused) return InputResult.handled(SoundType.SILENT)
        return openOptions()
    }

    override fun onSelect(): InputResult {
        picker?.let { return it.onSelect() }
        if (optionsOpen) {
            manager.closeTabOptions()
            return InputResult.handled(SoundType.CLOSE_MODAL)
        }
        return openOptions()
    }

    private fun openOptions(): InputResult =
        if (manager.openTabOptions()) InputResult.handled(SoundType.OPEN_MODAL) else InputResult.handled(SoundType.BOUNDARY)

    override fun onBack(): InputResult {
        picker?.let { return it.onBack() }
        if (optionsOpen) {
            manager.closeTabOptions()
            return InputResult.handled(SoundType.CLOSE_MODAL)
        }
        return if (manager.back()) InputResult.HANDLED else InputResult.UNHANDLED
    }

    override fun onSecondaryAction(): InputResult {
        picker?.let { return it.onSecondaryAction() }
        if (optionsOpen || !stack.valuesFocused) return InputResult.handled(SoundType.SILENT)
        manager.resetShaderParam()
        return InputResult.HANDLED
    }

    override fun onContextMenu(): InputResult =
        picker?.onContextMenu() ?: InputResult.handled(SoundType.SILENT)

    override fun onPrevSection(): InputResult = section(-1)

    override fun onNextSection(): InputResult = section(1)

    private fun section(delta: Int): InputResult {
        picker?.let { return if (delta < 0) it.onPrevSection() else it.onNextSection() }
        if (optionsOpen) return InputResult.handled(SoundType.SILENT)
        return moved(manager.moveTabFocus(delta))
    }

    override fun onPrevTrigger(): InputResult = shift(-1)

    override fun onNextTrigger(): InputResult = shift(1)

    private fun shift(delta: Int): InputResult {
        if (stack.showShaderPicker || optionsOpen) return InputResult.handled(SoundType.SILENT)
        return moved(manager.moveSelectedShader(delta))
    }
}
