package com.nendo.argosy.ui.screens.settings.sections

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.LibraryMusic
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.viewModelScope
import com.nendo.argosy.R
import com.nendo.argosy.core.input.SoundType
import com.nendo.argosy.ui.components.ActionPreference
import com.nendo.argosy.ui.input.InputResult
import com.nendo.argosy.ui.screens.settings.SettingsUiState
import com.nendo.argosy.ui.screens.settings.SettingsViewModel
import com.nendo.argosy.ui.screens.settings.components.SettingsSectionPane
import com.nendo.argosy.ui.screens.settings.delegates.VolumeLevels
import com.nendo.argosy.ui.screens.settings.delegates.levelIndexIn
import com.nendo.argosy.ui.screens.settings.menu.SettingsGroup
import com.nendo.argosy.ui.screens.settings.menu.SettingsRow
import com.nendo.argosy.ui.screens.settings.menu.SettingsSectionList
import com.nendo.argosy.ui.screens.settings.routeAdjustAmbientAudioGameVolume
import com.nendo.argosy.ui.screens.settings.routeAdjustAmbientAudioVolume

internal val themeMusicLocationRow = SettingsRow.Custom(
    key = "musicLocation",
    labelRes = R.string.settings_music_location_title,
    visibleWhen = { it.ambientAudio.enabled },
    onConfirm = { vm, _ ->
        vm.openMusicLocationPicker()
        InputResult.HANDLED
    },
    onAdjust = { _, _, _ -> InputResult.UNHANDLED },
    onSecondaryAction = { vm, state ->
        if (state.ambientAudio.isCustomMusicLocation) {
            vm.resetMusicLocation()
            InputResult.HANDLED
        } else {
            null
        }
    },
    content = { uiState, viewModel, isFocused, _ ->
        ActionPreference(
            icon = Icons.Outlined.Folder,
            title = stringResource(R.string.settings_music_location_title),
            subtitle = uiState.ambientAudio.musicDirPath ?: "",
            isFocused = isFocused,
            onClick = { viewModel.openMusicLocationPicker() },
            showResetButton = uiState.ambientAudio.isCustomMusicLocation,
            onReset = { viewModel.resetMusicLocation() }
        )
    }
)

internal val themeMusicSettings = SettingsSectionList(
    spacedGroups = true,
    groups = listOf(
        SettingsGroup(
            key = "music",
            titleRes = R.string.settings_music_section_music,
            drawsHeading = false,
            items = listOf(
                SettingsRow.Toggle(
                    key = "bgmToggle",
                    labelRes = R.string.settings_music_toggle_title,
                    isOn = { it.ambientAudio.enabled },
                    change = { vm, on -> vm.ambientAudioDelegate.setEnabled(vm.viewModelScope, on) },
                    confirmResult = { on ->
                        InputResult.toggled(on, if (on) SoundType.TOGGLE else SoundType.SILENT)
                    }
                ),
                SettingsRow.Slider(
                    key = "bgmVolume",
                    labelRes = R.string.settings_music_volume_title,
                    value = { levelIndexIn(it.ambientAudio.volume, VolumeLevels.AMBIENT_AUDIO) + 1 },
                    range = 1..5,
                    stepSize = 1,
                    change = ::routeAdjustAmbientAudioVolume,
                    visibleWhen = { it.ambientAudio.enabled }
                ),
                SettingsRow.Slider(
                    key = "gameMusicVolume",
                    labelRes = R.string.settings_music_game_volume_title,
                    value = { it.ambientAudio.gameVolume },
                    range = VolumeLevels.GAME_MUSIC.first()..VolumeLevels.GAME_MUSIC.last(),
                    stepSize = 1,
                    change = ::routeAdjustAmbientAudioGameVolume,
                    suffix = "%",
                    visibleWhen = { it.ambientAudio.enabled }
                ),
                SettingsRow.Link(
                    key = "bgmPlaylist",
                    labelRes = R.string.settings_music_playlist_title,
                    icon = Icons.Outlined.MusicNote,
                    open = { it.ambientAudioDelegate.openPlaylistManager(it.viewModelScope) },
                    subtitle = { playlistCountLabel(it.ambientAudio.playlistEntryCount) },
                    focusesOnTap = false,
                    visibleWhen = { it.ambientAudio.enabled }
                ),
                SettingsRow.Link(
                    key = "browseServerMusic",
                    labelRes = R.string.settings_music_browse_server_title,
                    icon = Icons.Outlined.LibraryMusic,
                    open = { it.ambientAudioDelegate.openMusicBrowser(it.viewModelScope) },
                    subtitle = { stringResource(R.string.settings_music_browse_server_subtitle) },
                    focusesOnTap = false,
                    visibleWhen = ::offersServerMusic
                ),
                SettingsRow.Link(
                    key = "browseLocalMusic",
                    labelRes = R.string.settings_music_browse_local_title,
                    icon = Icons.Outlined.FolderOpen,
                    open = { it.ambientAudioDelegate.openAddMusicBrowser(it.viewModelScope) },
                    subtitle = { stringResource(R.string.settings_music_browse_local_subtitle) },
                    focusesOnTap = false,
                    visibleWhen = { it.ambientAudio.enabled }
                ),
                SettingsRow.Toggle(
                    key = "bgmShuffle",
                    labelRes = R.string.settings_music_shuffle_title,
                    isOn = { it.ambientAudio.shuffle },
                    change = { vm, on -> vm.ambientAudioDelegate.setShuffle(vm.viewModelScope, on) },
                    confirmResult = { on -> InputResult.toggled(on) },
                    visibleWhen = { it.ambientAudio.enabled }
                ),
                SettingsRow.Toggle(
                    key = "gameDetailTheme",
                    labelRes = R.string.settings_music_game_themes_title,
                    isOn = { it.ambientAudio.gameDetailThemeEnabled },
                    change = { vm, on -> vm.ambientAudioDelegate.setGameDetailTheme(vm.viewModelScope, on) },
                    subtitle = { stringResource(R.string.settings_music_game_themes_subtitle) },
                    confirmResult = { on -> InputResult.toggled(on) },
                    visibleWhen = ::offersServerMusic
                )
            )
        ),
        SettingsGroup(
            key = "storage",
            titleRes = R.string.settings_music_section_storage,
            items = listOf(themeMusicLocationRow)
        )
    )
)

@Composable
fun ThemeMusicSection(uiState: SettingsUiState, viewModel: SettingsViewModel) {
    SettingsSectionPane(themeMusicSettings, uiState, viewModel)
}

private fun offersServerMusic(state: SettingsUiState): Boolean =
    state.ambientAudio.enabled && state.server.musicApiSupported

@Composable
private fun playlistCountLabel(entryCount: Int): String = if (entryCount == 0) {
    stringResource(R.string.settings_music_playlist_empty)
} else {
    pluralStringResource(R.plurals.settings_music_playlist_count, entryCount, entryCount)
}
