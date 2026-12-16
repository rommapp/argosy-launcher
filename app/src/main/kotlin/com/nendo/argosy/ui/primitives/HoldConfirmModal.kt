package com.nendo.argosy.ui.primitives

import android.view.KeyEvent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.nendo.argosy.R
import com.nendo.argosy.core.input.SoundType
import com.nendo.argosy.ui.components.FooterHints
import com.nendo.argosy.ui.components.GamepadHoldTracker
import com.nendo.argosy.ui.components.HoldToConfirmButton
import com.nendo.argosy.ui.components.Modal
import com.nendo.argosy.ui.input.GamepadEvent
import com.nendo.argosy.ui.input.InputHandler
import com.nendo.argosy.ui.input.InputResult
import com.nendo.argosy.ui.input.LocalGamepadInputHandler
import com.nendo.argosy.ui.input.ModalInputEffect
import com.nendo.argosy.ui.theme.Dimens
import com.nendo.argosy.ui.theme.LocalArgosyTheme
import com.nendo.argosy.ui.theme.LocalArgosyType
import com.nendo.argosy.ui.theme.generated.ComponentDefaults

private const val HOLD_FOCUS_CANCEL = 0
private const val HOLD_FOCUS_CONFIRM = 1

/**
 * A confirm modal whose destructive action commits after an uninterrupted hold of the confirm
 * button, for an action that removes content across many games. Focus opens on Cancel, the
 * hold fills the confirm button, and letting go early cancels it. Compose it only while shown.
 */
@Composable
fun ArgosyHoldConfirmModalHost(
    title: String,
    message: String,
    confirmLabel: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    cancelLabel: String = stringResource(R.string.ui_confirm_modal_cancel),
) {
    val theme = LocalArgosyTheme.current
    val gamepadInputHandler = LocalGamepadInputHandler.current
    val tracker = remember { GamepadHoldTracker() }
    var focusIndex by remember { mutableIntStateOf(HOLD_FOCUS_CANCEL) }
    val currentOnConfirm by rememberUpdatedState(onConfirm)
    val currentOnDismiss by rememberUpdatedState(onDismiss)

    DisposableEffect(gamepadInputHandler) {
        val listener: (KeyEvent) -> Boolean = { event ->
            val mapped = gamepadInputHandler?.mapKeyToEvent(event.keyCode, event.deviceId)
            when {
                mapped == GamepadEvent.Confirm -> when (event.action) {
                    KeyEvent.ACTION_DOWN -> {
                        if (focusIndex == HOLD_FOCUS_CONFIRM) {
                            tracker.onConfirmKeyDown(isRepeat = event.repeatCount > 0)
                        } else if (event.repeatCount == 0) {
                            currentOnDismiss()
                        }
                    }
                    KeyEvent.ACTION_UP -> tracker.onConfirmKeyUp()
                    else -> {}
                }
                event.action != KeyEvent.ACTION_DOWN -> {}
                mapped == GamepadEvent.Back -> {
                    if (tracker.isHeld) tracker.forceRelease() else currentOnDismiss()
                }
                mapped == GamepadEvent.Up || mapped == GamepadEvent.Left -> {
                    if (!tracker.isHeld) focusIndex = HOLD_FOCUS_CANCEL
                }
                mapped == GamepadEvent.Down || mapped == GamepadEvent.Right -> {
                    if (!tracker.isHeld) focusIndex = HOLD_FOCUS_CONFIRM
                }
                else -> {}
            }
            true
        }
        gamepadInputHandler?.setRawKeyEventListener(listener)
        onDispose {
            gamepadInputHandler?.setRawKeyEventListener(null)
        }
    }

    val modalHandler = remember {
        object : InputHandler {
            override fun onUp(): InputResult {
                if (!tracker.isHeld) focusIndex = HOLD_FOCUS_CANCEL
                return InputResult.HANDLED
            }

            override fun onDown(): InputResult {
                if (!tracker.isHeld) focusIndex = HOLD_FOCUS_CONFIRM
                return InputResult.HANDLED
            }

            override fun onLeft(): InputResult = onUp()
            override fun onRight(): InputResult = onDown()

            override fun onConfirm(): InputResult {
                if (!tracker.isHeld && focusIndex == HOLD_FOCUS_CANCEL) currentOnDismiss()
                return InputResult.HANDLED
            }

            override fun onBack(): InputResult {
                if (tracker.isHeld) {
                    tracker.forceRelease()
                    return InputResult.HANDLED
                }
                currentOnDismiss()
                return InputResult.handled(SoundType.CLOSE_MODAL)
            }

            override fun onLongConfirm(): InputResult = InputResult.handled(SoundType.SILENT)
            override fun onMenu(): InputResult = InputResult.HANDLED
            override fun onSecondaryAction(): InputResult = InputResult.HANDLED
            override fun onContextMenu(): InputResult = InputResult.HANDLED
            override fun onPrevSection(): InputResult = InputResult.HANDLED
            override fun onNextSection(): InputResult = InputResult.HANDLED
            override fun onPrevTrigger(): InputResult = InputResult.HANDLED
            override fun onNextTrigger(): InputResult = InputResult.HANDLED
            override fun onSelect(): InputResult = InputResult.HANDLED
            override fun onLongSelect(): InputResult = InputResult.HANDLED
            override fun onLeftStickClick(): InputResult = InputResult.HANDLED
            override fun onRightStickClick(): InputResult = InputResult.HANDLED
        }
    }
    ModalInputEffect(active = true, handler = modalHandler)
    FooterHints(hints = emptyList())

    Modal(title = title, modifier = modifier, onDismiss = onDismiss) {
        Text(
            text = message,
            style = LocalArgosyType.current.body,
            color = theme.textSecondary,
            modifier = Modifier.padding(horizontal = ComponentDefaults.Overlay.modalTitleInsetDp.dp),
        )
        Spacer(modifier = Modifier.height(Dimens.spacingLg))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(Dimens.spacingSm),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ActionButton(
                label = cancelLabel,
                icon = Icons.Default.Close,
                focused = focusIndex == HOLD_FOCUS_CANCEL,
                onClick = onDismiss,
                modifier = Modifier.height(ComponentDefaults.HoldButton.height.dp),
            )
            HoldToConfirmButton(
                label = confirmLabel,
                isFocused = focusIndex == HOLD_FOCUS_CONFIRM,
                gamepadTracker = tracker,
                onConfirmed = { currentOnConfirm() },
                modifier = Modifier.weight(1f),
            )
        }
    }
}
