package com.nendo.argosy.ui.screens.settings.components

import android.view.InputDevice
import android.view.KeyEvent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Gamepad
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import com.nendo.argosy.R
import com.nendo.argosy.core.input.VirtualPads
import com.nendo.argosy.core.input.actsAsGamepad
import com.nendo.argosy.core.input.heldDeviceOf
import com.nendo.argosy.core.input.isPhysicalGamepad
import com.nendo.argosy.core.input.pads.JoyCons
import com.nendo.argosy.core.input.seatedControllerIdOf
import com.nendo.argosy.domain.model.GripAutoController
import com.nendo.argosy.ui.components.InputButton
import com.nendo.argosy.ui.components.Modal
import com.nendo.argosy.ui.input.LocalGamepadInputHandler
import com.nendo.argosy.ui.primitives.OptionItem
import com.nendo.argosy.ui.theme.Dimens
import com.nendo.argosy.ui.theme.LocalArgosyTheme
import com.nendo.argosy.ui.theme.LocalArgosyType

private fun isRemoveKey(keyCode: Int): Boolean =
    keyCode == KeyEvent.KEYCODE_BUTTON_Y || keyCode == KeyEvent.KEYCODE_BUTTON_X

private fun isDirectionalKey(keyCode: Int): Boolean =
    keyCode == KeyEvent.KEYCODE_DPAD_UP || keyCode == KeyEvent.KEYCODE_DPAD_DOWN ||
        keyCode == KeyEvent.KEYCODE_DPAD_LEFT || keyCode == KeyEvent.KEYCODE_DPAD_RIGHT

@Composable
fun GripControllerModal(
    controllers: List<GripAutoController>,
    onAdd: (controllerId: String, controllerName: String) -> Unit,
    onRemove: (controllerId: String) -> Unit,
    onDismiss: () -> Unit
) {
    var capturing by remember { mutableStateOf(controllers.isEmpty()) }
    var focusedIndex by remember { mutableIntStateOf(0) }

    val gamepadInputHandler = LocalGamepadInputHandler.current
    val currentControllers = rememberUpdatedState(controllers)
    val currentOnAdd = rememberUpdatedState(onAdd)
    val currentOnRemove = rememberUpdatedState(onRemove)
    val currentOnDismiss = rememberUpdatedState(onDismiss)
    val defaultControllerName = stringResource(R.string.settings_grip_controller_default_name)

    fun removeFocused() {
        val entries = currentControllers.value
        entries.getOrNull(focusedIndex)?.let { entry ->
            currentOnRemove.value(entry.controllerId)
            focusedIndex = (entries.size - 2).coerceAtLeast(0).coerceAtMost(focusedIndex)
        }
    }

    fun goBack() {
        if (capturing && currentControllers.value.isNotEmpty()) capturing = false
        else currentOnDismiss.value()
    }

    val onAddRow = focusedIndex >= controllers.size

    DisposableEffect(gamepadInputHandler, defaultControllerName) {
        val listener: (KeyEvent) -> Boolean = { event ->
            if (event.action == KeyEvent.ACTION_DOWN) {
                val device = event.device
                val isBack = event.keyCode == KeyEvent.KEYCODE_BUTTON_B ||
                    event.keyCode == KeyEvent.KEYCODE_BACK
                val entries = currentControllers.value
                when {
                    capturing && isBack -> goBack()

                    capturing && device != null && device.actsAsGamepad() &&
                        (device.isPhysicalGamepad() || VirtualPads.physicalBehind(device) != null) -> {
                        currentOnAdd.value(seatedControllerIdOf(device), JoyCons.nameOf(heldDeviceOf(device)) ?: defaultControllerName)
                        capturing = false
                        focusedIndex = entries.size
                    }

                    isBack -> goBack()

                    event.keyCode == KeyEvent.KEYCODE_DPAD_UP ->
                        focusedIndex = (focusedIndex - 1).coerceAtLeast(0)

                    event.keyCode == KeyEvent.KEYCODE_DPAD_DOWN ->
                        focusedIndex = (focusedIndex + 1).coerceAtMost(entries.size)

                    event.keyCode == KeyEvent.KEYCODE_BUTTON_A ||
                        event.keyCode == KeyEvent.KEYCODE_DPAD_CENTER -> {
                        if (focusedIndex >= entries.size) capturing = true
                    }

                    isRemoveKey(event.keyCode) -> removeFocused()

                    isDirectionalKey(event.keyCode) -> {}
                }
            }
            true
        }

        gamepadInputHandler?.setRawKeyEventListener(listener)

        onDispose {
            gamepadInputHandler?.setRawKeyEventListener(null)
        }
    }

    Modal(
        centered = true,
        title = stringResource(R.string.settings_grip_controller_title),
        subtitle = if (capturing) {
            stringResource(R.string.settings_grip_controller_subtitle_capturing)
        } else {
            stringResource(R.string.settings_grip_controller_subtitle_list)
        },
        baseWidth = Dimens.modalWidthLg,
        onDismiss = onDismiss,
        footerHints = when {
            capturing -> listOf(InputButton.B to stringResource(R.string.settings_grip_controller_hint_cancel))
            onAddRow -> listOf(
                InputButton.A to stringResource(R.string.settings_grip_controller_hint_add),
                InputButton.B to stringResource(R.string.settings_grip_controller_hint_back)
            )
            else -> listOf(
                InputButton.Y to stringResource(R.string.settings_grip_controller_hint_remove),
                InputButton.B to stringResource(R.string.settings_grip_controller_hint_back)
            )
        },
        onHintClick ={ button ->
            when (button) {
                InputButton.A -> if (!capturing && onAddRow) capturing = true
                InputButton.Y -> if (!capturing && !onAddRow) removeFocused()
                InputButton.B -> goBack()
                else -> {}
            }
        }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(Dimens.spacingXs)
        ) {
            if (capturing) {
                ListeningRow()
            } else {
                controllers.forEachIndexed { index, controller ->
                    GripControllerRow(
                        name = controller.name,
                        isFocused = index == focusedIndex,
                        onClick = { focusedIndex = index }
                    )
                }
                AddControllerRow(
                    isFocused = focusedIndex >= controllers.size,
                    onClick = {
                        focusedIndex = controllers.size
                        capturing = true
                    }
                )
            }
        }
    }
}

@Composable
private fun ListeningRow() {
    val theme = LocalArgosyTheme.current
    val type = LocalArgosyType.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(Dimens.radiusControl))
            .background(theme.surfaceSunken)
            .padding(Dimens.spacingLg),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(Dimens.spacingSm)
    ) {
        Text(
            text = stringResource(R.string.settings_grip_controller_listening_title),
            style = type.row,
            color = theme.accentInk
        )
        Text(
            text = stringResource(R.string.settings_grip_controller_listening_subtitle),
            style = type.body,
            color = theme.textSecondary,
            textAlign = TextAlign.Center
        )
    }
}

@Composable
private fun GripControllerRow(name: String, isFocused: Boolean, onClick: () -> Unit) {
    OptionItem(label = name, icon = Icons.Default.Gamepad, isFocused = isFocused, onClick = onClick)
}

@Composable
private fun AddControllerRow(isFocused: Boolean, onClick: () -> Unit) {
    OptionItem(
        label = stringResource(R.string.settings_grip_controller_add_new_label),
        icon = Icons.Default.Add,
        isFocused = isFocused,
        onClick = onClick
    )
}
