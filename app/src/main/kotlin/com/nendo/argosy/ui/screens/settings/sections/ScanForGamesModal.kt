package com.nendo.argosy.ui.screens.settings.sections

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.res.stringResource
import com.nendo.argosy.R
import com.nendo.argosy.core.input.SoundType
import com.nendo.argosy.data.metadata.LocalRescanMode
import com.nendo.argosy.ui.common.descriptionRes
import com.nendo.argosy.ui.common.labelRes
import com.nendo.argosy.ui.components.Modal
import com.nendo.argosy.ui.input.InputHandler
import com.nendo.argosy.ui.input.InputResult
import com.nendo.argosy.ui.input.ModalInputEffect
import com.nendo.argosy.ui.screens.gamedetail.components.OptionItem
import com.nendo.argosy.ui.theme.Dimens

@Composable
internal fun ScanForGamesModal(
    visible: Boolean,
    focusIndex: Int,
    onMove: (Int) -> Unit,
    onConfirm: () -> Unit,
    onChoose: (LocalRescanMode) -> Unit,
    onDismiss: () -> Unit
) {
    val inputHandler = rememberChoiceModalInput(onMove, onConfirm, onDismiss)
    ModalInputEffect(active = visible, handler = inputHandler)
    if (!visible) return

    Modal(
        title = stringResource(R.string.settings_metadata_scan_modal_title),
        onDismiss = onDismiss
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(Dimens.spacingXs)) {
            LocalRescanMode.entries.forEachIndexed { index, mode ->
                OptionItem(
                    icon = if (mode == LocalRescanMode.NEW_GAMES) Icons.Default.Add else Icons.Default.Refresh,
                    label = stringResource(mode.labelRes),
                    subtext = stringResource(mode.descriptionRes),
                    isFocused = index == focusIndex,
                    onClick = { onChoose(mode) }
                )
            }
        }
    }
}

@Composable
internal fun rememberChoiceModalInput(
    onMove: (Int) -> Unit,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
): InputHandler {
    val currentOnMove by rememberUpdatedState(onMove)
    val currentOnConfirm by rememberUpdatedState(onConfirm)
    val currentOnDismiss by rememberUpdatedState(onDismiss)
    return remember {
        object : InputHandler {
            override fun onUp(): InputResult {
                currentOnMove(-1)
                return InputResult.HANDLED
            }

            override fun onDown(): InputResult {
                currentOnMove(1)
                return InputResult.HANDLED
            }

            override fun onConfirm(): InputResult {
                currentOnConfirm()
                return InputResult.HANDLED
            }

            override fun onBack(): InputResult {
                currentOnDismiss()
                return InputResult.handled(SoundType.CLOSE_MODAL)
            }

            override fun onLeft(): InputResult = InputResult.HANDLED
            override fun onRight(): InputResult = InputResult.HANDLED
            override fun onMenu(): InputResult = InputResult.HANDLED
            override fun onSecondaryAction(): InputResult = InputResult.HANDLED
            override fun onContextMenu(): InputResult = InputResult.HANDLED
            override fun onPrevSection(): InputResult = InputResult.HANDLED
            override fun onNextSection(): InputResult = InputResult.HANDLED
            override fun onPrevTrigger(): InputResult = InputResult.HANDLED
            override fun onNextTrigger(): InputResult = InputResult.HANDLED
            override fun onSelect(): InputResult = InputResult.HANDLED
            override fun onLeftStickClick(): InputResult = InputResult.HANDLED
            override fun onRightStickClick(): InputResult = InputResult.HANDLED
            override fun onLongConfirm(): InputResult = InputResult.HANDLED
            override fun onLongSelect(): InputResult = InputResult.HANDLED
        }
    }
}
