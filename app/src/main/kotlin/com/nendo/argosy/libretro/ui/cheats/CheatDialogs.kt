package com.nendo.argosy.libretro.ui.cheats

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Backspace
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import com.nendo.argosy.R
import com.nendo.argosy.ui.components.Modal
import com.nendo.argosy.ui.input.InputHandler
import com.nendo.argosy.ui.input.InputResult
import com.nendo.argosy.ui.primitives.ActionButton
import com.nendo.argosy.ui.primitives.ArgosyConfirmModal
import com.nendo.argosy.ui.primitives.ArgosyTextField
import com.nendo.argosy.ui.theme.Dimens
import com.nendo.argosy.ui.theme.LocalArgosyTheme
import com.nendo.argosy.ui.theme.generated.ColorTokens
import com.nendo.argosy.ui.util.clickableNoFocus

private const val VALUE_MIN = 0
private const val VALUE_MAX = 255

@Composable
fun SearchDialog(
    currentQuery: String,
    onDismiss: () -> Unit,
    onSearch: (String) -> Unit
): InputHandler {
    var textValue by remember {
        mutableStateOf(TextFieldValue(currentQuery, TextRange(0, currentQuery.length)))
    }
    val hasClear = currentQuery.isNotEmpty()
    val lastButtonIndex = if (hasClear) 2 else 1
    var onButtons by remember { mutableStateOf(false) }
    var buttonIndex by remember { mutableIntStateOf(lastButtonIndex) }
    val focusRequester = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current

    val currentText by rememberUpdatedState(textValue)
    val currentHasClear by rememberUpdatedState(hasClear)
    val currentOnDismiss by rememberUpdatedState(onDismiss)
    val currentOnSearch by rememberUpdatedState(onSearch)

    LaunchedEffect(onButtons) {
        if (onButtons) focusManager.clearFocus() else focusRequester.requestFocus()
    }

    val inputHandler = remember {
        object : InputHandler {
            private fun last(): Int = if (currentHasClear) 2 else 1

            private fun fireButton() {
                val cancelIndex = last() - 1
                when {
                    buttonIndex == last() -> currentOnSearch(currentText.text)
                    buttonIndex == cancelIndex -> currentOnDismiss()
                    else -> currentOnSearch("")
                }
            }

            override fun onUp(): InputResult {
                onButtons = false
                return InputResult.HANDLED
            }

            override fun onDown(): InputResult {
                onButtons = true
                return InputResult.HANDLED
            }

            override fun onLeft(): InputResult {
                if (onButtons) buttonIndex = (buttonIndex - 1).coerceAtLeast(0)
                return InputResult.HANDLED
            }

            override fun onRight(): InputResult {
                if (onButtons) buttonIndex = (buttonIndex + 1).coerceAtMost(last())
                return InputResult.HANDLED
            }

            override fun onConfirm(): InputResult {
                if (onButtons) fireButton() else onButtons = true
                return InputResult.HANDLED
            }

            override fun onBack(): InputResult {
                currentOnDismiss()
                return InputResult.HANDLED
            }

            override fun onSecondaryAction(): InputResult = InputResult.HANDLED
            override fun onContextMenu(): InputResult = InputResult.HANDLED
            override fun onPrevSection(): InputResult = InputResult.HANDLED
            override fun onNextSection(): InputResult = InputResult.HANDLED
        }
    }

    Modal(title = stringResource(R.string.ingame_cheats_dialog_search_title), onDismiss = onDismiss) {
        ArgosyTextField(
            value = textValue,
            onValueChange = { textValue = it },
            focused = !onButtons,
            placeholder = stringResource(R.string.ingame_cheats_dialog_search_placeholder),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { onSearch(textValue.text) }),
            focusRequester = focusRequester
        )
        Spacer(modifier = Modifier.height(Dimens.spacingLg))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(Dimens.spacingSm, Alignment.End)
        ) {
            if (hasClear) {
                ActionButton(
                    label = stringResource(R.string.ingame_cheats_dialog_search_clear),
                    icon = Icons.AutoMirrored.Filled.Backspace,
                    focused = onButtons && buttonIndex == 0,
                    onClick = { onSearch("") }
                )
            }
            ActionButton(
                label = stringResource(R.string.ingame_cheats_dialog_search_cancel),
                icon = Icons.Default.Close,
                focused = onButtons && buttonIndex == lastButtonIndex - 1,
                onClick = onDismiss
            )
            ActionButton(
                label = stringResource(R.string.ingame_cheats_dialog_search_confirm),
                icon = Icons.Default.Search,
                focused = onButtons && buttonIndex == lastButtonIndex,
                onClick = { onSearch(textValue.text) }
            )
        }
    }

    return inputHandler
}

private const val CHEAT_ROW_NAME = 0
private const val CHEAT_ROW_VALUE = 1

@Composable
fun CheatCreateDialog(
    address: Int,
    currentValue: Int,
    onDismiss: () -> Unit,
    onCreate: (name: String, value: Int) -> Unit
): InputHandler {
    val defaultName = "Custom Cheat @ 0x${address.toString(16).uppercase().padStart(6, '0')}"
    var nameValue by remember {
        mutableStateOf(TextFieldValue(defaultName, TextRange(0, defaultName.length)))
    }
    var valueText by remember { mutableStateOf(currentValue.toString()) }

    return CheatFormDialog(
        title = stringResource(R.string.ingame_cheats_dialog_create_title),
        addressLabel = stringResource(
            R.string.ingame_cheats_dialog_address,
            address.toString(16).uppercase().padStart(6, '0')
        ),
        nameValue = nameValue,
        onNameChange = { nameValue = it },
        valueText = valueText,
        onValueTextChange = { valueText = it },
        confirmLabel = stringResource(R.string.ingame_cheats_dialog_create_confirm),
        onConfirm = { name, value -> onCreate(name, value) },
        onDismiss = onDismiss,
        deleteHandling = null
    )
}

@Composable
fun CheatEditDialog(
    cheatId: Long,
    currentName: String,
    currentCode: String,
    onDismiss: () -> Unit,
    onSave: (name: String, code: String) -> Unit,
    onDelete: () -> Unit
): InputHandler {
    var nameValue by remember {
        mutableStateOf(TextFieldValue(currentName, TextRange(currentName.length)))
    }
    val addressPart = currentCode.substringBefore(':')
    val valuePart = currentCode.substringAfter(':', "")
    val currentValueInt = valuePart.toIntOrNull(16) ?: 0
    var valueText by remember { mutableStateOf(currentValueInt.toString()) }

    return CheatFormDialog(
        title = stringResource(R.string.ingame_cheats_dialog_edit_title),
        addressLabel = stringResource(R.string.ingame_cheats_dialog_address, addressPart),
        nameValue = nameValue,
        onNameChange = { nameValue = it },
        valueText = valueText,
        onValueTextChange = { valueText = it },
        confirmLabel = stringResource(R.string.ingame_cheats_dialog_edit_confirm),
        onConfirm = { name, value ->
            val newCode = "$addressPart:${value.toString(16).uppercase().padStart(2, '0')}"
            onSave(name, newCode)
        },
        onDismiss = onDismiss,
        deleteHandling = DeleteHandling(cheatName = currentName, onDelete = onDelete)
    )
}

private data class DeleteHandling(val cheatName: String, val onDelete: () -> Unit)

@Composable
private fun CheatFormDialog(
    title: String,
    addressLabel: String,
    nameValue: TextFieldValue,
    onNameChange: (TextFieldValue) -> Unit,
    valueText: String,
    onValueTextChange: (String) -> Unit,
    confirmLabel: String,
    onConfirm: (name: String, value: Int) -> Unit,
    onDismiss: () -> Unit,
    deleteHandling: DeleteHandling?
): InputHandler {
    val theme = LocalArgosyTheme.current
    val hasDelete = deleteHandling != null
    val deleteRow = if (hasDelete) 2 else -1
    val buttonRow = if (hasDelete) 3 else 2

    var focusRow by remember { mutableIntStateOf(buttonRow) }
    var buttonIndex by remember { mutableIntStateOf(1) }
    var showDeleteConfirm by remember { mutableStateOf(false) }
    var deleteConfirmFocus by remember { mutableIntStateOf(0) }
    val nameFocusRequester = remember { FocusRequester() }
    val valueFocusRequester = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current

    val parsedValue = valueText.toIntOrNull()
    val isValueValid = parsedValue != null && parsedValue in VALUE_MIN..VALUE_MAX
    val canConfirm = nameValue.text.isNotBlank() && isValueValid

    val currentName by rememberUpdatedState(nameValue)
    val currentValueText by rememberUpdatedState(valueText)
    val currentCanConfirm by rememberUpdatedState(canConfirm)
    val currentOnConfirm by rememberUpdatedState(onConfirm)
    val currentOnDismiss by rememberUpdatedState(onDismiss)
    val currentOnValueTextChange by rememberUpdatedState(onValueTextChange)
    val currentDelete by rememberUpdatedState(deleteHandling)

    LaunchedEffect(focusRow) {
        when (focusRow) {
            CHEAT_ROW_NAME -> nameFocusRequester.requestFocus()
            CHEAT_ROW_VALUE -> valueFocusRequester.requestFocus()
            else -> focusManager.clearFocus()
        }
    }

    val inputHandler = remember {
        object : InputHandler {
            private fun submit() {
                val value = currentValueText.toIntOrNull() ?: return
                if (currentCanConfirm) currentOnConfirm(currentName.text.trim(), value)
            }

            private fun stepValue(delta: Int) {
                val value = (currentValueText.toIntOrNull() ?: 0) + delta
                currentOnValueTextChange(value.coerceIn(VALUE_MIN, VALUE_MAX).toString())
            }

            override fun onUp(): InputResult {
                if (showDeleteConfirm) return InputResult.HANDLED
                focusRow = (focusRow - 1).coerceAtLeast(CHEAT_ROW_NAME)
                return InputResult.HANDLED
            }

            override fun onDown(): InputResult {
                if (showDeleteConfirm) return InputResult.HANDLED
                focusRow = (focusRow + 1).coerceAtMost(buttonRow)
                return InputResult.HANDLED
            }

            override fun onLeft(): InputResult {
                when {
                    showDeleteConfirm -> deleteConfirmFocus = 0
                    focusRow == CHEAT_ROW_VALUE -> stepValue(-1)
                    focusRow == buttonRow -> buttonIndex = 0
                }
                return InputResult.HANDLED
            }

            override fun onRight(): InputResult {
                when {
                    showDeleteConfirm -> deleteConfirmFocus = 1
                    focusRow == CHEAT_ROW_VALUE -> stepValue(1)
                    focusRow == buttonRow -> buttonIndex = 1
                }
                return InputResult.HANDLED
            }

            override fun onConfirm(): InputResult {
                when {
                    showDeleteConfirm -> {
                        if (deleteConfirmFocus == 1) currentDelete?.onDelete?.invoke()
                        showDeleteConfirm = false
                    }
                    focusRow == CHEAT_ROW_NAME -> focusRow = CHEAT_ROW_VALUE
                    focusRow == CHEAT_ROW_VALUE -> focusRow = buttonRow
                    focusRow == deleteRow -> {
                        deleteConfirmFocus = 0
                        showDeleteConfirm = true
                    }
                    buttonIndex == 0 -> currentOnDismiss()
                    else -> submit()
                }
                return InputResult.HANDLED
            }

            override fun onBack(): InputResult {
                if (showDeleteConfirm) showDeleteConfirm = false else currentOnDismiss()
                return InputResult.HANDLED
            }

            override fun onSecondaryAction(): InputResult = InputResult.HANDLED
            override fun onContextMenu(): InputResult = InputResult.HANDLED
            override fun onPrevSection(): InputResult = InputResult.HANDLED
            override fun onNextSection(): InputResult = InputResult.HANDLED
        }
    }

    Modal(title = title, onDismiss = onDismiss) {
        Text(
            text = addressLabel,
            style = com.nendo.argosy.ui.theme.LocalArgosyType.current.body,
            color = com.nendo.argosy.ui.theme.LocalArgosyTheme.current.accentInk
        )
        Spacer(modifier = Modifier.height(Dimens.spacingMd))
        ArgosyTextField(
            value = nameValue,
            onValueChange = onNameChange,
            focused = focusRow == CHEAT_ROW_NAME,
            label = stringResource(R.string.ingame_cheats_dialog_name_label),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
            focusRequester = nameFocusRequester
        )
        Spacer(modifier = Modifier.height(Dimens.spacingSm))
        val valueInvalid = valueText.isNotEmpty() && !isValueValid
        ArgosyTextField(
            value = valueText,
            onValueChange = onValueTextChange,
            focused = focusRow == CHEAT_ROW_VALUE,
            label = stringResource(
                R.string.ingame_cheats_dialog_value_label,
                VALUE_MIN,
                VALUE_MAX
            ),
            isError = valueInvalid,
            keyboardOptions = KeyboardOptions(
                keyboardType = KeyboardType.Number,
                imeAction = ImeAction.Done
            ),
            keyboardActions = KeyboardActions(
                onDone = {
                    if (canConfirm && parsedValue != null) onConfirm(nameValue.text.trim(), parsedValue)
                }
            ),
            focusRequester = valueFocusRequester
        )
        if (valueInvalid) {
            Spacer(modifier = Modifier.height(Dimens.spacingXs))
            Text(
                text = stringResource(
                    R.string.ingame_cheats_dialog_value_error,
                    VALUE_MIN,
                    VALUE_MAX
                ),
                style = com.nendo.argosy.ui.theme.LocalArgosyType.current.caption,
                color = theme.statusCritical
            )
        }
        if (deleteHandling != null) {
            Spacer(modifier = Modifier.height(Dimens.spacingMd))
            DestructiveRow(
                label = stringResource(R.string.ingame_cheats_dialog_delete_row),
                focused = focusRow == deleteRow,
                onClick = {
                    deleteConfirmFocus = 0
                    showDeleteConfirm = true
                }
            )
        }
        Spacer(modifier = Modifier.height(Dimens.spacingLg))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(Dimens.spacingSm, Alignment.End)
        ) {
            ActionButton(
                label = stringResource(R.string.ingame_cheats_dialog_cancel),
                icon = Icons.Default.Close,
                focused = focusRow == buttonRow && buttonIndex == 0,
                onClick = onDismiss
            )
            ActionButton(
                label = confirmLabel,
                icon = Icons.Default.Check,
                focused = focusRow == buttonRow && buttonIndex == 1,
                onClick = { if (canConfirm && parsedValue != null) onConfirm(nameValue.text.trim(), parsedValue) },
                enabled = canConfirm
            )
        }
    }

    if (deleteHandling != null) {
        ArgosyConfirmModal(
            visible = showDeleteConfirm,
            title = stringResource(R.string.ingame_cheats_dialog_delete_title),
            message = stringResource(
                R.string.ingame_cheats_dialog_delete_message,
                deleteHandling.cheatName
            ),
            confirmLabel = stringResource(R.string.ingame_cheats_dialog_delete_confirm),
            destructive = true,
            onConfirm = {
                deleteHandling.onDelete()
                showDeleteConfirm = false
            },
            onDismiss = { showDeleteConfirm = false },
            focusedIndex = deleteConfirmFocus
        )
    }

    return inputHandler
}

@Composable
private fun DestructiveRow(
    label: String,
    focused: Boolean,
    onClick: () -> Unit
) {
    val danger = ColorTokens.Domain.difficulty
    val shape = RoundedCornerShape(Dimens.radiusControl)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(if (focused) danger.copy(alpha = 0.18f) else Color.Transparent)
            .clickableNoFocus(onClick = onClick)
            .padding(vertical = Dimens.spacingSm),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            style = com.nendo.argosy.ui.theme.LocalArgosyType.current.row,
            color = danger
        )
    }
}
