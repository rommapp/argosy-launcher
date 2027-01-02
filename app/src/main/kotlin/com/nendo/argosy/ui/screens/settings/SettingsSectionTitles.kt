package com.nendo.argosy.ui.screens.settings

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.nendo.argosy.R

@Composable
internal fun settingsSectionTitle(
    uiState: SettingsUiState,
    section: SettingsSection = uiState.currentSection
): String = when (section) {
    SettingsSection.MAIN -> stringResource(uiState.railEntry.titleRes)
    SettingsSection.ACCOUNTS -> stringResource(R.string.settings_shell_header_accounts)
    SettingsSection.ROMM -> stringResource(R.string.settings_shell_header_romm)
    SettingsSection.SAVES -> stringResource(R.string.settings_shell_header_saves)
    SettingsSection.SYNC_SETTINGS -> stringResource(R.string.settings_shell_header_sync_settings)
    SettingsSection.STEAM_SETTINGS -> stringResource(R.string.settings_shell_header_steam)
    SettingsSection.JELLYFIN -> stringResource(R.string.settings_shell_header_jellyfin)
    SettingsSection.NAVIDROME -> stringResource(R.string.settings_navidrome_header)
    SettingsSection.AUDIOBOOKSHELF -> stringResource(R.string.settings_audiobookshelf_header)
    SettingsSection.AUDIOBOOKSHELF_SERVER ->
        uiState.audiobookshelf.server?.name ?: stringResource(R.string.settings_audiobookshelf_header)
    SettingsSection.NETWORK_BLUETOOTH -> stringResource(R.string.settings_shell_header_network)
    SettingsSection.RETRO_ACHIEVEMENTS -> stringResource(R.string.settings_shell_header_retroachievements)
    SettingsSection.METADATA_PROVIDERS -> stringResource(R.string.settings_shell_header_metadata)
    SettingsSection.MISSING_ROMS -> stringResource(R.string.settings_shell_header_missing_roms)
    SettingsSection.STORAGE -> stringResource(R.string.settings_shell_header_storage)
    SettingsSection.STORAGE_GAMES -> stringResource(R.string.settings_shell_header_storage_games)
    SettingsSection.STORAGE_MEDIA -> stringResource(R.string.settings_shell_header_storage_media)
    SettingsSection.STORAGE_AUDIOBOOKS -> stringResource(R.string.settings_shell_header_storage_audiobooks)
    SettingsSection.STORAGE_PLATFORM_GAMES -> if (uiState.storagePlatformGames.localOnly) {
        stringResource(R.string.settings_shell_header_storage_local_only)
    } else {
        uiState.storagePlatformGames.platformName.ifBlank {
            stringResource(R.string.settings_shell_header_storage_platform_games_fallback)
        }
    }
    SettingsSection.STORAGE_CACHES -> stringResource(R.string.settings_shell_header_storage_caches)
    SettingsSection.PLAY_TIME -> stringResource(R.string.settings_shell_header_play_time)
    SettingsSection.PLAY_TIME_PLATFORMS -> stringResource(R.string.settings_shell_header_play_time_platforms)
    SettingsSection.PLAY_TIME_DEVICES -> stringResource(R.string.settings_shell_header_play_time_devices)
    SettingsSection.PLAY_TIME_GAMES -> stringResource(R.string.settings_shell_header_play_time_games)
    SettingsSection.THEME -> stringResource(R.string.settings_shell_header_theme)
    SettingsSection.AUDIO -> stringResource(R.string.settings_shell_header_audio)
    SettingsSection.CUSTOMIZE_SOUNDS -> stringResource(R.string.settings_shell_header_customize_sounds)
    SettingsSection.THEME_FONTS -> stringResource(R.string.settings_shell_header_theme_fonts)
    SettingsSection.THEME_BACKDROP -> stringResource(R.string.settings_shell_header_theme_backdrop)
    SettingsSection.PRESENTATION_PAGES -> stringResource(R.string.settings_shell_header_presentation)
    SettingsSection.INTERFACE -> stringResource(R.string.settings_shell_header_interface)
    SettingsSection.BOX_ART -> stringResource(R.string.settings_shell_header_box_art)
    SettingsSection.BACKDROP_PATTERNS -> stringResource(R.string.pattern_settings_header)
    SettingsSection.SCREENSAVER -> stringResource(R.string.screensaver_settings_header)
    SettingsSection.CONTROLLER_GRIP -> stringResource(R.string.settings_shell_header_controller_grip)
    SettingsSection.GAME_BUTTONS -> stringResource(R.string.settings_shell_header_game_buttons)
    SettingsSection.CONTROLS -> stringResource(R.string.settings_shell_header_controls)
    SettingsSection.HOME_SCREEN -> stringResource(R.string.settings_shell_header_home_screen)
    SettingsSection.HOME_SECTIONS -> stringResource(R.string.home_sections_page_title)
    SettingsSection.PRESENTATION -> stringResource(R.string.settings_shell_header_presentation_screen)
    SettingsSection.LIBRARY_VIEW -> stringResource(R.string.settings_shell_header_library_view)
    SettingsSection.DISPLAYS -> stringResource(R.string.settings_shell_header_displays)
    SettingsSection.SCREENS -> stringResource(R.string.settings_shell_header_screens)
    SettingsSection.LAUNCH_TARGETS -> stringResource(R.string.settings_launch_targets_title)
    SettingsSection.AMBIENT_LED -> stringResource(R.string.settings_shell_header_ambient_led)
    SettingsSection.CONTROLLER -> stringResource(R.string.settings_shell_header_controller)
    SettingsSection.NAVIGATION -> stringResource(R.string.settings_shell_header_navigation)
    SettingsSection.SHORTCUTS -> stringResource(R.string.settings_shell_header_shortcuts)
    SettingsSection.MANAGED_INSTALLERS -> stringResource(R.string.settings_shell_header_installers)
    SettingsSection.PLATFORMS -> stringResource(R.string.settings_shell_header_platforms)
    SettingsSection.CUSTOM_EMULATORS -> stringResource(R.string.settings_shell_header_custom_emulators)
    SettingsSection.BUILTIN_EMULATOR -> stringResource(R.string.settings_shell_header_builtin_emulator)
    SettingsSection.PLATFORM_DETAIL ->
        uiState.emulators.platforms.getOrNull(uiState.platformDetail.platformIndex)?.platform?.name
            ?: stringResource(R.string.settings_shell_header_platform_detail_fallback)
    SettingsSection.EMULATOR_OPTIONS -> stringResource(R.string.settings_emulator_options_header)
    SettingsSection.BUILTIN_VIDEO -> stringResource(R.string.settings_shell_header_builtin_video)
    SettingsSection.BUILTIN_CONTROLS -> stringResource(R.string.settings_shell_header_builtin_controls)
    SettingsSection.BUILTIN_SAVES -> stringResource(R.string.settings_shell_header_builtin_saves)
    SettingsSection.CORE_MANAGEMENT -> stringResource(R.string.settings_shell_header_core_management)
    SettingsSection.DOWNLOADED_CORES -> stringResource(R.string.settings_cores_downloaded_header)
    SettingsSection.CORE_OPTIONS -> stringResource(R.string.settings_shell_header_core_options)
    SettingsSection.BIOS -> stringResource(R.string.settings_shell_header_bios)
    SettingsSection.SHADER_STACK -> stringResource(R.string.settings_shell_header_shader_stack)
    SettingsSection.FRAME_PICKER -> stringResource(R.string.settings_shell_header_frame_picker)
    SettingsSection.PERMISSIONS -> stringResource(R.string.settings_shell_header_permissions)
    SettingsSection.DRIVERS -> stringResource(R.string.settings_shell_header_drivers)
    SettingsSection.PERFORMANCE_PROFILES -> stringResource(R.string.settings_shell_header_performance_profiles)
    SettingsSection.PERFORMANCE_PROFILE_EDITOR ->
        uiState.performanceProfiles.editor?.name
            ?: stringResource(R.string.settings_shell_header_performance_profile_fallback)
    SettingsSection.GAME_OVERLAY -> stringResource(R.string.settings_shell_header_game_overlay)
    SettingsSection.ABOUT -> stringResource(R.string.settings_shell_header_about)
    SettingsSection.SOCIAL -> stringResource(R.string.settings_shell_header_social)
}
