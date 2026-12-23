package com.nendo.argosy.ui.screens.settings.sections

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.LibraryMusic
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.nendo.argosy.R
import com.nendo.argosy.ui.screens.settings.SettingsUiState
import com.nendo.argosy.ui.screens.settings.SettingsViewModel
import com.nendo.argosy.ui.screens.settings.components.SettingsSectionPane
import com.nendo.argosy.ui.screens.settings.menu.SettingsGroup
import com.nendo.argosy.ui.screens.settings.menu.SettingsRow
import com.nendo.argosy.ui.screens.settings.menu.SettingsSectionList

internal val audioSoundsRow = SettingsRow.Link(
    key = "sounds",
    labelRes = R.string.settings_audio_sounds_title,
    icon = Icons.Outlined.MusicNote,
    open = { it.navigateToThemeSounds() },
    subtitle = { uiState ->
        if (uiState.sounds.enabled) {
            stringResource(R.string.settings_audio_sounds_subtitle_on, uiState.sounds.volume)
        } else {
            stringResource(R.string.settings_audio_sounds_subtitle_off)
        }
    }
)

internal val audioMusicRow = SettingsRow.Link(
    key = "music",
    labelRes = R.string.settings_audio_music_title,
    icon = Icons.Outlined.LibraryMusic,
    open = { it.navigateToThemeMusic() },
    subtitle = { uiState ->
        if (uiState.ambientAudio.enabled) {
            stringResource(R.string.settings_audio_music_subtitle_on, uiState.ambientAudio.volume)
        } else {
            stringResource(R.string.settings_audio_music_subtitle_off)
        }
    }
)

internal val audioSettings = SettingsSectionList(
    groups = listOf(
        SettingsGroup(key = "audio", titleRes = null, items = listOf(audioSoundsRow, audioMusicRow))
    )
)

@Composable
fun AudioSection(uiState: SettingsUiState, viewModel: SettingsViewModel) {
    SettingsSectionPane(audioSettings, uiState, viewModel)
}
