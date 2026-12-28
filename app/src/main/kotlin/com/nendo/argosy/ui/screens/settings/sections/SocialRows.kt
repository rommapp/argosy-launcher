package com.nendo.argosy.ui.screens.settings.sections

import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.viewModelScope
import com.nendo.argosy.R
import com.nendo.argosy.data.preferences.MilestoneNoticeMode
import com.nendo.argosy.ui.common.labelRes
import com.nendo.argosy.ui.components.friends.SocialAvatar
import com.nendo.argosy.ui.input.InputResult
import com.nendo.argosy.ui.primitives.ArgosyRow
import com.nendo.argosy.ui.primitives.RowText
import com.nendo.argosy.ui.screens.settings.SettingsUiState
import com.nendo.argosy.ui.screens.settings.SettingsViewModel
import com.nendo.argosy.ui.screens.settings.SocialAuthStatus
import com.nendo.argosy.ui.screens.settings.SocialState
import com.nendo.argosy.ui.screens.settings.menu.ActionStatus
import com.nendo.argosy.ui.screens.settings.menu.SettingsGroup
import com.nendo.argosy.ui.screens.settings.menu.SettingsRow
import com.nendo.argosy.ui.screens.settings.menu.SettingsSectionList
import com.nendo.argosy.ui.theme.Dimens

internal val socialSettings = SettingsSectionList(
    spacedGroups = true,
    compactHeadings = true,
    groups = listOf(
        SettingsGroup(
            key = "account",
            titleRes = R.string.settings_social_section_account,
            items = accountRows()
        ),
        SettingsGroup(
            key = "privacy",
            titleRes = R.string.settings_social_section_privacy,
            items = privacyRows()
        ),
        SettingsGroup(
            key = "notifications",
            titleRes = R.string.settings_social_section_notifications,
            items = notificationRows()
        ),
        SettingsGroup(
            key = "quayPass",
            titleRes = R.string.settings_social_section_quaypass,
            items = listOf(quayPassRow())
        ),
        SettingsGroup(
            key = "unlink",
            titleRes = null,
            items = listOf(
                SettingsRow.StatusAction(
                    key = "unlink",
                    labelRes = R.string.settings_social_unlink_title,
                    status = { ActionStatus(isDangerous = true) },
                    perform = { vm, _ -> vm.logoutSocial() },
                    visibleWhen = ::isSocialConnected
                )
            )
        )
    )
)

private fun isSocialConnected(state: SettingsUiState): Boolean =
    state.social.authStatus == SocialAuthStatus.CONNECTED

private fun accountRows(): List<SettingsRow> = listOf(
    SettingsRow.Custom(
        key = "accountInfo",
        labelRes = R.string.settings_search_label_social_account,
        onConfirm = { _, _ -> InputResult.HANDLED },
        onAdjust = { _, _, _ -> InputResult.UNHANDLED },
        visibleWhen = ::isSocialConnected,
        content = { uiState, _, isFocused, _ -> AccountInfoCard(uiState.social, isFocused) }
    ),
    SettingsRow.Action(
        key = "editAvatar",
        labelRes = R.string.settings_social_edit_avatar_title,
        perform = { it.openAvatarEditor() },
        visibleWhen = ::isSocialConnected
    ),
    SettingsRow.Toggle(
        key = "useDoodleAvatar",
        labelRes = R.string.settings_social_use_doodle_title,
        isOn = { it.social.avatarUseDoodle },
        change = { vm, on -> vm.setSocialAvatarUseDoodle(on) },
        visibleWhen = { isSocialConnected(it) && it.social.avatarDoodle != null }
    )
)

private fun privacyRows(): List<SettingsRow> = listOf(
    SettingsRow.Toggle(
        key = "onlineStatus",
        labelRes = R.string.settings_social_online_status_title,
        isOn = { it.social.onlineStatusEnabled },
        change = { vm, on -> vm.setSocialOnlineStatus(on) },
        visibleWhen = ::isSocialConnected
    ),
    onlineOnlyToggle(
        key = "showNowPlaying",
        labelRes = R.string.settings_social_now_playing_title,
        isStoredOn = { it.showNowPlaying },
        change = { vm, on -> vm.setSocialShowNowPlaying(on) },
        subtitleRes = { online -> if (online) null else R.string.settings_social_now_playing_subtitle_locked }
    )
)

private fun notificationRows(): List<SettingsRow> = listOf(
    onlineOnlyToggle(
        key = "notifyFriendOnline",
        labelRes = R.string.settings_social_notify_online_title,
        isStoredOn = { it.notifyFriendOnline },
        change = { vm, on -> vm.setSocialNotifyFriendOnline(on) },
        subtitleRes = { online -> if (online) null else R.string.settings_social_notify_online_subtitle_locked }
    ),
    onlineOnlyToggle(
        key = "notifyFriendPlaying",
        labelRes = R.string.settings_social_notify_playing_title,
        isStoredOn = { it.notifyFriendPlaying },
        change = { vm, on -> vm.setSocialNotifyFriendPlaying(on) },
        subtitleRes = { online -> if (online) null else R.string.settings_social_notify_playing_subtitle_locked }
    ),
    SettingsRow.Toggle(
        key = "suppressInGame",
        labelRes = R.string.settings_social_suppress_title,
        isOn = { it.social.onlineStatusEnabled && it.social.suppressNotificationsInGame },
        change = { vm, on ->
            if (vm.uiState.value.social.onlineStatusEnabled) vm.setSocialSuppressNotificationsInGame(on)
        },
        subtitle = { stringResource(suppressSubtitleRes(it.social)) },
        visibleWhen = ::isSocialConnected
    ),
    SettingsRow.Choice(
        key = "milestoneNotices",
        labelRes = R.string.settings_social_milestones_title,
        options = MilestoneNoticeMode.entries,
        optionLabelRes = { it.labelRes },
        current = { it.milestoneNotices ?: MilestoneNoticeMode.DEFAULT },
        change = { vm, mode -> vm.milestoneDelegate.setNotices(vm.viewModelScope, mode) },
        subtitle = { if (it.overlay.hasRoot) null else stringResource(R.string.settings_social_milestones_subtitle_built_in) },
        visibleWhen = { isSocialConnected(it) && it.milestoneNotices != null }
    )
)

private fun onlineOnlyToggle(
    key: String,
    @StringRes labelRes: Int,
    isStoredOn: (SocialState) -> Boolean,
    change: (SettingsViewModel, Boolean) -> Unit,
    subtitleRes: (online: Boolean) -> Int?
): SettingsRow = SettingsRow.Toggle(
    key = key,
    labelRes = labelRes,
    isOn = { it.social.onlineStatusEnabled && isStoredOn(it.social) },
    change = { vm, on -> if (vm.uiState.value.social.onlineStatusEnabled) change(vm, on) },
    subtitle = { state -> subtitleRes(state.social.onlineStatusEnabled)?.let { stringResource(it) } },
    visibleWhen = ::isSocialConnected
)

@StringRes
private fun suppressSubtitleRes(social: SocialState): Int = when {
    !social.onlineStatusEnabled -> R.string.settings_social_suppress_subtitle_locked
    social.suppressNotificationsInGame -> R.string.settings_social_suppress_subtitle_on
    else -> R.string.settings_social_suppress_subtitle_off
}

private fun quayPassRow(): SettingsRow = SettingsRow.Toggle(
    key = "quayPassEnabled",
    labelRes = R.string.settings_social_quaypass_title,
    isOn = { it.social.quayPassEnabled },
    change = { vm, on -> if (on) vm.requestEnableQuayPass() else vm.setQuayPassEnabled(false) },
    subtitle = {
        stringResource(
            if (it.social.quayPassEnabled) {
                R.string.settings_social_quaypass_subtitle_on
            } else {
                R.string.settings_social_quaypass_subtitle_off
            }
        )
    },
    visibleWhen = ::isSocialConnected
)

@Composable
private fun AccountInfoCard(social: SocialState, isFocused: Boolean) {
    val username = social.username.orEmpty()
    ArgosyRow(
        focused = isFocused,
        restFill = true,
        minHeight = Dimens.settingsItemMinHeight
    ) {
        SocialAvatar(
            displayName = social.displayName ?: username,
            avatarColor = social.avatarColor,
            size = Dimens.avatarMd,
            avatarDoodle = social.avatarDoodle.takeIf { social.avatarUseDoodle }
        )
        RowText(
            label = stringResource(R.string.settings_social_account_handle, username),
            supporting = social.displayName,
            focused = isFocused,
            modifier = Modifier.weight(1f)
        )
    }
}
