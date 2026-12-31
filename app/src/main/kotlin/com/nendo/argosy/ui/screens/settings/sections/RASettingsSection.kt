package com.nendo.argosy.ui.screens.settings.sections

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.Person
import com.nendo.argosy.ui.primitives.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import com.nendo.argosy.R
import com.nendo.argosy.ui.components.ActionPreference
import com.nendo.argosy.ui.primitives.rowRestFill
import com.nendo.argosy.ui.components.keyboard.ControllerKeyboardSession
import com.nendo.argosy.ui.components.keyboard.ControllerKeyboardTapTarget
import com.nendo.argosy.ui.components.keyboard.KeyboardFieldType
import com.nendo.argosy.ui.screens.settings.RASettingsState
import com.nendo.argosy.ui.screens.settings.SettingsUiState
import com.nendo.argosy.ui.screens.settings.SettingsViewModel
import com.nendo.argosy.ui.primitives.ArgosyTextField
import com.nendo.argosy.ui.screens.settings.components.SettingsSectionPane
import com.nendo.argosy.ui.theme.generated.ColorTokens
import com.nendo.argosy.ui.theme.Dimens
import com.nendo.argosy.ui.theme.LocalArgosyTheme
import com.nendo.argosy.ui.theme.LocalArgosyType

private const val RA_LOGIN_USERNAME_FIELD = 0
private const val RA_LOGIN_PASSWORD_FIELD = 1

@Composable
fun RASettingsSection(
    uiState: SettingsUiState,
    viewModel: SettingsViewModel
) {
    if (raFormOpen(uiState)) {
        Box(modifier = Modifier.fillMaxSize()) {
            RALoginForm(
                raState = uiState.retroAchievements,
                focusedIndex = uiState.focusedIndex,
                viewModel = viewModel
            )
        }
    } else {
        SettingsSectionPane(raSettings, uiState, viewModel)
    }
}

@Composable
private fun RALoginForm(
    raState: RASettingsState,
    focusedIndex: Int,
    viewModel: SettingsViewModel
) {
    var keyboardField by remember { mutableStateOf<Int?>(null) }

    LaunchedEffect(raState.focusField) {
        when (raState.focusField) {
            RA_LOGIN_USERNAME_FIELD, RA_LOGIN_PASSWORD_FIELD -> keyboardField = raState.focusField
        }
        if (raState.focusField != null) {
            viewModel.clearRAFocusField()
        }
    }

    ControllerKeyboardSession(
        open = keyboardField == RA_LOGIN_USERNAME_FIELD,
        label = stringResource(R.string.settings_ra_login_username_label),
        text = raState.loginUsername,
        onTextChange = { viewModel.setRALoginUsername(it) },
        onSubmit = { keyboardField = null },
        onClose = { keyboardField = null },
        submitLabel = stringResource(R.string.settings_ra_login_username_keyboard_submit)
    )
    ControllerKeyboardSession(
        open = keyboardField == RA_LOGIN_PASSWORD_FIELD,
        label = stringResource(R.string.settings_ra_login_password_label),
        text = raState.loginPassword,
        onTextChange = { viewModel.setRALoginPassword(it) },
        onSubmit = { keyboardField = null },
        onClose = { keyboardField = null },
        submitLabel = stringResource(R.string.settings_ra_login_password_keyboard_submit),
        fieldType = KeyboardFieldType.PASSWORD
    )

    Column(
        modifier = Modifier
            .padding(Dimens.spacingMd)
            .fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(Dimens.spacingSm)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(rowRestFill(), RoundedCornerShape(Dimens.radiusControl))
                .padding(Dimens.spacingMd),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Default.EmojiEvents,
                contentDescription = null,
                tint = ColorTokens.Domain.ratingStar,
                modifier = Modifier.size(Dimens.iconMd)
            )
            Spacer(modifier = Modifier.width(Dimens.spacingSm))
            Text(
                text = stringResource(R.string.settings_ra_login_form_title),
                style = LocalArgosyType.current.sectionTitle,
                color = ColorTokens.Domain.ratingStar
            )
        }

        Spacer(modifier = Modifier.height(Dimens.spacingSm))

        ControllerKeyboardTapTarget(
            onTap = {
                viewModel.setFocusIndex(RA_LOGIN_USERNAME_FIELD)
                viewModel.raDelegate.setFocusField(RA_LOGIN_USERNAME_FIELD)
            },
            modifier = Modifier.fillMaxWidth()
        ) {
            ArgosyTextField(
                value = raState.loginUsername,
                onValueChange = { viewModel.setRALoginUsername(it) },
                focused = focusedIndex == RA_LOGIN_USERNAME_FIELD,
                label = stringResource(R.string.settings_ra_login_username_label),
                leadingIcon = Icons.Default.Person,
                onFocusChanged = { if (it.isFocused) keyboardField = null }
            )
        }

        ControllerKeyboardTapTarget(
            onTap = {
                viewModel.setFocusIndex(RA_LOGIN_PASSWORD_FIELD)
                viewModel.raDelegate.setFocusField(RA_LOGIN_PASSWORD_FIELD)
            },
            modifier = Modifier.fillMaxWidth()
        ) {
            ArgosyTextField(
                value = raState.loginPassword,
                onValueChange = { viewModel.setRALoginPassword(it) },
                focused = focusedIndex == RA_LOGIN_PASSWORD_FIELD,
                label = stringResource(R.string.settings_ra_login_password_label),
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                onFocusChanged = { if (it.isFocused) keyboardField = null }
            )
        }

        if (raState.loginError != null) {
            Text(
                text = raState.loginError,
                color = LocalArgosyTheme.current.statusCritical,
                style = LocalArgosyType.current.caption,
                modifier = Modifier.padding(start = Dimens.spacingSm)
            )
        }

        Spacer(modifier = Modifier.height(Dimens.spacingSm))

        ActionPreference(
            title = if (raState.isLoggingIn) {
                stringResource(R.string.settings_ra_login_submit_title_busy)
            } else {
                stringResource(R.string.settings_ra_login_submit_title)
            },
            isFocused = focusedIndex == 2,
            onClick = { viewModel.loginToRA() }
        )

        ActionPreference(
            title = stringResource(R.string.settings_ra_login_cancel_title),
            isFocused = focusedIndex == 3,
            onClick = { viewModel.hideRALoginForm() }
        )
    }
}
