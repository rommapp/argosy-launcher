package com.nendo.argosy.ui.screens.settings.components

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.lifecycle.viewModelScope
import com.nendo.argosy.R
import com.nendo.argosy.ui.components.ActionPreference
import com.nendo.argosy.ui.components.keyboard.ControllerKeyboardSession
import com.nendo.argosy.ui.components.keyboard.ControllerKeyboardTapTarget
import com.nendo.argosy.ui.components.keyboard.KeyboardFieldType
import com.nendo.argosy.ui.input.InputResult
import com.nendo.argosy.ui.primitives.ArgosyTextField
import com.nendo.argosy.ui.screens.settings.AudiobookshelfForm
import com.nendo.argosy.ui.screens.settings.AudiobookshelfFormKind
import com.nendo.argosy.ui.screens.settings.SettingsViewModel
import com.nendo.argosy.ui.screens.settings.sections.openAudiobookServer
import com.nendo.argosy.ui.theme.Dimens
import com.nendo.argosy.ui.theme.LocalArgosyTheme
import com.nendo.argosy.ui.theme.LocalArgosyType

private class FormField(
    @StringRes val label: Int,
    val text: String,
    val onTextChange: (String) -> Unit,
    val type: KeyboardFieldType,
    @StringRes val placeholder: Int? = null
)

private val AudiobookshelfFormKind.fieldCount: Int
    get() = when (this) {
        AudiobookshelfFormKind.ADDRESS, AudiobookshelfFormKind.SECOND_ADDRESS -> 1
        AudiobookshelfFormKind.PASSWORD -> 2
    }

internal fun audiobookshelfFormMaxFocusIndex(form: AudiobookshelfForm): Int = form.kind.fieldCount + 1

internal fun confirmAudiobookshelfForm(
    viewModel: SettingsViewModel,
    form: AudiobookshelfForm,
    focusedIndex: Int
): InputResult {
    val submitIndex = form.kind.fieldCount
    when {
        focusedIndex < submitIndex -> viewModel.audiobookshelfDelegate.openField(focusedIndex)
        focusedIndex == submitIndex -> submit(viewModel)
        else -> closeAudiobookshelfForm(viewModel)
    }
    return InputResult.HANDLED
}

private fun submit(viewModel: SettingsViewModel) {
    viewModel.audiobookshelfDelegate.submitForm(
        scope = viewModel.viewModelScope,
        onAdded = { serverId ->
            val servers = viewModel.uiState.value.audiobookshelf.servers
            viewModel.setFocusIndex(servers.indexOfFirst { it.id == serverId }.takeIf { it >= 0 } ?: servers.size)
            openAudiobookServer(viewModel, serverId)
        },
        onSaved = { viewModel.setFocusIndex(0) }
    )
}

internal fun closeAudiobookshelfForm(viewModel: SettingsViewModel) {
    val state = viewModel.uiState.value.audiobookshelf
    viewModel.audiobookshelfDelegate.closeForm()
    viewModel.setFocusIndex(if (state.form?.kind == AudiobookshelfFormKind.ADDRESS) state.servers.size else 0)
}

@Composable
internal fun AudiobookshelfFormPane(form: AudiobookshelfForm, focusedIndex: Int, viewModel: SettingsViewModel) {
    val delegate = viewModel.audiobookshelfDelegate
    val fields = when (form.kind) {
        AudiobookshelfFormKind.ADDRESS -> listOf(
            FormField(
                label = R.string.settings_audiobookshelf_address_label,
                text = form.address,
                onTextChange = delegate::setAddress,
                type = KeyboardFieldType.URI,
                placeholder = R.string.settings_audiobookshelf_address_placeholder
            )
        )
        AudiobookshelfFormKind.SECOND_ADDRESS -> listOf(
            FormField(
                label = R.string.settings_audiobookshelf_second_label,
                text = form.address,
                onTextChange = delegate::setAddress,
                type = KeyboardFieldType.URI,
                placeholder = R.string.settings_audiobookshelf_second_placeholder
            )
        )
        AudiobookshelfFormKind.PASSWORD -> listOf(
            FormField(
                label = R.string.settings_audiobookshelf_username_label,
                text = form.username,
                onTextChange = delegate::setUsername,
                type = KeyboardFieldType.TEXT
            ),
            FormField(
                label = R.string.settings_audiobookshelf_password_label,
                text = form.password,
                onTextChange = delegate::setPassword,
                type = KeyboardFieldType.PASSWORD
            )
        )
    }

    Column(
        modifier = Modifier.padding(Dimens.spacingMd).fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(Dimens.spacingSm)
    ) {
        fields.forEachIndexed { index, field ->
            FormFieldRow(
                field = field,
                isFocused = focusedIndex == index,
                isLast = index == fields.lastIndex,
                isKeyboardOpen = form.openField == index,
                onOpen = { open ->
                    if (open) viewModel.setFocusIndex(index)
                    delegate.openField(index.takeIf { open })
                },
                onSubmit = { submit(viewModel) }
            )
        }
        if (form.kind == AudiobookshelfFormKind.SECOND_ADDRESS) {
            Text(
                text = stringResource(R.string.settings_audiobookshelf_second_hint),
                color = LocalArgosyTheme.current.textSecondary,
                style = LocalArgosyType.current.caption,
                modifier = Modifier.padding(start = Dimens.spacingSm)
            )
        }
        if (form.errorRes != null) {
            Text(
                text = stringResource(form.errorRes),
                color = LocalArgosyTheme.current.statusCritical,
                style = LocalArgosyType.current.caption,
                modifier = Modifier.padding(start = Dimens.spacingSm)
            )
        }
        Spacer(modifier = Modifier.height(Dimens.spacingSm))
        ActionPreference(
            title = stringResource(submitLabel(form)),
            isFocused = focusedIndex == fields.size,
            isEnabled = !form.isBusy,
            onClick = { submit(viewModel) }
        )
        ActionPreference(
            title = stringResource(R.string.settings_audiobookshelf_form_cancel),
            isFocused = focusedIndex == fields.size + 1,
            onClick = { closeAudiobookshelfForm(viewModel) }
        )
    }
}

@StringRes
private fun submitLabel(form: AudiobookshelfForm): Int = when (form.kind) {
    AudiobookshelfFormKind.ADDRESS, AudiobookshelfFormKind.SECOND_ADDRESS ->
        if (form.isBusy) R.string.settings_audiobookshelf_address_saving else R.string.settings_audiobookshelf_address_save
    AudiobookshelfFormKind.PASSWORD ->
        if (form.isBusy) R.string.settings_audiobookshelf_password_busy else R.string.settings_audiobookshelf_password_submit
}

@Composable
private fun FormFieldRow(
    field: FormField,
    isFocused: Boolean,
    isLast: Boolean,
    isKeyboardOpen: Boolean,
    onOpen: (Boolean) -> Unit,
    onSubmit: () -> Unit
) {
    val keyboard = LocalSoftwareKeyboardController.current
    val label = stringResource(field.label)
    val placeholder = field.placeholder?.let { stringResource(it) }
    val isPassword = field.type == KeyboardFieldType.PASSWORD

    ControllerKeyboardSession(
        open = isKeyboardOpen,
        label = label,
        text = field.text,
        onTextChange = field.onTextChange,
        onSubmit = {
            onOpen(false)
            if (isLast) onSubmit()
        },
        onClose = { onOpen(false) },
        submitLabel = stringResource(R.string.settings_audiobookshelf_keyboard_submit),
        placeholder = placeholder,
        fieldType = field.type
    )
    ControllerKeyboardTapTarget(onTap = { onOpen(true) }, modifier = Modifier.fillMaxWidth()) {
        ArgosyTextField(
            value = field.text,
            onValueChange = field.onTextChange,
            focused = isFocused,
            label = label,
            placeholder = placeholder,
            visualTransformation = if (isPassword) PasswordVisualTransformation() else VisualTransformation.None,
            keyboardOptions = KeyboardOptions(
                keyboardType = when (field.type) {
                    KeyboardFieldType.URI -> KeyboardType.Uri
                    KeyboardFieldType.PASSWORD -> KeyboardType.Password
                    else -> KeyboardType.Text
                },
                imeAction = if (isLast) ImeAction.Go else ImeAction.Next
            ),
            keyboardActions = KeyboardActions(
                onGo = {
                    keyboard?.hide()
                    onSubmit()
                }
            ),
            onFocusChanged = { if (it.isFocused) onOpen(false) }
        )
    }
}
