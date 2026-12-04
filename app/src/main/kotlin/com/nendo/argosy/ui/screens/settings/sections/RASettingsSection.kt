package com.nendo.argosy.ui.screens.settings.sections

import androidx.annotation.StringRes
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Login
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.nendo.argosy.R
import com.nendo.argosy.data.remote.ra.RAHardcorePolicy
import com.nendo.argosy.ui.components.ActionPreference
import com.nendo.argosy.ui.components.CyclePreference
import com.nendo.argosy.ui.components.FocusedScroll
import com.nendo.argosy.ui.components.SwitchPreference
import com.nendo.argosy.ui.components.keyboard.ControllerKeyboardSession
import com.nendo.argosy.ui.components.keyboard.ControllerKeyboardTapTarget
import com.nendo.argosy.ui.components.keyboard.KeyboardFieldType
import com.nendo.argosy.ui.screens.settings.RASettingsState
import com.nendo.argosy.ui.screens.settings.SettingsUiState
import com.nendo.argosy.ui.screens.settings.SettingsViewModel
import com.nendo.argosy.ui.screens.settings.components.LocalSettingsTouchFocus
import com.nendo.argosy.ui.screens.settings.components.SectionHeader
import com.nendo.argosy.ui.screens.settings.components.settingsRowItem
import com.nendo.argosy.ui.screens.settings.menu.SettingsLayout
import com.nendo.argosy.ui.screens.settings.search.SearchableSetting
import com.nendo.argosy.ui.theme.ALauncherColors
import com.nendo.argosy.ui.theme.Dimens
import com.nendo.argosy.ui.theme.LocalArgosyTheme
import com.nendo.argosy.ui.theme.LocalLauncherTheme

private const val RA_LOGIN_USERNAME_FIELD = 0
private const val RA_LOGIN_PASSWORD_FIELD = 1

@StringRes
internal fun raPlayModeSubtitleRes(
    modeToken: String,
    hardcoreAccepted: Boolean = RAHardcorePolicy.ACCEPTS_ARGOSY_HARDCORE
): Int = when (modeToken) {
    "ask" -> R.string.settings_ra_play_mode_subtitle_ask
    "casual" -> R.string.settings_ra_play_mode_subtitle_casual
    "hardcore" -> if (hardcoreAccepted) {
        R.string.settings_ra_play_mode_subtitle_hardcore
    } else {
        R.string.settings_ra_play_mode_subtitle_hardcore_softcore_unlocks
    }
    else -> R.string.settings_ra_play_mode_subtitle_default
}

internal data class RALayoutState(
    val isLoggedIn: Boolean,
    val proxyEnabled: Boolean,
    val canPushToRetroArch: Boolean
) {
    companion object {
        fun from(state: SettingsUiState): RALayoutState = from(state.retroAchievements)

        fun from(ra: RASettingsState): RALayoutState = RALayoutState(
            isLoggedIn = ra.isLoggedIn,
            proxyEnabled = ra.proxyEnabled,
            canPushToRetroArch = ra.canPushToRetroArch
        )
    }
}

internal sealed class RAItem(
    val key: String,
    @StringRes override val labelRes: Int,
    val visibleWhen: (RALayoutState) -> Boolean
) : SearchableSetting {
    data object Login : RAItem("raLogin", R.string.settings_ra_login_row_title, { !it.isLoggedIn })
    data object Logout : RAItem("raLogout", R.string.settings_ra_logout_title, { it.isLoggedIn })
    data object WebApiKey : RAItem("raWebApiKey", R.string.settings_ra_web_api_key_title, { it.isLoggedIn })
    data object PlayMode : RAItem("raPlayMode", R.string.settings_ra_play_mode_title, { it.isLoggedIn })
    data object ProxyToggle : RAItem("raProxyToggle", R.string.settings_ra_proxy_title, { true })
    data object ProxyField : RAItem("raProxyField", R.string.settings_ra_proxy_address_label, { it.proxyEnabled })
    data object PushToRetroArch : RAItem(
        "raPushToRetroArch", R.string.settings_ra_push_retroarch_title,
        { it.isLoggedIn && it.canPushToRetroArch }
    )

    companion object {
        val ALL: List<RAItem>
            get() = listOf(Login, Logout, WebApiKey, PlayMode, ProxyToggle, ProxyField, PushToRetroArch)
    }
}

internal val raLayout = SettingsLayout<RAItem, RALayoutState>(
    allItems = RAItem.ALL,
    isFocusable = { true },
    visibleWhen = { item, state -> item.visibleWhen(state) }
)

internal fun raItemAtFocusIndex(index: Int, state: RALayoutState): RAItem? =
    raLayout.itemAtFocusIndex(index, state)

internal fun raMaxFocusIndex(state: RALayoutState): Int = raLayout.maxFocusIndex(state)

internal fun raFocusIndexOf(item: RAItem, state: RALayoutState): Int = raLayout.focusIndexOf(item, state)

@Composable
fun RASettingsSection(
    uiState: SettingsUiState,
    viewModel: SettingsViewModel
) {
    val raState = uiState.retroAchievements
    val listState = rememberLazyListState()

    FocusedScroll(
        listState = listState,
        focusedIndex = uiState.focusedIndex,
        isTouchMode = LocalSettingsTouchFocus.current.isTouchMode
    )

    Box(modifier = Modifier.fillMaxSize()) {
        if (raState.showLoginForm) {
            RALoginForm(
                raState = raState,
                focusedIndex = uiState.focusedIndex,
                viewModel = viewModel
            )
        } else if (raState.isLoggedIn) {
            RALoggedInContent(
                raState = raState,
                focusedIndex = uiState.focusedIndex,
                viewModel = viewModel,
                listState = listState,
                secureSaves = uiState.syncSettings.secureSaves
            )
        } else {
            RALoggedOutContent(
                raState = raState,
                focusedIndex = uiState.focusedIndex,
                viewModel = viewModel,
                listState = listState
            )
        }
    }
}

@Composable
private fun RALoggedInContent(
    raState: RASettingsState,
    focusedIndex: Int,
    viewModel: SettingsViewModel,
    listState: androidx.compose.foundation.lazy.LazyListState,
    secureSaves: Boolean
) {
    val layoutState = RALayoutState.from(raState)
    val logoutIndex = raFocusIndexOf(RAItem.Logout, layoutState)
    val webApiKeyIndex = raFocusIndexOf(RAItem.WebApiKey, layoutState)
    val playModeIndex = raFocusIndexOf(RAItem.PlayMode, layoutState)
    LazyColumn(
        state = listState,
        modifier = Modifier
            .fillMaxSize()
            .padding(Dimens.spacingMd),
        verticalArrangement = Arrangement.spacedBy(Dimens.spacingSm)
    ) {
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                        RoundedCornerShape(Dimens.radiusMd)
                    )
                    .padding(Dimens.spacingMd),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Default.EmojiEvents,
                    contentDescription = null,
                    tint = ALauncherColors.StarGold,
                    modifier = Modifier.size(32.dp)
                )
                Spacer(modifier = Modifier.width(Dimens.spacingMd))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.settings_ra_logged_in_label),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = raState.username ?: stringResource(R.string.settings_ra_username_unknown),
                        style = MaterialTheme.typography.titleMedium,
                        color = ALauncherColors.StarGold
                    )
                }
                Icon(
                    imageVector = Icons.Default.CheckCircle,
                    contentDescription = stringResource(R.string.settings_ra_connected_icon_description),
                    tint = Color(0xFF4CAF50),
                    modifier = Modifier.size(24.dp)
                )
            }
        }

        if (raState.pendingAchievementsCount > 0) {
            item {
                Spacer(modifier = Modifier.height(Dimens.spacingMd))
                SectionHeader(stringResource(R.string.settings_ra_section_pending_sync))
            }
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            LocalLauncherTheme.current.semanticColors.warningContainer.copy(alpha = 0.3f),
                            RoundedCornerShape(Dimens.radiusMd)
                        )
                        .padding(Dimens.spacingMd),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = pluralStringResource(
                            R.plurals.settings_ra_pending_sync_count,
                            raState.pendingAchievementsCount,
                            raState.pendingAchievementsCount
                        ),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }

        item {
            Spacer(modifier = Modifier.height(Dimens.spacingMd))
            SectionHeader(stringResource(R.string.settings_ra_section_account))
        }
        settingsRowItem(focusIndex = logoutIndex) {
            ActionPreference(
                icon = Icons.AutoMirrored.Filled.Logout,
                title = if (raState.isLoggingOut) {
                    stringResource(R.string.settings_ra_logout_title_busy)
                } else {
                    stringResource(RAItem.Logout.labelRes)
                },
                subtitle = stringResource(R.string.settings_ra_logout_subtitle),
                isFocused = focusedIndex == logoutIndex,
                onClick = { viewModel.logoutFromRA() }
            )
        }
        settingsRowItem(focusIndex = webApiKeyIndex) {
            ActionPreference(
                icon = Icons.Default.Key,
                title = stringResource(RAItem.WebApiKey.labelRes),
                subtitle = stringResource(R.string.settings_ra_web_api_key_subtitle),
                trailingText = raWebApiKeyValue(raState),
                isFocused = focusedIndex == webApiKeyIndex,
                onClick = { viewModel.openRAWebApiKeyEditor() }
            )
        }

        settingsRowItem(focusIndex = playModeIndex) {
            if (!secureSaves) {
                ActionPreference(
                    title = stringResource(RAItem.PlayMode.labelRes),
                    subtitle = stringResource(R.string.settings_ra_play_mode_subtitle_locked),
                    isFocused = focusedIndex == playModeIndex,
                    isEnabled = false,
                    onClick = {}
                )
            } else {
                val cycleOptions = listOf(
                    stringResource(R.string.settings_ra_play_mode_ask),
                    stringResource(R.string.settings_ra_play_mode_casual),
                    stringResource(R.string.settings_ra_play_mode_hardcore)
                )
                val tokenOptions = listOf("ask", "casual", "hardcore")
                val currentLabel = when (raState.defaultToHardcore) {
                    "hardcore" -> cycleOptions[2]
                    "casual" -> cycleOptions[1]
                    else -> cycleOptions[0]
                }
                CyclePreference(
                    title = stringResource(RAItem.PlayMode.labelRes),
                    value = currentLabel,
                    isFocused = focusedIndex == playModeIndex,
                    onClick = { viewModel.cycleRADefaultMode(1) },
                    onPrev = { viewModel.cycleRADefaultMode(-1) },
                    options = cycleOptions,
                    onSelect = { index ->
                        val nextToken = tokenOptions.getOrNull(index) ?: "ask"
                        viewModel.setBuiltinDefaultToHardcore(nextToken)
                    },
                    subtitle = stringResource(raPlayModeSubtitleRes(raState.defaultToHardcore))
                )
            }
        }

        raProxyItems(raState, focusedIndex, viewModel, layoutState)

        if (raState.canPushToRetroArch) {
            item {
                Spacer(modifier = Modifier.height(Dimens.spacingMd))
                SectionHeader(stringResource(R.string.settings_ra_section_retroarch))
            }
            val pushIndex = raFocusIndexOf(RAItem.PushToRetroArch, layoutState)
            settingsRowItem(focusIndex = pushIndex) {
                ActionPreference(
                    icon = Icons.Default.Sync,
                    title = stringResource(RAItem.PushToRetroArch.labelRes),
                    subtitle = stringResource(R.string.settings_ra_push_retroarch_subtitle),
                    isFocused = focusedIndex == pushIndex,
                    onClick = { viewModel.pushRACredentialsToRetroArch() }
                )
            }
        }
    }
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
private fun RALoggedOutContent(
    raState: RASettingsState,
    focusedIndex: Int,
    viewModel: SettingsViewModel,
    listState: androidx.compose.foundation.lazy.LazyListState
) {
    val layoutState = RALayoutState.from(raState)
    val loginIndex = raFocusIndexOf(RAItem.Login, layoutState)
    LazyColumn(
        state = listState,
        modifier = Modifier
            .fillMaxSize()
            .padding(Dimens.spacingMd),
        verticalArrangement = Arrangement.spacedBy(Dimens.spacingSm)
    ) {
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f),
                        RoundedCornerShape(Dimens.radiusMd)
                    )
                    .padding(Dimens.spacingMd),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Default.EmojiEvents,
                    contentDescription = null,
                    tint = ALauncherColors.StarGold.copy(alpha = 0.6f),
                    modifier = Modifier.size(32.dp)
                )
                Spacer(modifier = Modifier.width(Dimens.spacingMd))
                Column {
                    Text(
                        text = stringResource(R.string.settings_ra_intro_title),
                        style = MaterialTheme.typography.titleMedium
                    )
                    Text(
                        text = stringResource(R.string.settings_ra_intro_subtitle),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        item {
            Spacer(modifier = Modifier.height(Dimens.spacingMd))
        }
        settingsRowItem(focusIndex = loginIndex) {
            ActionPreference(
                icon = Icons.AutoMirrored.Filled.Login,
                title = stringResource(RAItem.Login.labelRes),
                subtitle = stringResource(R.string.settings_ra_login_row_subtitle),
                isFocused = focusedIndex == loginIndex,
                onClick = { viewModel.showRALoginForm() }
            )
        }

        raProxyItems(raState, focusedIndex, viewModel, layoutState)
    }
}

private fun LazyListScope.raProxyItems(
    raState: RASettingsState,
    focusedIndex: Int,
    viewModel: SettingsViewModel,
    layoutState: RALayoutState
) {
    val proxyToggleIndex = raFocusIndexOf(RAItem.ProxyToggle, layoutState)
    val proxyFieldIndex = raFocusIndexOf(RAItem.ProxyField, layoutState)
    item {
        Spacer(modifier = Modifier.height(Dimens.spacingMd))
        SectionHeader(stringResource(R.string.settings_ra_section_offline_proxy))
    }
    settingsRowItem(focusIndex = proxyToggleIndex) {
        SwitchPreference(
            title = stringResource(RAItem.ProxyToggle.labelRes),
            subtitle = stringResource(R.string.settings_ra_proxy_subtitle),
            isEnabled = raState.proxyEnabled,
            isFocused = focusedIndex == proxyToggleIndex,
            onToggle = { viewModel.setRAProxyEnabled(it) }
        )
    }
    if (raState.proxyEnabled) {
        settingsRowItem(focusIndex = proxyFieldIndex) {
            val inputShape = RoundedCornerShape(Dimens.radiusMd)
            var keyboardOpen by remember { mutableStateOf(false) }
            LaunchedEffect(raState.focusField) {
                if (raState.focusField == proxyFieldIndex) {
                    keyboardOpen = true
                    viewModel.clearRAFocusField()
                }
            }
            ControllerKeyboardSession(
                open = keyboardOpen,
                label = stringResource(R.string.settings_ra_proxy_address_label),
                text = raState.proxyAddress,
                onTextChange = { viewModel.setRAProxyAddress(it) },
                onSubmit = { keyboardOpen = false },
                onClose = { keyboardOpen = false },
                submitLabel = stringResource(R.string.settings_ra_proxy_address_keyboard_submit),
                placeholder = "127.0.0.1:8080",
                fieldType = KeyboardFieldType.URI
            )
            ControllerKeyboardTapTarget(
                onTap = { viewModel.raDelegate.setFocusField(proxyFieldIndex) },
                modifier = Modifier.fillMaxWidth()
            ) {
                OutlinedTextField(
                    value = raState.proxyAddress,
                    onValueChange = { viewModel.setRAProxyAddress(it) },
                    label = { Text(stringResource(R.string.settings_ra_proxy_address_label)) },
                    placeholder = { Text("127.0.0.1:8080") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                    shape = inputShape,
                    modifier = Modifier
                        .fillMaxWidth()
                        .onFocusChanged { if (it.isFocused) keyboardOpen = false }
                        .then(
                            if (focusedIndex == proxyFieldIndex)
                                Modifier.background(LocalArgosyTheme.current.focusAccent.copy(alpha = 0.15f), inputShape)
                            else Modifier
                        )
                )
            }
        }
    }
}

@Composable
private fun RALoginForm(
    raState: RASettingsState,
    focusedIndex: Int,
    viewModel: SettingsViewModel
) {
    val inputShape = RoundedCornerShape(Dimens.radiusMd)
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
                .background(
                    ALauncherColors.StarGold.copy(alpha = 0.1f),
                    RoundedCornerShape(Dimens.radiusMd)
                )
                .padding(Dimens.spacingMd),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Default.EmojiEvents,
                contentDescription = null,
                tint = ALauncherColors.StarGold,
                modifier = Modifier.size(24.dp)
            )
            Spacer(modifier = Modifier.width(Dimens.spacingSm))
            Text(
                text = stringResource(R.string.settings_ra_login_form_title),
                style = MaterialTheme.typography.titleMedium,
                color = ALauncherColors.StarGold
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
            OutlinedTextField(
                value = raState.loginUsername,
                onValueChange = { viewModel.setRALoginUsername(it) },
                label = { Text(stringResource(R.string.settings_ra_login_username_label)) },
                leadingIcon = {
                    Icon(Icons.Default.Person, contentDescription = null)
                },
                singleLine = true,
                shape = inputShape,
                modifier = Modifier
                    .fillMaxWidth()
                    .onFocusChanged { if (it.isFocused) keyboardField = null }
                    .then(
                        if (focusedIndex == RA_LOGIN_USERNAME_FIELD)
                            Modifier.background(LocalArgosyTheme.current.focusAccent.copy(alpha = 0.15f), inputShape)
                        else Modifier
                    )
            )
        }

        ControllerKeyboardTapTarget(
            onTap = {
                viewModel.setFocusIndex(RA_LOGIN_PASSWORD_FIELD)
                viewModel.raDelegate.setFocusField(RA_LOGIN_PASSWORD_FIELD)
            },
            modifier = Modifier.fillMaxWidth()
        ) {
            OutlinedTextField(
                value = raState.loginPassword,
                onValueChange = { viewModel.setRALoginPassword(it) },
                label = { Text(stringResource(R.string.settings_ra_login_password_label)) },
                singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                shape = inputShape,
                modifier = Modifier
                    .fillMaxWidth()
                    .onFocusChanged { if (it.isFocused) keyboardField = null }
                    .then(
                        if (focusedIndex == RA_LOGIN_PASSWORD_FIELD)
                            Modifier.background(LocalArgosyTheme.current.focusAccent.copy(alpha = 0.15f), inputShape)
                        else Modifier
                    )
            )
        }

        if (raState.loginError != null) {
            Text(
                text = raState.loginError,
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodySmall,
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
            subtitle = stringResource(R.string.settings_ra_login_submit_subtitle),
            isFocused = focusedIndex == 2,
            onClick = { viewModel.loginToRA() }
        )

        ActionPreference(
            title = stringResource(R.string.settings_ra_login_cancel_title),
            subtitle = stringResource(R.string.settings_ra_login_cancel_subtitle),
            isFocused = focusedIndex == 3,
            onClick = { viewModel.hideRALoginForm() }
        )
    }
}
