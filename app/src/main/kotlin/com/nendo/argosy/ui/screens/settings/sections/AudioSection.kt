package com.nendo.argosy.ui.screens.settings.sections

import android.content.Context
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
import com.nendo.argosy.ui.components.SwitchPreference
import com.nendo.argosy.ui.input.InputResult
import com.nendo.argosy.ui.screens.settings.SettingsSection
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
import com.nendo.argosy.ui.screens.settings.routeAdjustBookGameVolume
import com.nendo.argosy.ui.screens.settings.routeAdjustSoundVolume
import com.nendo.argosy.ui.screens.settings.routePushSection

internal val audioCustomizeSoundsRow = SettingsRow.Link(
    key = "customizeSounds",
    labelRes = R.string.settings_audio_customize_sounds_title,
    icon = Icons.Outlined.MusicNote,
    open = { routePushSection(it, SettingsSection.CUSTOMIZE_SOUNDS) },
    visibleWhen = { it.sounds.enabled }
)

internal val audioMusicToggleRow = SettingsRow.Toggle(
    key = "bgmToggle",
    labelRes = R.string.settings_music_toggle_title,
    isOn = { it.ambientAudio.enabled },
    change = { vm, on -> vm.ambientAudioDelegate.setEnabled(vm.viewModelScope, on) },
    confirmResult = { on -> InputResult.toggled(on, if (on) SoundType.TOGGLE else SoundType.SILENT) },
    keywordsRes = R.string.settings_search_keywords_music
)

internal val audioMusicLocationRow = SettingsRow.Custom(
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

internal val audioSettings = SettingsSectionList(
    spacedGroups = true,
    groups = listOf(soundsGroup(), musicGroup(), playbackGroup(), playlistGroup())
)

@Composable
fun AudioSection(uiState: SettingsUiState, viewModel: SettingsViewModel) {
    SettingsSectionPane(audioSettings, uiState, viewModel)
}

private fun soundsGroup() = SettingsGroup(
    key = "sounds",
    titleRes = R.string.settings_audio_section_sounds,
    items = listOf(
        uiSoundsRow(),
        SettingsRow.Slider(
            key = "uiVolume",
            labelRes = R.string.settings_sounds_volume_title,
            value = { state ->
                val levels = VolumeLevels.UI_SOUNDS
                levels.firstOrNull { it >= state.sounds.volume } ?: levels.first()
            },
            range = VolumeLevels.UI_SOUNDS.first()..VolumeLevels.UI_SOUNDS.last(),
            stepSize = 1,
            change = ::routeAdjustSoundVolume,
            suffix = "%",
            visibleWhen = { it.sounds.enabled }
        ),
        audioCustomizeSoundsRow
    )
)

private fun musicGroup() = SettingsGroup(
    key = "music",
    titleRes = R.string.settings_audio_section_music,
    items = listOf(
        audioMusicToggleRow,
        SettingsRow.Slider(
            key = "bgmVolume",
            labelRes = R.string.settings_music_volume_title,
            value = ::musicVolumeStep,
            range = 1..VolumeLevels.AMBIENT_AUDIO.size,
            stepSize = 1,
            change = ::routeAdjustAmbientAudioVolume,
            valueLabel = ::musicVolumeLabel,
            visibleWhen = { it.ambientAudio.enabled }
        )
    )
)

private fun playbackGroup() = SettingsGroup(
    key = "playback",
    titleRes = R.string.settings_audio_section_playback,
    items = listOf(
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
        SettingsRow.Slider(
            key = "gameBookVolume",
            labelRes = R.string.settings_book_game_volume_title,
            value = { it.ambientAudio.bookGameVolume },
            range = VolumeLevels.GAME_MUSIC.first()..VolumeLevels.GAME_MUSIC.last(),
            stepSize = 1,
            change = ::routeAdjustBookGameVolume,
            suffix = "%",
            visibleWhen = { it.audiobookshelf.isSignedIn }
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
)

private fun playlistGroup() = SettingsGroup(
    key = "playlist",
    titleRes = R.string.settings_audio_section_playlist,
    items = listOf(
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
        audioMusicLocationRow
    )
)

private fun uiSoundsRow() = SettingsRow.Custom(
    key = "uiSoundsToggle",
    labelRes = R.string.settings_sounds_toggle_title,
    keywordsRes = R.string.settings_search_keywords_sounds,
    onConfirm = { vm, state ->
        val turnedOn = !state.sounds.enabled
        vm.soundsDelegate.setSoundEnabled(vm.viewModelScope, turnedOn)
        if (turnedOn) {
            vm.soundManager.setEnabled(true)
            vm.soundManager.playSound(SoundType.TOGGLE)
        }
        InputResult.toggled(turnedOn, SoundType.SILENT)
    },
    onAdjust = { _, _, _ -> InputResult.UNHANDLED },
    content = { uiState, viewModel, isFocused, _ ->
        SwitchPreference(
            title = stringResource(R.string.settings_sounds_toggle_title),
            isEnabled = uiState.sounds.enabled,
            isFocused = isFocused,
            onToggle = { viewModel.soundsDelegate.setSoundEnabled(viewModel.viewModelScope, it) }
        )
    }
)

private fun musicVolumeStep(state: SettingsUiState): Int =
    levelIndexIn(state.ambientAudio.volume, VolumeLevels.AMBIENT_AUDIO) + 1

private fun musicVolumeLabel(context: Context, state: SettingsUiState): String =
    context.getString(R.string.settings_music_volume_step, musicVolumeStep(state), VolumeLevels.AMBIENT_AUDIO.size)

private fun offersServerMusic(state: SettingsUiState): Boolean =
    state.ambientAudio.enabled && state.server.musicApiSupported

@Composable
private fun playlistCountLabel(entryCount: Int): String = if (entryCount == 0) {
    stringResource(R.string.settings_music_playlist_empty)
} else {
    pluralStringResource(R.plurals.settings_music_playlist_count, entryCount, entryCount)
}
