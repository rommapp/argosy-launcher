package com.nendo.argosy.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.graphics.vector.ImageVector
import com.nendo.argosy.core.input.SoundType
import com.nendo.argosy.ui.input.InputHandler
import com.nendo.argosy.ui.input.InputResult
import com.nendo.argosy.ui.input.ModalInputEffect
import com.nendo.argosy.ui.screens.gamedetail.components.OptionItem
import com.nendo.argosy.ui.theme.Dimens

/**
 * One row of [QuickOptionsModal]; a null [onSelect] shows it disabled.
 */
class QuickOption(
    val label: String,
    val icon: ImageVector?,
    val onSelect: (() -> Unit)?,
    val subtext: String? = null,
    val selected: Boolean = false
) {
    val enabled: Boolean get() = onSelect != null
}

/**
 * A short list of actions that runs inside the quick panel's window, including the overlay window
 * over games. Focus starts on the selected option, else the first enabled one.
 */
@Composable
fun QuickOptionsModal(title: String, options: List<QuickOption>, onDismiss: () -> Unit) {
    val focusIndex = remember {
        val selected = options.indexOfFirst { it.selected && it.enabled }
        mutableIntStateOf(if (selected >= 0) selected else options.indexOfFirst { it.enabled }.coerceAtLeast(0))
    }
    val currentOptions by rememberUpdatedState(options)
    val currentDismiss by rememberUpdatedState(onDismiss)

    val inputHandler = remember {
        object : InputHandler {
            private fun move(delta: Int): InputResult {
                var next = focusIndex.intValue + delta
                while (next in currentOptions.indices && !currentOptions[next].enabled) next += delta
                if (next !in currentOptions.indices) return InputResult.handled(SoundType.BOUNDARY)
                focusIndex.intValue = next
                return InputResult.HANDLED
            }

            private fun close(): InputResult {
                currentDismiss()
                return InputResult.handled(SoundType.CLOSE_MODAL)
            }

            override fun onUp(): InputResult = move(-1)

            override fun onDown(): InputResult = move(1)

            override fun onLeft(): InputResult = InputResult.HANDLED

            override fun onRight(): InputResult = InputResult.HANDLED

            override fun onConfirm(): InputResult {
                val option = currentOptions.getOrNull(focusIndex.intValue) ?: return InputResult.HANDLED
                val select = option.onSelect ?: return InputResult.handled(SoundType.BOUNDARY)
                select()
                return InputResult.HANDLED
            }

            override fun onBack(): InputResult = close()

            override fun onRightStickClick(): InputResult = close()

            override fun onMenu(): InputResult = InputResult.HANDLED

            override fun onSecondaryAction(): InputResult = InputResult.HANDLED

            override fun onContextMenu(): InputResult = InputResult.HANDLED

            override fun onPrevSection(): InputResult = InputResult.HANDLED

            override fun onNextSection(): InputResult = InputResult.HANDLED

            override fun onLongConfirm(): InputResult = InputResult.HANDLED
        }
    }
    ModalInputEffect(active = true, handler = inputHandler)

    NestedModal(title = title, onDismiss = onDismiss) {
        Column(verticalArrangement = Arrangement.spacedBy(Dimens.spacingXs)) {
            options.forEachIndexed { index, option ->
                OptionItem(
                    label = option.label,
                    subtext = option.subtext,
                    icon = option.icon,
                    isFocused = focusIndex.intValue == index,
                    isSelected = option.selected,
                    isEnabled = option.enabled,
                    onClick = option.onSelect?.let { select ->
                        {
                            focusIndex.intValue = index
                            select()
                        }
                    }
                )
            }
        }
    }
}
