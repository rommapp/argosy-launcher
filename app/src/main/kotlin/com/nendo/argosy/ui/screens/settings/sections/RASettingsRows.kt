package com.nendo.argosy.ui.screens.settings.sections

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Login
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Sync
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
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.lifecycle.viewModelScope
import com.nendo.argosy.R
import com.nendo.argosy.core.input.SoundType
import com.nendo.argosy.data.remote.ra.RAHardcorePolicy
import com.nendo.argosy.ui.components.keyboard.ControllerKeyboardSession
import com.nendo.argosy.ui.components.keyboard.ControllerKeyboardTapTarget
import com.nendo.argosy.ui.components.keyboard.KeyboardFieldType
import com.nendo.argosy.ui.input.InputResult
import com.nendo.argosy.ui.primitives.ArgosyTextField
import com.nendo.argosy.ui.primitives.GroupHeader
import com.nendo.argosy.ui.primitives.rowRestFill
import com.nendo.argosy.ui.screens.settings.RASettingsState
import com.nendo.argosy.ui.screens.settings.SettingsUiState
import com.nendo.argosy.ui.screens.settings.SettingsViewModel
import com.nendo.argosy.ui.screens.settings.menu.ActionStatus
import com.nendo.argosy.ui.screens.settings.menu.SettingsGroup
import com.nendo.argosy.ui.screens.settings.menu.SettingsItem
import com.nendo.argosy.ui.screens.settings.menu.SettingsRow
import com.nendo.argosy.ui.screens.settings.menu.SettingsSectionList
import com.nendo.argosy.ui.screens.settings.routeLogoutFromRA
import com.nendo.argosy.ui.screens.settings.routeSetBuiltinDefaultToHardcore
import com.nendo.argosy.ui.screens.settings.routeSetRAProxyEnabled
import com.nendo.argosy.ui.screens.settings.routeShowRALoginForm
import com.nendo.argosy.ui.theme.Dimens
import com.nendo.argosy.ui.theme.LocalArgosyTheme
import com.nendo.argosy.ui.theme.LocalArgosyType
import com.nendo.argosy.ui.theme.generated.ColorTokens

private const val PLAY_MODE_ASK = "ask"
private const val PLAY_MODE_CASUAL = "casual"
private const val PLAY_MODE_HARDCORE = "hardcore"
private const val PROXY_ADDRESS_EXAMPLE = "127.0.0.1:8080"
private const val INTRO_ICON_ALPHA = 0.6f

private val playModes = listOf(PLAY_MODE_ASK, PLAY_MODE_CASUAL, PLAY_MODE_HARDCORE)

internal val raWebApiKeyRow: SettingsRow = SettingsRow.Action(
    key = "raWebApiKey",
    labelRes = R.string.settings_ra_web_api_key_title,
    icon = Icons.Default.Key,
    perform = { it.raDelegate.openWebApiKeyEditor() },
    subtitle = { stringResource(R.string.settings_ra_web_api_key_subtitle) },
    trailingText = { raWebApiKeyValue(it.retroAchievements) },
    confirmResult = InputResult.handled(SoundType.OPEN_MODAL),
    visibleWhen = { it.retroAchievements.isLoggedIn }
)

internal val raProxyToggleRow: SettingsRow = SettingsRow.Toggle(
    key = "raProxyToggle",
    labelRes = R.string.settings_ra_proxy_title,
    isOn = { it.retroAchievements.proxyEnabled },
    change = ::routeSetRAProxyEnabled,
    subtitle = { stringResource(R.string.settings_ra_proxy_subtitle) },
    confirmResult = { InputResult.HANDLED }
)

internal val raSettings = SettingsSectionList(
    spacedGroups = true,
    compactHeadings = true,
    groups = listOf(
        SettingsGroup(
            key = "raStatus",
            titleRes = null,
            items = statusItems()
        ),
        SettingsGroup(
            key = "raLogin",
            titleRes = null,
            items = listOf(
                SettingsRow.Action(
                    key = "raLogin",
                    labelRes = R.string.settings_ra_login_row_title,
                    icon = Icons.AutoMirrored.Filled.Login,
                    perform = ::routeShowRALoginForm,
                    visibleWhen = { !it.retroAchievements.isLoggedIn }
                )
            )
        ),
        SettingsGroup(
            key = "raAccount",
            titleRes = R.string.settings_ra_section_account,
            items = listOf(logoutRow(), raWebApiKeyRow, playModeRow(), lockedPlayModeRow())
        ),
        SettingsGroup(
            key = "raProxy",
            titleRes = R.string.settings_ra_section_offline_proxy,
            items = listOf(raProxyToggleRow, proxyFieldRow())
        ),
        SettingsGroup(
            key = "raRetroArch",
            titleRes = R.string.settings_ra_section_retroarch,
            items = listOf(
                SettingsRow.Action(
                    key = "raPushToRetroArch",
                    labelRes = R.string.settings_ra_push_retroarch_title,
                    icon = Icons.Default.Sync,
                    perform = { it.pushRACredentialsToRetroArch() },
                    subtitle = { stringResource(R.string.settings_ra_push_retroarch_subtitle) },
                    visibleWhen = { it.retroAchievements.isLoggedIn && it.retroAchievements.canPushToRetroArch }
                )
            )
        )
    )
)

internal fun raFormOpen(state: SettingsUiState): Boolean = state.retroAchievements.showLoginForm

private fun statusItems(): List<SettingsItem> = listOf(
    SettingsItem.Display(
        key = "raSignedIn",
        visibleWhen = { it.retroAchievements.isLoggedIn },
        content = { SignedInCard(it.retroAchievements.username) }
    ),
    SettingsItem.Display(
        key = "raPendingSync",
        visibleWhen = { it.retroAchievements.isLoggedIn && it.retroAchievements.pendingAchievementsCount > 0 },
        content = { PendingSync(it.retroAchievements.pendingAchievementsCount) }
    ),
    SettingsItem.Display(
        key = "raIntro",
        visibleWhen = { !it.retroAchievements.isLoggedIn },
        content = { IntroCard() }
    )
)

private fun logoutRow(): SettingsRow = SettingsRow.StatusAction(
    key = "raLogout",
    labelRes = R.string.settings_ra_logout_title,
    status = { state ->
        ActionStatus(
            titleRes = R.string.settings_ra_logout_title_busy.takeIf { state.retroAchievements.isLoggingOut },
            icon = Icons.AutoMirrored.Filled.Logout,
            isEnabled = !state.retroAchievements.isLoggingOut
        )
    },
    perform = { vm, _ -> routeLogoutFromRA(vm) },
    visibleWhen = { it.retroAchievements.isLoggedIn }
)

private fun playModeRow(): SettingsRow = SettingsRow.Choice(
    key = "raPlayMode",
    labelRes = R.string.settings_ra_play_mode_title,
    options = playModes,
    optionLabelRes = ::playModeLabelRes,
    current = { state -> state.retroAchievements.defaultToHardcore.takeIf { it in playModes } ?: PLAY_MODE_ASK },
    change = ::routeSetBuiltinDefaultToHardcore,
    subtitle = { stringResource(raPlayModeSubtitleRes(it.retroAchievements.defaultToHardcore)) },
    visibleWhen = { it.retroAchievements.isLoggedIn && it.syncSettings.secureSaves }
)

private fun lockedPlayModeRow(): SettingsRow = SettingsRow.StatusAction(
    key = "raPlayModeLocked",
    labelRes = R.string.settings_ra_play_mode_title,
    status = { ActionStatus(isEnabled = false) },
    perform = { _, _ -> },
    subtitle = { stringResource(R.string.settings_ra_play_mode_subtitle_locked) },
    visibleWhen = { it.retroAchievements.isLoggedIn && !it.syncSettings.secureSaves }
)

private fun proxyFieldRow(): SettingsRow = SettingsRow.Custom(
    key = "raProxyField",
    labelRes = R.string.settings_ra_proxy_address_label,
    onConfirm = { vm, state ->
        vm.raDelegate.setFocusField(state.focusedIndex)
        InputResult.HANDLED
    },
    onAdjust = { _, _, _ -> InputResult.UNHANDLED },
    visibleWhen = { it.retroAchievements.proxyEnabled },
    content = { uiState, viewModel, isFocused, focusIndex ->
        ProxyAddressField(uiState.retroAchievements, viewModel, isFocused, focusIndex)
    }
)

@StringRes
private fun playModeLabelRes(mode: String): Int = when (mode) {
    PLAY_MODE_CASUAL -> R.string.settings_ra_play_mode_casual
    PLAY_MODE_HARDCORE -> R.string.settings_ra_play_mode_hardcore
    else -> R.string.settings_ra_play_mode_ask
}

@StringRes
internal fun raPlayModeSubtitleRes(
    modeToken: String,
    hardcoreAccepted: Boolean = RAHardcorePolicy.ACCEPTS_ARGOSY_HARDCORE
): Int = when (modeToken) {
    PLAY_MODE_ASK -> R.string.settings_ra_play_mode_subtitle_ask
    PLAY_MODE_CASUAL -> R.string.settings_ra_play_mode_subtitle_casual
    PLAY_MODE_HARDCORE -> if (hardcoreAccepted) {
        R.string.settings_ra_play_mode_subtitle_hardcore
    } else {
        R.string.settings_ra_play_mode_subtitle_hardcore_softcore_unlocks
    }
    else -> R.string.settings_ra_play_mode_subtitle_default
}

@Composable
internal fun raWebApiKeyValue(ra: RASettingsState): String {
    val suffix = ra.webApiKeySuffix
    return when {
        !ra.hasWebApiKey -> stringResource(R.string.settings_ra_web_api_key_value_not_set)
        ra.webApiKeyRejected -> stringResource(R.string.settings_ra_web_api_key_value_rejected)
        suffix != null -> stringResource(R.string.settings_ra_web_api_key_value_saved, suffix)
        else -> stringResource(R.string.settings_ra_web_api_key_value_saved_short)
    }
}

@Composable
private fun ProxyAddressField(
    ra: RASettingsState,
    viewModel: SettingsViewModel,
    isFocused: Boolean,
    focusIndex: Int
) {
    var keyboardOpen by remember { mutableStateOf(false) }
    val onAddressChange = { address: String ->
        viewModel.raDelegate.setProxyAddress(viewModel.viewModelScope, address)
    }
    LaunchedEffect(ra.focusField) {
        if (ra.focusField == focusIndex) {
            keyboardOpen = true
            viewModel.clearRAFocusField()
        }
    }
    ControllerKeyboardSession(
        open = keyboardOpen,
        label = stringResource(R.string.settings_ra_proxy_address_label),
        text = ra.proxyAddress,
        onTextChange = onAddressChange,
        onSubmit = { keyboardOpen = false },
        onClose = { keyboardOpen = false },
        submitLabel = stringResource(R.string.settings_ra_proxy_address_keyboard_submit),
        placeholder = PROXY_ADDRESS_EXAMPLE,
        fieldType = KeyboardFieldType.URI
    )
    ControllerKeyboardTapTarget(
        onTap = { viewModel.raDelegate.setFocusField(focusIndex) },
        modifier = Modifier.fillMaxWidth()
    ) {
        ArgosyTextField(
            value = ra.proxyAddress,
            onValueChange = onAddressChange,
            focused = isFocused,
            label = stringResource(R.string.settings_ra_proxy_address_label),
            placeholder = PROXY_ADDRESS_EXAMPLE,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
            onFocusChanged = { if (it.isFocused) keyboardOpen = false }
        )
    }
}

@Composable
private fun statusCardModifier(): Modifier = Modifier
    .fillMaxWidth()
    .background(rowRestFill(), RoundedCornerShape(Dimens.radiusControl))
    .padding(Dimens.spacingMd)

@Composable
private fun SignedInCard(username: String?) {
    val theme = LocalArgosyTheme.current
    val type = LocalArgosyType.current
    Row(modifier = statusCardModifier(), verticalAlignment = Alignment.CenterVertically) {
        Icon(
            imageVector = Icons.Default.EmojiEvents,
            contentDescription = null,
            tint = ColorTokens.Domain.ratingStar,
            modifier = Modifier.size(Dimens.iconLg)
        )
        Spacer(modifier = Modifier.width(Dimens.spacingMd))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = stringResource(R.string.settings_ra_logged_in_label),
                style = type.caption,
                color = theme.textSecondary
            )
            Text(
                text = username ?: stringResource(R.string.settings_ra_username_unknown),
                style = type.sectionTitle,
                color = ColorTokens.Domain.ratingStar
            )
        }
        Icon(
            imageVector = Icons.Default.CheckCircle,
            contentDescription = stringResource(R.string.settings_ra_connected_icon_description),
            tint = theme.statusGood,
            modifier = Modifier.size(Dimens.iconMd)
        )
    }
}

@Composable
private fun PendingSync(count: Int) {
    Spacer(modifier = Modifier.height(Dimens.spacingMd))
    GroupHeader(stringResource(R.string.settings_ra_section_pending_sync))
    Spacer(modifier = Modifier.height(Dimens.spacingSm))
    Row(modifier = statusCardModifier(), verticalAlignment = Alignment.CenterVertically) {
        Text(
            text = pluralStringResource(R.plurals.settings_ra_pending_sync_count, count, count),
            style = LocalArgosyType.current.body,
            color = LocalArgosyTheme.current.textPrimary
        )
    }
}

@Composable
private fun IntroCard() {
    val theme = LocalArgosyTheme.current
    val type = LocalArgosyType.current
    Row(modifier = statusCardModifier(), verticalAlignment = Alignment.CenterVertically) {
        Icon(
            imageVector = Icons.Default.EmojiEvents,
            contentDescription = null,
            tint = ColorTokens.Domain.ratingStar.copy(alpha = INTRO_ICON_ALPHA),
            modifier = Modifier.size(Dimens.iconLg)
        )
        Spacer(modifier = Modifier.width(Dimens.spacingMd))
        Column {
            Text(
                text = stringResource(R.string.settings_ra_intro_title),
                style = type.sectionTitle,
                color = theme.textPrimary
            )
            Text(
                text = stringResource(R.string.settings_ra_intro_subtitle),
                style = type.caption,
                color = theme.textSecondary
            )
        }
    }
}
