package com.nendo.argosy.ui.screens.settings.sections

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.nendo.argosy.R
import com.nendo.argosy.ui.primitives.rowRestFill
import com.nendo.argosy.ui.screens.settings.SettingsUiState
import com.nendo.argosy.ui.screens.settings.SettingsViewModel
import com.nendo.argosy.ui.screens.settings.components.JellyfinConfigForm
import com.nendo.argosy.ui.screens.settings.components.JellyfinSignInForm
import com.nendo.argosy.ui.screens.settings.components.SettingsSectionPane
import com.nendo.argosy.ui.theme.Dimens
import com.nendo.argosy.ui.theme.LocalArgosyTheme
import com.nendo.argosy.ui.theme.LocalArgosyType

@Composable
fun JellyfinSection(uiState: SettingsUiState, viewModel: SettingsViewModel) {
    when {
        uiState.jellyfin.configuring -> JellyfinConfigForm(uiState, viewModel)
        uiState.jellyfin.showLoginForm -> JellyfinSignInForm(uiState, viewModel)
        else -> SettingsSectionPane(jellyfinSettings, uiState, viewModel)
    }
}

@Composable
internal fun QuickConnectCodePanel(code: String) {
    val theme = LocalArgosyTheme.current
    val type = LocalArgosyType.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(rowRestFill(), RoundedCornerShape(Dimens.radiusControl))
            .padding(Dimens.spacingMd),
        verticalArrangement = Arrangement.spacedBy(Dimens.spacingXs)
    ) {
        Text(
            text = stringResource(R.string.settings_jellyfin_quick_connect_label),
            style = type.body,
            color = theme.textSecondary
        )
        Text(
            text = code,
            style = type.screenTitle,
            color = theme.accentInk
        )
        Text(
            text = stringResource(R.string.settings_jellyfin_quick_connect_message),
            style = type.caption,
            color = theme.textSecondary
        )
    }
}

@Composable
internal fun SignInErrorPanel(message: String) {
    Text(
        text = message,
        style = LocalArgosyType.current.caption,
        color = LocalArgosyTheme.current.statusCritical,
        modifier = Modifier.padding(horizontal = Dimens.spacingMd)
    )
}
