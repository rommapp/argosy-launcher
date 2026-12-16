package com.nendo.argosy.ui.primitives

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.nendo.argosy.R
import com.nendo.argosy.core.input.SoundType
import com.nendo.argosy.ui.components.Modal
import com.nendo.argosy.ui.components.overlayPanelColor
import com.nendo.argosy.ui.input.InputHandler
import com.nendo.argosy.ui.input.InputResult
import com.nendo.argosy.ui.input.ModalInputEffect
import com.nendo.argosy.ui.theme.Dimens
import com.nendo.argosy.ui.theme.LocalArgosyTheme
import com.nendo.argosy.ui.theme.LocalArgosyType
import com.nendo.argosy.ui.theme.Motion
import com.nendo.argosy.ui.theme.focusLabelFor
import com.nendo.argosy.ui.theme.generated.ComponentDefaults
import com.nendo.argosy.ui.util.clickableNoFocus

/**
 * The confirm modal. Cancel is index 0 of [focusedIndex] and the confirm button is rightmost; a
 * [destructive] confirm is red and takes a red focus fill.
 */
@Composable
fun ArgosyConfirmModal(
    title: String,
    message: String,
    confirmLabel: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    focusedIndex: Int,
    modifier: Modifier = Modifier,
    destructive: Boolean = false,
    cancelLabel: String = stringResource(R.string.ui_confirm_modal_cancel),
    neutralLabel: String? = null,
    onNeutral: (() -> Unit)? = null,
    visible: Boolean = true,
    working: String? = null,
    confirmIcon: ImageVector = Icons.Default.Check,
    neutralIcon: ImageVector = Icons.AutoMirrored.Filled.ArrowForward,
) {
    val theme = LocalArgosyTheme.current
    val confirmIndex = if (neutralLabel != null) 2 else 1
    val confirmTint = if (destructive) theme.statusCritical else theme.accent
    Modal(
        title = title,
        modifier = modifier,
        visible = visible,
        onDismiss = onDismiss.takeIf { working == null },
        actions = {
            if (working != null) {
                ConfirmWorkingRow(label = working, tint = confirmTint)
            } else {
                ActionButton(
                    label = cancelLabel,
                    icon = Icons.Default.Close,
                    focused = focusedIndex == 0,
                    onClick = onDismiss,
                )
                if (neutralLabel != null) {
                    ActionButton(
                        label = neutralLabel,
                        icon = neutralIcon,
                        focused = focusedIndex == 1,
                        onClick = { onNeutral?.invoke() },
                    )
                }
                ActionButton(
                    label = confirmLabel,
                    icon = confirmIcon,
                    focused = focusedIndex == confirmIndex,
                    destructive = destructive,
                    onClick = onConfirm,
                )
            }
        },
    ) {
        Text(
            text = message,
            style = LocalArgosyType.current.body,
            color = theme.textSecondary,
            modifier = Modifier.padding(horizontal = ComponentDefaults.Overlay.modalTitleInsetDp.dp),
        )
    }
}

@Composable
private fun ConfirmWorkingRow(label: String, tint: Color) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = Dimens.buttonHeight),
        horizontalArrangement = Arrangement.spacedBy(Dimens.spacingSm, Alignment.End),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BusyIndicator(
            modifier = Modifier.size(Dimens.iconSm),
            tint = tint,
        )
        Text(
            text = label,
            style = MaterialTheme.typography.titleSmall,
            color = LocalArgosyTheme.current.textPrimary,
            maxLines = 1,
        )
    }
}

/** Self-contained [ArgosyConfirmModal] that owns its focus index and captures gamepad input. */
@Composable
fun ArgosyConfirmModalHost(
    visible: Boolean,
    title: String,
    message: String,
    confirmLabel: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    destructive: Boolean = false,
    cancelLabel: String = stringResource(R.string.ui_confirm_modal_cancel),
    neutralLabel: String? = null,
    onNeutral: (() -> Unit)? = null,
    working: String? = null,
    confirmIcon: ImageVector = Icons.Default.Check,
    neutralIcon: ImageVector = Icons.AutoMirrored.Filled.ArrowForward,
) {
    var focusedIndex by remember { mutableIntStateOf(0) }
    val hasNeutral by rememberUpdatedState(neutralLabel != null)
    val isWorking by rememberUpdatedState(working != null)
    val currentOnConfirm by rememberUpdatedState(onConfirm)
    val currentOnDismiss by rememberUpdatedState(onDismiss)
    val currentOnNeutral by rememberUpdatedState(onNeutral)

    LaunchedEffect(visible) {
        if (visible) focusedIndex = 0
    }

    val inputHandler = remember {
        object : InputHandler {
            private fun lastIndex(): Int = if (hasNeutral) 2 else 1

            override fun onLeft(): InputResult {
                if (isWorking) return InputResult.handled(SoundType.SILENT)
                focusedIndex = (focusedIndex - 1).coerceAtLeast(0)
                return InputResult.HANDLED
            }

            override fun onRight(): InputResult {
                if (isWorking) return InputResult.handled(SoundType.SILENT)
                focusedIndex = (focusedIndex + 1).coerceAtMost(lastIndex())
                return InputResult.HANDLED
            }

            override fun onConfirm(): InputResult {
                if (isWorking) return InputResult.handled(SoundType.SILENT)
                when (focusedIndex) {
                    0 -> currentOnDismiss()
                    lastIndex() -> currentOnConfirm()
                    else -> currentOnNeutral?.invoke()
                }
                return InputResult.HANDLED
            }

            override fun onBack(): InputResult {
                if (isWorking) return InputResult.handled(SoundType.SILENT)
                currentOnDismiss()
                return InputResult.handled(SoundType.CLOSE_MODAL)
            }

            override fun onUp(): InputResult = InputResult.HANDLED
            override fun onDown(): InputResult = InputResult.HANDLED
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

    ModalInputEffect(active = visible, handler = inputHandler)

    ArgosyConfirmModal(
        title = title,
        message = message,
        confirmLabel = confirmLabel,
        onConfirm = onConfirm,
        onDismiss = onDismiss,
        focusedIndex = focusedIndex,
        modifier = modifier,
        destructive = destructive,
        cancelLabel = cancelLabel,
        neutralLabel = neutralLabel,
        onNeutral = onNeutral,
        visible = visible,
        working = working,
        confirmIcon = confirmIcon,
        neutralIcon = neutralIcon,
    )
}
