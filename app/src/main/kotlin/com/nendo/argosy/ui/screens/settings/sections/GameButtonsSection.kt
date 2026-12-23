package com.nendo.argosy.ui.screens.settings.sections

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import com.nendo.argosy.R
import com.nendo.argosy.core.input.SoundType
import com.nendo.argosy.data.model.GameButton
import com.nendo.argosy.data.model.GameButtonAction
import com.nendo.argosy.data.model.GameButtonGesture
import com.nendo.argosy.data.model.GameButtonSlot
import com.nendo.argosy.data.model.GameButtons
import com.nendo.argosy.ui.common.labelRes
import com.nendo.argosy.ui.components.Modal
import com.nendo.argosy.ui.gamebuttons.globalChoiceNoteRes
import com.nendo.argosy.ui.gamebuttons.glyph
import com.nendo.argosy.ui.gamebuttons.labelRes
import com.nendo.argosy.ui.gamebuttons.slotNameRes
import com.nendo.argosy.ui.input.InputResult
import com.nendo.argosy.ui.input.LocalButtonGlyphs
import com.nendo.argosy.ui.input.stepOption
import com.nendo.argosy.ui.primitives.ActionButton
import com.nendo.argosy.ui.primitives.ArgosyRow
import com.nendo.argosy.ui.primitives.InputGlyph
import com.nendo.argosy.ui.primitives.OptionItem
import com.nendo.argosy.ui.primitives.RowText
import com.nendo.argosy.ui.primitives.actionButtonLabelColor
import com.nendo.argosy.ui.screens.settings.ControlsState
import com.nendo.argosy.ui.screens.settings.SettingsUiState
import com.nendo.argosy.ui.screens.settings.SettingsViewModel
import com.nendo.argosy.ui.screens.settings.components.SettingsSectionPane
import com.nendo.argosy.ui.screens.settings.menu.SettingsGroup
import com.nendo.argosy.ui.screens.settings.menu.SettingsRow
import com.nendo.argosy.ui.screens.settings.menu.SettingsSectionList
import com.nendo.argosy.ui.theme.Dimens
import com.nendo.argosy.ui.theme.LocalArgosyTheme
import com.nendo.argosy.ui.theme.LocalArgosyType

internal val gameButtonsSettings = SettingsSectionList(
    groups = listOf(
        SettingsGroup(
            key = "buttons",
            titleRes = null,
            items = listOf(
                gameButtonRow("gameButtonA", R.string.game_buttons_slot_a, GameButton.A),
                gameButtonRow("gameButtonX", R.string.game_buttons_slot_x, GameButton.X),
                gameButtonRow("gameButtonY", R.string.game_buttons_slot_y, GameButton.Y),
                gameButtonRow("gameButtonSelect", R.string.game_buttons_slot_select, GameButton.SELECT)
            )
        )
    )
)

private fun gameButtonRow(key: String, @StringRes nameRes: Int, button: GameButton) = SettingsRow.Custom(
    key = key,
    labelRes = nameRes,
    onConfirm = { vm, state ->
        vm.controlsDelegate.openGameButtonsPicker(focusedSlot(button, state.controls.gameButtonsGesture))
        InputResult.handled(SoundType.OPEN_MODAL)
    },
    onAdjust = { vm, state, direction ->
        stepOption(slotsOf(button), focusedSlot(button, state.controls.gameButtonsGesture), direction) {
            vm.controlsDelegate.setGameButtonsGesture(it.gesture)
        }
    },
    glyphLabelRes = { glyphs -> button.labelRes(glyphs) },
    content = { uiState, viewModel, isFocused, _ -> GameButtonRow(button, uiState.controls, viewModel, isFocused) }
)

private fun slotsOf(button: GameButton): List<GameButtonSlot> = GameButtonSlot.ALL.filter { it.button == button }

private fun focusedSlot(button: GameButton, gesture: GameButtonGesture): GameButtonSlot {
    val slots = slotsOf(button)
    return slots.firstOrNull { it.gesture == gesture } ?: slots.first()
}

@StringRes
private fun gestureLabelRes(gesture: GameButtonGesture): Int = when (gesture) {
    GameButtonGesture.PRESS -> R.string.game_buttons_gesture_press
    GameButtonGesture.HOLD -> R.string.game_buttons_gesture_hold
}

@Composable
fun GameButtonsSection(uiState: SettingsUiState, viewModel: SettingsViewModel) {
    val controls = uiState.controls
    SettingsSectionPane(gameButtonsSettings, uiState, viewModel)

    controls.gameButtonsPicker?.let { slot ->
        GameButtonPicker(
            slot = slot,
            buttons = controls.gameButtons,
            focusIndex = controls.gameButtonsPickerFocus,
            onPick = { viewModel.pickGameButtonAction(it) },
            onDismiss = { viewModel.closeGameButtonsPicker() }
        )
    }
}

@Composable
private fun GameButtonRow(
    button: GameButton,
    controls: ControlsState,
    viewModel: SettingsViewModel,
    isFocused: Boolean
) {
    val focusedSlot = focusedSlot(button, controls.gameButtonsGesture)
    val pressWidth = gestureColumnWidth(GameButtonGesture.PRESS, controls.gameButtons)
    val holdWidth = gestureColumnWidth(GameButtonGesture.HOLD, controls.gameButtons)
    val columns = listOf(GameButtonGesture.PRESS to pressWidth, GameButtonGesture.HOLD to holdWidth)
    ArgosyRow(
        focused = isFocused,
        restFill = true,
        minHeight = Dimens.settingsItemMinHeight
    ) {
        InputGlyph(button = button.glyph, size = Dimens.iconMd)
        RowText(
            label = stringResource(button.labelRes(LocalButtonGlyphs.current)),
            focused = isFocused,
            modifier = Modifier.weight(1f)
        )
        columns.forEach { (gesture, width) ->
            val slot = slotsOf(button).firstOrNull { it.gesture == gesture }
            if (slot == null) {
                Spacer(modifier = Modifier.width(width))
            } else {
                GameButtonHalf(
                    gestureLabel = stringResource(gestureLabelRes(gesture)),
                    actionLabel = stringResource(controls.gameButtons.globalAction(slot).labelRes),
                    focused = isFocused && slot == focusedSlot,
                    onClick = { viewModel.controlsDelegate.openGameButtonsPicker(slot) },
                    modifier = Modifier.width(width)
                )
            }
        }
    }
}

@Composable
private fun gestureColumnWidth(gesture: GameButtonGesture, buttons: GameButtons): Dp {
    val measurer = rememberTextMeasurer()
    val gestureWidth = measurer.measure(stringResource(gestureLabelRes(gesture)), gestureStyle(), maxLines = 1).size.width
    val actionWidth = GameButtonSlot.ALL.filter { it.gesture == gesture }.maxOf { slot ->
        val label = stringResource(buttons.globalAction(slot).labelRes)
        measurer.measure(label, actionStyle(), maxLines = 1).size.width
    }
    val textWidth = with(LocalDensity.current) { (gestureWidth + actionWidth + 1).toDp() }
    return textWidth + Dimens.spacingXs + Dimens.buttonPaddingH * 2
}

@Composable
private fun gestureStyle(): TextStyle = LocalArgosyType.current.caption

@Composable
private fun actionStyle(): TextStyle = LocalArgosyType.current.body.copy(fontWeight = FontWeight.Bold)

@Composable
private fun GameButtonHalf(
    gestureLabel: String,
    actionLabel: String,
    focused: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    ActionButton(onClick = onClick, focused = focused, modifier = modifier) {
        Text(
            text = gestureLabel,
            style = gestureStyle(),
            color = LocalArgosyTheme.current.textSecondary,
            maxLines = 1
        )
        Spacer(modifier = Modifier.width(Dimens.spacingXs))
        Text(
            text = actionLabel,
            style = actionStyle(),
            color = actionButtonLabelColor(focused = focused),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
private fun GameButtonPicker(
    slot: GameButtonSlot,
    buttons: GameButtons,
    focusIndex: Int,
    onPick: (GameButtonAction) -> Unit,
    onDismiss: () -> Unit
) {
    val current = buttons.globalAction(slot)
    Modal(
        title = stringResource(
            slot.gesture.slotNameRes,
            stringResource(slot.button.labelRes(LocalButtonGlyphs.current))
        ),
        onDismiss = onDismiss
    ) {
        GameButtonAction.entries.forEachIndexed { index, action ->
            val allowed = action == current || buttons.withGlobal(slot, action) != null
            OptionItem(
                label = stringResource(action.labelRes),
                subtext = globalChoiceNoteRes(buttons, slot, action)?.let { stringResource(it) },
                isFocused = index == focusIndex,
                isSelected = action == current,
                isEnabled = allowed,
                onClick = { onPick(action) }
            )
        }
    }
}
