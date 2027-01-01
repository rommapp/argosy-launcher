package com.nendo.argosy.ui.screens.settings.sections

import android.content.Context
import androidx.annotation.StringRes
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Password
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.viewModelScope
import com.nendo.argosy.R
import com.nendo.argosy.core.input.SoundType
import com.nendo.argosy.data.preferences.MediaAudioLanguage
import com.nendo.argosy.data.preferences.MediaDownloadQuality
import com.nendo.argosy.data.preferences.MediaStreamingQuality
import com.nendo.argosy.data.preferences.MediaSubtitleLanguage
import com.nendo.argosy.data.preferences.MediaSubtitleMode
import com.nendo.argosy.data.remote.jellyfin.JellyfinSyncProgress
import com.nendo.argosy.data.remote.ssl.ClientCertTarget
import com.nendo.argosy.ui.common.labelRes
import com.nendo.argosy.ui.components.ActionPreference
import com.nendo.argosy.ui.input.InputResult
import com.nendo.argosy.ui.screens.settings.JellyfinState
import com.nendo.argosy.ui.screens.settings.SettingsUiState
import com.nendo.argosy.ui.screens.settings.SettingsViewModel
import com.nendo.argosy.ui.screens.settings.components.clientCertificateSubtitle
import com.nendo.argosy.ui.screens.settings.menu.ActionStatus
import com.nendo.argosy.ui.screens.settings.menu.SettingsGroup
import com.nendo.argosy.ui.screens.settings.menu.SettingsItem
import com.nendo.argosy.ui.screens.settings.menu.SettingsRow
import com.nendo.argosy.ui.screens.settings.menu.SettingsSectionList
import com.nendo.argosy.ui.screens.settings.menu.resourceLabel
import com.nendo.argosy.ui.theme.LocalArgosyTheme
import com.nendo.argosy.util.formatClockDateTime

internal val jellyfinSettings = SettingsSectionList(
    spacedGroups = true,
    compactHeadings = true,
    groups = listOf(
        SettingsGroup(
            key = "jellyfinServer",
            titleRes = R.string.settings_jellyfin_section_server,
            items = serverItems()
        ),
        SettingsGroup(
            key = "jellyfinLibrary",
            titleRes = R.string.settings_jellyfin_section_library,
            items = listOf(syncLibraryRow())
        ),
        SettingsGroup(
            key = "jellyfinPlayback",
            titleRes = R.string.settings_jellyfin_section_playback,
            items = playbackRows()
        ),
        SettingsGroup(
            key = "jellyfinDownloads",
            titleRes = R.string.settings_jellyfin_section_downloads,
            items = downloadRows()
        ),
        SettingsGroup(
            key = "jellyfinPrivacy",
            titleRes = R.string.settings_jellyfin_section_privacy,
            items = listOf(
                SettingsRow.Toggle(
                    key = "jellyfinSharePresence",
                    labelRes = R.string.settings_jellyfin_share_presence_title,
                    isOn = { it.jellyfin.sharePresence },
                    change = { vm, on -> vm.jellyfinDelegate.setSharePresence(vm.viewModelScope, on) },
                    subtitle = {
                        stringResource(
                            if (it.jellyfin.sharePresence) {
                                R.string.settings_jellyfin_share_presence_subtitle_on
                            } else {
                                R.string.settings_jellyfin_share_presence_subtitle_off
                            }
                        )
                    },
                    visibleWhen = { it.jellyfin.hasServer }
                )
            )
        )
    )
)

internal fun jellyfinFormOpen(state: SettingsUiState): Boolean =
    state.jellyfin.configuring || state.jellyfin.showLoginForm

private fun serverItems(): List<SettingsItem> = listOf(
    SettingsRow.Link(
        key = "jellyfinServer",
        labelRes = R.string.settings_jellyfin_server_title,
        icon = Icons.Default.Dns,
        open = { it.startJellyfinConfig() },
        subtitle = {
            listOf(it.jellyfin.serverUrl, it.jellyfin.secondServerUrl).filter(String::isNotBlank).joinToString("\n")
                .ifBlank { stringResource(R.string.settings_jellyfin_server_unconfigured) }
        }
    ),
    SettingsRow.StatusAction(
        key = "jellyfinAccount",
        labelRes = R.string.settings_search_label_jellyfin_account,
        status = { accountStatus(it.jellyfin) },
        perform = { vm, state ->
            when {
                state.jellyfin.isSignedIn -> vm.jellyfinDelegate.requestSignOut()
                state.jellyfin.quickConnectRequested -> vm.cancelJellyfinSignIn()
                else -> vm.requestJellyfinSignIn()
            }
        },
        subtitle = { accountSubtitle(it.jellyfin) },
        visibleWhen = { it.jellyfin.hasServer }
    ),
    SettingsItem.Display(
        key = "jellyfinQuickConnectCode",
        visibleWhen = { it.jellyfin.hasQuickConnectCode },
        content = { QuickConnectCodePanel(it.jellyfin.quickConnectCode) }
    ),
    SettingsItem.Display(
        key = "jellyfinSignInError",
        visibleWhen = { it.jellyfin.signInError != null && !it.jellyfin.isSignedIn },
        content = { SignInErrorPanel(it.jellyfin.signInError.orEmpty()) }
    ),
    SettingsRow.Action(
        key = "jellyfinPasswordSignIn",
        labelRes = R.string.settings_jellyfin_password_sign_in_title,
        icon = Icons.Default.Password,
        perform = { it.showJellyfinLoginForm() },
        subtitle = { stringResource(R.string.settings_jellyfin_password_sign_in_subtitle) },
        visibleWhen = { offersPasswordSignIn(it.jellyfin) }
    ),
    SettingsRow.Action(
        key = "jellyfinClientCertificate",
        labelRes = R.string.settings_client_cert_row_title,
        icon = Icons.Default.VerifiedUser,
        perform = { it.clientCertDelegate.openManager(ClientCertTarget.JELLYFIN) },
        subtitle = { clientCertificateSubtitle(it.clientCert.summary) },
        confirmResult = InputResult.handled(SoundType.OPEN_MODAL)
    )
)

private fun syncLibraryRow(): SettingsRow = SettingsRow.Custom(
    key = "jellyfinSyncLibrary",
    labelRes = R.string.settings_jellyfin_sync_title,
    onConfirm = { vm, state ->
        if (canSyncLibrary(state.jellyfin)) {
            vm.jellyfinDelegate.syncLibrary(vm.viewModelScope)
            InputResult.HANDLED
        } else {
            InputResult.handled(SoundType.SILENT)
        }
    },
    onAdjust = { _, _, _ -> InputResult.UNHANDLED },
    visibleWhen = { it.jellyfin.hasServer },
    content = { uiState, viewModel, isFocused, _ -> SyncLibraryRow(uiState.jellyfin, viewModel, isFocused) }
)

private fun playbackRows(): List<SettingsRow> = listOf(
    SettingsRow.Choice(
        key = "jellyfinStreamingQuality",
        labelRes = R.string.settings_jellyfin_streaming_title,
        options = MediaStreamingQuality.entries,
        optionLabelRes = { it.labelRes },
        current = { it.jellyfin.streamingQuality },
        change = { vm, quality -> vm.jellyfinDelegate.setStreamingQuality(vm.viewModelScope, quality) },
        subtitle = { stringResource(streamingQualitySubtitleRes(it.jellyfin.streamingQuality)) },
        visibleWhen = { it.jellyfin.hasServer }
    ),
    SettingsRow.ListChoice(
        key = "jellyfinAudioLanguage",
        labelRes = R.string.settings_jellyfin_audio_language_title,
        options = { MediaAudioLanguage.entries },
        optionLabel = resourceLabel<MediaAudioLanguage> { it.labelRes },
        current = { it.jellyfin.audioLanguage },
        step = { vm, direction -> vm.jellyfinDelegate.cycleAudioLanguage(vm.viewModelScope, direction) },
        select = { vm, language -> vm.jellyfinDelegate.setAudioLanguage(vm.viewModelScope, language) },
        subtitle = { stringResource(R.string.settings_jellyfin_audio_language_subtitle) },
        visibleWhen = { it.jellyfin.hasServer }
    ),
    SettingsRow.ListChoice(
        key = "jellyfinSubtitles",
        labelRes = R.string.settings_jellyfin_subtitles_title,
        options = { MediaSubtitleMode.entries },
        optionLabel = resourceLabel<MediaSubtitleMode> { it.labelRes },
        current = { it.jellyfin.subtitleMode },
        step = { vm, direction -> vm.jellyfinDelegate.cycleSubtitleMode(vm.viewModelScope, direction) },
        select = { vm, mode -> vm.jellyfinDelegate.setSubtitleMode(vm.viewModelScope, mode) },
        subtitle = { stringResource(subtitleModeSubtitleRes(it.jellyfin.subtitleMode)) },
        visibleWhen = { it.jellyfin.hasServer }
    ),
    SettingsRow.ListChoice(
        key = "jellyfinSubtitleLanguage",
        labelRes = R.string.settings_jellyfin_subtitle_language_title,
        options = { MediaSubtitleLanguage.entries },
        optionLabel = resourceLabel<MediaSubtitleLanguage> { it.labelRes },
        current = { it.jellyfin.subtitleLanguage },
        step = { vm, direction -> vm.jellyfinDelegate.cycleSubtitleLanguage(vm.viewModelScope, direction) },
        select = { vm, language -> vm.jellyfinDelegate.setSubtitleLanguage(vm.viewModelScope, language) },
        visibleWhen = { showsSubtitleDetails(it.jellyfin) }
    ),
    SettingsRow.Toggle(
        key = "jellyfinBurnInSubtitles",
        labelRes = R.string.settings_jellyfin_burn_in_title,
        isOn = { it.jellyfin.burnInImageSubtitles },
        change = { vm, on -> vm.jellyfinDelegate.setBurnInImageSubtitles(vm.viewModelScope, on) },
        subtitle = {
            stringResource(
                if (it.jellyfin.burnInImageSubtitles) {
                    R.string.settings_jellyfin_burn_in_subtitle_on
                } else {
                    R.string.settings_jellyfin_burn_in_subtitle_off
                }
            )
        },
        visibleWhen = { showsSubtitleDetails(it.jellyfin) }
    ),
    SettingsRow.Toggle(
        key = "jellyfinConfirmPlayerExit",
        labelRes = R.string.settings_jellyfin_confirm_exit_title,
        isOn = { it.jellyfin.confirmPlayerExit },
        change = { vm, on -> vm.jellyfinDelegate.setConfirmPlayerExit(vm.viewModelScope, on) },
        visibleWhen = { it.jellyfin.hasServer }
    )
)

private fun downloadRows(): List<SettingsRow> = listOf(
    SettingsRow.ListChoice(
        key = "jellyfinDownloadQuality",
        labelRes = R.string.settings_jellyfin_download_quality_title,
        options = { MediaDownloadQuality.entries },
        optionLabel = resourceLabel<MediaDownloadQuality> { it.labelRes },
        current = { it.jellyfin.downloadQuality },
        step = { vm, direction -> vm.jellyfinDelegate.cycleDownloadQuality(vm.viewModelScope, direction) },
        select = { vm, quality -> vm.jellyfinDelegate.setDownloadQuality(vm.viewModelScope, quality) },
        subtitle = { stringResource(downloadQualitySubtitleRes(it.jellyfin.downloadQuality)) },
        visibleWhen = { it.jellyfin.hasServer }
    ),
    SettingsRow.Action(
        key = "jellyfinMediaLocation",
        labelRes = R.string.settings_jellyfin_media_location_title,
        icon = Icons.Default.Folder,
        perform = { it.jellyfinDelegate.openMediaLocationPicker(it.viewModelScope) },
        subtitle = {
            it.jellyfin.mediaDirPath ?: stringResource(R.string.settings_jellyfin_media_location_internal)
        },
        visibleWhen = { it.jellyfin.hasServer }
    )
)

private fun offersPasswordSignIn(jellyfin: JellyfinState): Boolean =
    jellyfin.hasServer && !jellyfin.isSignedIn &&
        !jellyfin.quickConnectRequested && jellyfin.passwordFallbackOffered

private fun showsSubtitleDetails(jellyfin: JellyfinState): Boolean =
    jellyfin.hasServer && jellyfin.subtitleMode != MediaSubtitleMode.OFF

private fun canSyncLibrary(jellyfin: JellyfinState): Boolean = jellyfin.isSignedIn && !jellyfin.isSyncingLibrary

private fun accountStatus(jellyfin: JellyfinState): ActionStatus = when {
    jellyfin.isSignedIn -> ActionStatus(
        titleRes = R.string.settings_jellyfin_account_sign_out,
        icon = Icons.AutoMirrored.Filled.Logout,
        isDangerous = true,
        confirmResult = InputResult.handled(SoundType.OPEN_MODAL)
    )
    jellyfin.quickConnectRequested -> ActionStatus(
        titleRes = R.string.settings_jellyfin_account_cancel,
        icon = Icons.Default.Close
    )
    else -> ActionStatus(
        titleRes = R.string.settings_jellyfin_account_sign_in,
        icon = Icons.Default.LockOpen
    )
}

@Composable
private fun accountSubtitle(jellyfin: JellyfinState): String = when {
    jellyfin.isSignedIn -> jellyfin.userName.takeIf { it.isNotBlank() }
        ?.let { stringResource(R.string.settings_jellyfin_account_signed_in_as, it) }
        ?: stringResource(R.string.settings_jellyfin_account_signed_in)
    jellyfin.hasQuickConnectCode -> stringResource(R.string.settings_jellyfin_account_awaiting_approval)
    jellyfin.quickConnectRequested -> stringResource(R.string.settings_jellyfin_account_requesting_code)
    jellyfin.quickConnectAvailable -> stringResource(R.string.settings_jellyfin_account_quick_connect)
    else -> stringResource(R.string.settings_jellyfin_account_password)
}

@StringRes
private fun subtitleModeSubtitleRes(mode: MediaSubtitleMode): Int = when (mode) {
    MediaSubtitleMode.OFF -> R.string.settings_jellyfin_subtitles_subtitle_off
    MediaSubtitleMode.FORCED_ONLY -> R.string.settings_jellyfin_subtitles_subtitle_forced
    MediaSubtitleMode.PREFERRED -> R.string.settings_jellyfin_subtitles_subtitle_preferred
}

@StringRes
private fun streamingQualitySubtitleRes(quality: MediaStreamingQuality): Int =
    if (quality == MediaStreamingQuality.AUTO) {
        R.string.settings_jellyfin_streaming_subtitle_auto
    } else {
        R.string.settings_jellyfin_streaming_subtitle_capped
    }

@StringRes
private fun downloadQualitySubtitleRes(quality: MediaDownloadQuality): Int =
    if (quality == MediaDownloadQuality.ORIGINAL) {
        R.string.settings_jellyfin_download_subtitle_original
    } else {
        R.string.settings_jellyfin_download_subtitle_capped
    }

@Composable
private fun SyncLibraryRow(jellyfin: JellyfinState, viewModel: SettingsViewModel, isFocused: Boolean) {
    val progress by viewModel.jellyfinDelegate.librarySyncProgress.collectAsState()
    ActionPreference(
        icon = Icons.Default.Sync,
        title = stringResource(R.string.settings_jellyfin_sync_title),
        subtitle = syncLibrarySubtitle(jellyfin, progress, LocalContext.current),
        isFocused = isFocused,
        isEnabled = canSyncLibrary(jellyfin),
        iconTint = if (jellyfin.librarySyncError != null && !jellyfin.isSyncingLibrary) {
            LocalArgosyTheme.current.statusCritical
        } else {
            null
        },
        spinIcon = jellyfin.isSyncingLibrary,
        onClick = { viewModel.jellyfinDelegate.syncLibrary(viewModel.viewModelScope) }
    )
}

private fun syncLibrarySubtitle(
    jellyfin: JellyfinState,
    progress: JellyfinSyncProgress,
    context: Context
): String? = when {
    jellyfin.isSyncingLibrary && progress.currentLibrary.isNotBlank() && progress.librariesTotal > 0 ->
        context.getString(
            R.string.settings_jellyfin_sync_progress,
            progress.currentLibrary,
            progress.librariesDone + 1,
            progress.librariesTotal
        )
    jellyfin.isSyncingLibrary -> context.getString(R.string.settings_jellyfin_sync_reading)
    !jellyfin.isSignedIn -> context.getString(R.string.settings_jellyfin_sync_signed_out)
    jellyfin.librarySyncError != null -> jellyfin.librarySyncError
    jellyfin.lastLibrarySync != null -> context.getString(
        R.string.settings_jellyfin_sync_last,
        formatClockDateTime(context, jellyfin.lastLibrarySync.toEpochMilli())
    )
    else -> null
}
