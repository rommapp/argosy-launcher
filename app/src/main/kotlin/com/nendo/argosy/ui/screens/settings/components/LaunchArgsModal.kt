package com.nendo.argosy.ui.screens.settings.components

import android.content.Intent
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.nendo.argosy.R
import com.nendo.argosy.core.input.SoundType
import com.nendo.argosy.data.emulator.LaunchMethod
import com.nendo.argosy.data.emulator.RomBindingFormat
import com.nendo.argosy.ui.components.Modal
import com.nendo.argosy.ui.components.TEXT_ENTRY_CANCEL_BUTTON
import com.nendo.argosy.ui.components.TEXT_ENTRY_CONFIRM_BUTTON
import com.nendo.argosy.ui.components.TextEntryFocus
import com.nendo.argosy.ui.components.TextEntryModal
import com.nendo.argosy.ui.components.TextEntryRow
import com.nendo.argosy.ui.input.InputHandler
import com.nendo.argosy.ui.input.InputResult
import com.nendo.argosy.ui.input.LocalInputDispatcher
import com.nendo.argosy.ui.primitives.OptionItem
import com.nendo.argosy.ui.screens.settings.LaunchArgsModalState
import com.nendo.argosy.ui.screens.settings.LaunchArgsRow
import com.nendo.argosy.ui.screens.settings.launchArgsModalRows
import com.nendo.argosy.ui.theme.Dimens

@Composable
fun LaunchArgsModal(
    state: LaunchArgsModalState,
    onCycleDataBinding: () -> Unit,
    onCycleExtraBinding: () -> Unit,
    onCycleClipDataBinding: () -> Unit,
    onToggleFlag: (Int) -> Unit,
    onCycleMimeType: () -> Unit,
    onOpenCustomExtras: () -> Unit,
    onSaveCustomExtras: (String) -> Unit,
    onDismissCustomExtras: () -> Unit,
    onDismiss: () -> Unit
) {
    val rows = launchArgsModalRows(state)

    val hasOverride = state.override?.hasAnyOverride() == true
    Modal(
        title = stringResource(R.string.settings_launch_args_title, state.platformName, state.emulatorName),
        baseWidth = Dimens.modalWidthXl,
        onDismiss = onDismiss,
        footerHints = buildList {
            add(com.nendo.argosy.ui.components.InputButton.A to stringResource(R.string.settings_launch_args_hint_change))
            add(com.nendo.argosy.ui.components.InputButton.Y to stringResource(R.string.settings_launch_args_hint_reset_field))
            if (hasOverride) {
                add(com.nendo.argosy.ui.components.InputButton.X to stringResource(R.string.settings_launch_args_hint_reset_all))
            }
            add(com.nendo.argosy.ui.components.InputButton.B to stringResource(R.string.settings_launch_args_hint_back))
        }
    ) {
        Text(
            text = stringResource(R.string.settings_launch_args_intro),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(bottom = Dimens.spacingMd)
        )

        val listState = rememberLazyListState()
        com.nendo.argosy.ui.components.FocusedScroll(listState = listState, focusedIndex = state.focusIndex)

        LazyColumn(
            state = listState,
            modifier = Modifier.weight(1f, fill = false)
        ) {
            rows.forEachIndexed { index, row ->
                item(key = "row_$index") {
                    val focused = index == state.focusIndex
                    val customBadge = stringResource(R.string.settings_launch_args_custom_badge)
                    when (row) {
                        is LaunchArgsRow.DataBinding -> OptionItem(
                            label = stringResource(R.string.settings_launch_args_data_uri_label),
                            value = bindingLabel(state.override?.dataBinding, state.defaultDataBinding),
                            subtext = stringResource(R.string.settings_launch_args_data_uri_subtitle),
                            badge = customBadge.takeIf { state.override?.dataBinding != null },
                            isFocused = focused,
                            onClick = onCycleDataBinding
                        )
                        is LaunchArgsRow.ExtraBinding -> OptionItem(
                            label = stringResource(R.string.settings_launch_args_extras_label),
                            value = bindingLabel(state.override?.extraBinding, state.defaultExtraBinding),
                            subtext = stringResource(R.string.settings_launch_args_extras_subtitle),
                            badge = customBadge.takeIf { state.override?.extraBinding != null },
                            isFocused = focused,
                            onClick = onCycleExtraBinding
                        )
                        is LaunchArgsRow.ClipDataBinding -> OptionItem(
                            label = stringResource(R.string.settings_launch_args_clip_data_uri_label),
                            value = bindingLabel(state.override?.clipDataBinding, state.defaultClipDataBinding),
                            subtext = stringResource(R.string.settings_launch_args_clip_data_uri_subtitle),
                            badge = customBadge.takeIf { state.override?.clipDataBinding != null },
                            isFocused = focused,
                            onClick = onCycleClipDataBinding
                        )
                        is LaunchArgsRow.LockedBinding -> OptionItem(
                            label = stringResource(row.labelRes),
                            value = row.value,
                            subtext = stringResource(R.string.settings_launch_args_locked_binding_subtitle),
                            isFocused = focused
                        )
                        is LaunchArgsRow.Flag -> {
                            val mask = state.override?.intentFlagsMask ?: state.defaultFlagsMask
                            val isOn = (mask and row.bit) != 0
                            OptionItem(
                                label = stringResource(row.labelRes),
                                value = if (isOn) {
                                    stringResource(R.string.settings_launch_args_flag_on)
                                } else {
                                    stringResource(R.string.settings_launch_args_flag_off)
                                },
                                subtext = flagSubtext(row.bit),
                                badge = customBadge.takeIf { state.override?.intentFlagsMask != null },
                                isFocused = focused,
                                onClick = { onToggleFlag(row.bit) }
                            )
                        }
                        is LaunchArgsRow.MimeType -> OptionItem(
                            label = stringResource(R.string.settings_launch_args_mime_type_label),
                            value = state.override?.mimeType ?: stringResource(
                                R.string.settings_launch_args_mime_type_default,
                                state.defaultMimeType ?: "*/*"
                            ),
                            subtext = stringResource(R.string.settings_launch_args_mime_type_subtitle),
                            badge = customBadge.takeIf { state.override?.mimeType != null },
                            isFocused = focused,
                            onClick = onCycleMimeType
                        )
                        is LaunchArgsRow.CustomExtras -> OptionItem(
                            label = stringResource(R.string.settings_launch_args_custom_extras_label),
                            value = state.override?.customExtras?.takeIf { it.isNotBlank() }
                                ?: stringResource(R.string.settings_launch_args_custom_extras_none),
                            subtext = stringResource(R.string.settings_launch_args_custom_extras_subtitle),
                            badge = customBadge.takeIf { !state.override?.customExtras.isNullOrBlank() },
                            isFocused = focused,
                            onClick = onOpenCustomExtras
                        )
                    }
                }
            }
        }
    }

    if (state.showCustomExtrasInput) {
        CustomExtrasModal(
            initialValue = state.override?.customExtras.orEmpty(),
            onSubmit = onSaveCustomExtras,
            onDismiss = onDismissCustomExtras
        )
    }
}

@Composable
private fun CustomExtrasModal(
    initialValue: String,
    onSubmit: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val inputDispatcher = LocalInputDispatcher.current
    var text by remember { mutableStateOf(initialValue) }
    var focus by remember { mutableStateOf(TextEntryFocus()) }
    val currentText by rememberUpdatedState(text)
    val currentOnSubmit by rememberUpdatedState(onSubmit)
    val currentOnDismiss by rememberUpdatedState(onDismiss)

    val inputHandler = remember {
        object : InputHandler {
            override fun onUp(): InputResult {
                focus = focus.copy(row = TextEntryRow.FIELD)
                return InputResult.HANDLED
            }

            override fun onDown(): InputResult {
                focus = focus.copy(row = TextEntryRow.BUTTONS)
                return InputResult.HANDLED
            }

            override fun onLeft(): InputResult {
                if (focus.row == TextEntryRow.BUTTONS) focus = focus.copy(buttonIndex = TEXT_ENTRY_CANCEL_BUTTON)
                return InputResult.HANDLED
            }

            override fun onRight(): InputResult {
                if (focus.row == TextEntryRow.BUTTONS) focus = focus.copy(buttonIndex = TEXT_ENTRY_CONFIRM_BUTTON)
                return InputResult.HANDLED
            }

            override fun onConfirm(): InputResult {
                when {
                    focus.row == TextEntryRow.FIELD -> focus = focus.requestKeyboard()
                    focus.buttonIndex == TEXT_ENTRY_CANCEL_BUTTON -> currentOnDismiss()
                    else -> currentOnSubmit(currentText)
                }
                return InputResult.HANDLED
            }

            override fun onBack(): InputResult {
                currentOnDismiss()
                return InputResult.handled(SoundType.CLOSE_MODAL)
            }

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
        }
    }

    com.nendo.argosy.ui.input.ModalInputEffect(active = true, handler = inputHandler, inputDispatcher = inputDispatcher)

    TextEntryModal(
        title = stringResource(R.string.settings_launch_args_custom_extras_title),
        label = stringResource(R.string.settings_launch_args_custom_extras_title),
        confirmLabel = stringResource(R.string.settings_launch_args_custom_extras_save_hint),
        cancelLabel = stringResource(R.string.settings_launch_args_custom_extras_cancel_hint),
        text = text,
        onTextChange = { text = it },
        onDismiss = onDismiss,
        onSubmit = { onSubmit(text) },
        focus = focus,
        placeholder = stringResource(R.string.settings_launch_args_custom_extras_placeholder),
        message = stringResource(R.string.settings_launch_args_custom_extras_help),
        canSubmit = true
    )
}

private fun methodLabel(override: String?, defaultName: String): String = when (override) {
    null -> "Default (${defaultName.lowercase().replaceFirstChar { it.uppercase() }})"
    LaunchMethod.INTENT.name -> "Intent"
    LaunchMethod.SHELL.name -> "Shell (am start)"
    else -> "Default"
}

@Composable
private fun bindingLabel(override: String?, defaultLabel: String): String = when (override) {
    null -> stringResource(R.string.settings_launch_args_binding_default, defaultLabel)
    RomBindingFormat.NONE.name -> stringResource(R.string.settings_launch_args_binding_none)
    RomBindingFormat.ABSOLUTE_PATH.name -> stringResource(R.string.settings_launch_args_binding_absolute_path)
    RomBindingFormat.FILE_PROVIDER.name -> stringResource(R.string.settings_launch_args_binding_file_provider)
    RomBindingFormat.DOCUMENT_URI.name -> stringResource(R.string.settings_launch_args_binding_document_uri)
    else -> stringResource(R.string.settings_launch_args_binding_default, defaultLabel)
}

@Composable
private fun flagSubtext(bit: Int): String = when (bit) {
    Intent.FLAG_ACTIVITY_NEW_TASK -> stringResource(R.string.settings_launch_args_flag_new_task_subtitle)
    Intent.FLAG_ACTIVITY_CLEAR_TASK -> stringResource(R.string.settings_launch_args_flag_clear_task_subtitle)
    Intent.FLAG_ACTIVITY_NO_HISTORY -> stringResource(R.string.settings_launch_args_flag_no_history_subtitle)
    Intent.FLAG_ACTIVITY_SINGLE_TOP -> stringResource(R.string.settings_launch_args_flag_single_top_subtitle)
    Intent.FLAG_GRANT_READ_URI_PERMISSION -> stringResource(R.string.settings_launch_args_flag_grant_uri_subtitle)
    Intent.FLAG_ACTIVITY_CLEAR_TOP -> stringResource(R.string.settings_launch_args_flag_clear_top_subtitle)
    else -> ""
}

