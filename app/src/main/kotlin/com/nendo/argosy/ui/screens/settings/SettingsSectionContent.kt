package com.nendo.argosy.ui.screens.settings

import androidx.compose.runtime.Composable
import com.nendo.argosy.ui.screens.settings.sections.AboutSection
import com.nendo.argosy.ui.screens.settings.sections.AccountsSection
import com.nendo.argosy.ui.screens.settings.sections.AmbientLedSection
import com.nendo.argosy.ui.screens.settings.sections.AudioSection
import com.nendo.argosy.ui.screens.settings.sections.BiosSection
import com.nendo.argosy.ui.screens.settings.sections.BackdropPatternsSection
import com.nendo.argosy.ui.screens.settings.sections.BoxArtSection
import com.nendo.argosy.ui.screens.settings.sections.BuiltinControlsSection
import com.nendo.argosy.ui.screens.settings.sections.BuiltinEmulatorSection
import com.nendo.argosy.ui.screens.settings.sections.BuiltinSavesSection
import com.nendo.argosy.ui.screens.settings.sections.BuiltinVideoSection
import com.nendo.argosy.ui.screens.settings.sections.ControllerGripSection
import com.nendo.argosy.ui.screens.settings.sections.ControllerSection
import com.nendo.argosy.ui.screens.settings.sections.ControlsGuideSection
import com.nendo.argosy.ui.screens.settings.sections.CoreManagementSection
import com.nendo.argosy.ui.screens.settings.sections.DownloadedCoresSection
import com.nendo.argosy.ui.screens.settings.sections.CoreOptionsSection
import com.nendo.argosy.ui.screens.settings.sections.DisplaysSection
import com.nendo.argosy.ui.screens.settings.sections.DriversSection
import com.nendo.argosy.ui.screens.settings.sections.EmulatorOptionsSection
import com.nendo.argosy.ui.screens.settings.sections.CustomEmulatorsSection
import com.nendo.argosy.ui.screens.settings.sections.CustomizeSoundsSection
import com.nendo.argosy.ui.screens.settings.sections.EmulatorsSection
import com.nendo.argosy.ui.screens.settings.sections.FrameSection
import com.nendo.argosy.ui.screens.settings.sections.GameButtonsSection
import com.nendo.argosy.ui.screens.settings.sections.HomeScreenSection
import com.nendo.argosy.ui.screens.settings.sections.HomeSectionsSection
import com.nendo.argosy.ui.screens.settings.sections.InterfaceSection
import com.nendo.argosy.ui.screens.settings.sections.JellyfinSection
import com.nendo.argosy.ui.screens.settings.sections.LaunchTargetsSection
import com.nendo.argosy.ui.screens.settings.sections.LibrarySection
import com.nendo.argosy.ui.screens.settings.sections.MainSettingsSection
import com.nendo.argosy.ui.screens.settings.sections.ManagedInstallersSection
import com.nendo.argosy.ui.screens.settings.sections.MetadataProvidersSection
import com.nendo.argosy.ui.screens.settings.sections.MissingRomsSection
import com.nendo.argosy.ui.screens.settings.sections.AudiobookServerSection
import com.nendo.argosy.ui.screens.settings.sections.AudiobookshelfSection
import com.nendo.argosy.ui.screens.settings.sections.NavidromeSection
import com.nendo.argosy.ui.screens.settings.sections.NavigationSection
import com.nendo.argosy.ui.screens.settings.sections.NetworkSection
import com.nendo.argosy.ui.screens.settings.sections.PerformanceProfileEditorSection
import com.nendo.argosy.ui.screens.settings.sections.OverlayEditorSection
import com.nendo.argosy.ui.screens.settings.sections.PerformanceProfilesSection
import com.nendo.argosy.ui.screens.settings.sections.PermissionsSection
import com.nendo.argosy.ui.screens.settings.sections.PlatformDetailSection
import com.nendo.argosy.ui.screens.settings.sections.PlayTimeListSection
import com.nendo.argosy.ui.screens.settings.sections.PlayTimeSection
import com.nendo.argosy.ui.screens.settings.sections.PresentationPagesSection
import com.nendo.argosy.ui.screens.settings.sections.PresentationSection
import com.nendo.argosy.ui.screens.settings.sections.RASettingsSection
import com.nendo.argosy.ui.screens.settings.sections.RomMSection
import com.nendo.argosy.ui.screens.settings.sections.SavesSection
import com.nendo.argosy.ui.screens.settings.sections.ScreensSection
import com.nendo.argosy.ui.screens.settings.sections.ShaderStackSection
import com.nendo.argosy.ui.screens.settings.sections.ShortcutsSection
import com.nendo.argosy.ui.screens.settings.sections.SocialSection
import com.nendo.argosy.ui.screens.settings.sections.SteamSection
import com.nendo.argosy.ui.screens.settings.sections.StorageCachesSection
import com.nendo.argosy.ui.screens.settings.sections.StorageGamesSection
import com.nendo.argosy.ui.screens.settings.sections.StorageAudiobooksSection
import com.nendo.argosy.ui.screens.settings.sections.StorageMediaSection
import com.nendo.argosy.ui.screens.settings.sections.StoragePlatformGamesSection
import com.nendo.argosy.ui.screens.settings.sections.StorageSection
import com.nendo.argosy.ui.screens.settings.sections.SyncSettingsSection
import com.nendo.argosy.ui.screens.settings.sections.ThemeBackdropSection
import com.nendo.argosy.ui.screens.settings.sections.ThemeFontsSection
import com.nendo.argosy.ui.screens.settings.sections.ThemeSection

@Composable
internal fun SettingsSectionContent(
    uiState: SettingsUiState,
    viewModel: SettingsViewModel,
    onLaunchSavePathPicker: () -> Unit
) {
    when (uiState.currentSection) {
        SettingsSection.MAIN -> MainSettingsSection(uiState, viewModel)
        SettingsSection.ACCOUNTS -> AccountsSection(uiState, viewModel)
        SettingsSection.ROMM -> RomMSection(uiState, viewModel)
        SettingsSection.SAVES -> SavesSection(uiState, viewModel)
        SettingsSection.SYNC_SETTINGS -> SyncSettingsSection(uiState, viewModel)
        SettingsSection.STEAM_SETTINGS -> SteamSection(uiState, viewModel)
        SettingsSection.JELLYFIN -> JellyfinSection(uiState, viewModel)
        SettingsSection.NAVIDROME -> NavidromeSection(uiState, viewModel)
        SettingsSection.AUDIOBOOKSHELF -> AudiobookshelfSection(uiState, viewModel)
        SettingsSection.AUDIOBOOKSHELF_SERVER -> AudiobookServerSection(uiState, viewModel)
        SettingsSection.NETWORK_BLUETOOTH -> NetworkSection(viewModel)
        SettingsSection.RETRO_ACHIEVEMENTS -> RASettingsSection(uiState, viewModel)
        SettingsSection.METADATA_PROVIDERS -> MetadataProvidersSection(uiState, viewModel)
        SettingsSection.MISSING_ROMS -> MissingRomsSection(uiState, viewModel)
        SettingsSection.STORAGE -> StorageSection(uiState, viewModel)
        SettingsSection.STORAGE_GAMES -> StorageGamesSection(uiState, viewModel)
        SettingsSection.STORAGE_MEDIA -> StorageMediaSection(uiState, viewModel)
        SettingsSection.STORAGE_AUDIOBOOKS -> StorageAudiobooksSection(uiState, viewModel)
        SettingsSection.STORAGE_PLATFORM_GAMES -> StoragePlatformGamesSection(uiState, viewModel)
        SettingsSection.STORAGE_CACHES -> StorageCachesSection(uiState, viewModel)
        SettingsSection.PLAY_TIME -> PlayTimeSection(uiState, viewModel)
        SettingsSection.PLAY_TIME_PLATFORMS -> PlayTimeListSection(uiState, viewModel, PlayTimeListKind.PLATFORMS)
        SettingsSection.PLAY_TIME_DEVICES -> PlayTimeListSection(uiState, viewModel, PlayTimeListKind.DEVICES)
        SettingsSection.PLAY_TIME_GAMES -> PlayTimeListSection(uiState, viewModel, PlayTimeListKind.GAMES)
        SettingsSection.THEME -> ThemeSection(uiState, viewModel)
        SettingsSection.AUDIO -> AudioSection(uiState, viewModel)
        SettingsSection.CUSTOMIZE_SOUNDS -> CustomizeSoundsSection(uiState, viewModel)
        SettingsSection.THEME_FONTS -> ThemeFontsSection(uiState, viewModel)
        SettingsSection.THEME_BACKDROP -> ThemeBackdropSection(uiState, viewModel)
        SettingsSection.PRESENTATION_PAGES -> PresentationPagesSection(uiState, viewModel)
        SettingsSection.INTERFACE -> InterfaceSection(uiState, viewModel)
        SettingsSection.BOX_ART -> BoxArtSection(uiState, viewModel)
        SettingsSection.BACKDROP_PATTERNS -> BackdropPatternsSection(viewModel, hasFocus = !uiState.railFocused)
        SettingsSection.SCREENSAVER -> com.nendo.argosy.ui.screens.settings.sections.ScreensaverSection(uiState, viewModel)
        SettingsSection.CONTROLLER_GRIP -> ControllerGripSection(uiState, viewModel)
        SettingsSection.GAME_BUTTONS -> GameButtonsSection(uiState, viewModel)
        SettingsSection.CONTROLS -> ControlsGuideSection(uiState, viewModel)
        SettingsSection.HOME_SCREEN -> HomeScreenSection(uiState, viewModel)
        SettingsSection.HOME_SECTIONS -> HomeSectionsSection(viewModel)
        SettingsSection.PRESENTATION -> PresentationSection(uiState, viewModel)
        SettingsSection.LIBRARY_VIEW -> LibrarySection(uiState, viewModel)
        SettingsSection.DISPLAYS -> DisplaysSection(uiState, viewModel)
        SettingsSection.SCREENS -> ScreensSection(uiState, viewModel)
        SettingsSection.LAUNCH_TARGETS -> LaunchTargetsSection(uiState, viewModel)
        SettingsSection.AMBIENT_LED -> AmbientLedSection(uiState, viewModel)
        SettingsSection.CONTROLLER -> ControllerSection(uiState, viewModel)
        SettingsSection.NAVIGATION -> NavigationSection(uiState, viewModel)
        SettingsSection.SHORTCUTS -> ShortcutsSection(uiState, viewModel)
        SettingsSection.MANAGED_INSTALLERS -> ManagedInstallersSection(uiState, viewModel)
        SettingsSection.BUILTIN_EMULATOR -> BuiltinEmulatorSection(uiState, viewModel)
        SettingsSection.PLATFORMS -> EmulatorsSection(
            uiState = uiState,
            viewModel = viewModel,
            onLaunchSavePathPicker = onLaunchSavePathPicker
        )
        SettingsSection.CUSTOM_EMULATORS -> CustomEmulatorsSection(uiState, viewModel)
        SettingsSection.PLATFORM_DETAIL -> PlatformDetailSection(
            uiState = uiState,
            viewModel = viewModel,
            onLaunchSavePathPicker = onLaunchSavePathPicker
        )
        SettingsSection.EMULATOR_OPTIONS -> EmulatorOptionsSection(uiState, viewModel)
        SettingsSection.BUILTIN_VIDEO -> BuiltinVideoSection(uiState, viewModel)
        SettingsSection.BUILTIN_CONTROLS -> BuiltinControlsSection(uiState, viewModel)
        SettingsSection.BUILTIN_SAVES -> BuiltinSavesSection(uiState, viewModel)
        SettingsSection.CORE_MANAGEMENT -> CoreManagementSection(uiState, viewModel)
        SettingsSection.DOWNLOADED_CORES -> DownloadedCoresSection(uiState, viewModel)
        SettingsSection.CORE_OPTIONS -> CoreOptionsSection(uiState, viewModel)
        SettingsSection.BIOS -> BiosSection(uiState, viewModel)
        SettingsSection.SHADER_STACK -> ShaderStackSection(
            manager = viewModel.shaderChainManager,
            onBack = { viewModel.navigateBack() },
            scopeLabel = uiState.builtinVideo.currentPlatformContext?.platformName
                ?: androidx.compose.ui.res.stringResource(
                    com.nendo.argosy.R.string.settings_shell_shaderstack_scope_global
                )
        )
        SettingsSection.FRAME_PICKER -> FrameSection(uiState, viewModel)
        SettingsSection.PERMISSIONS -> PermissionsSection(uiState, viewModel)
        SettingsSection.DRIVERS -> DriversSection(uiState, viewModel)
        SettingsSection.PERFORMANCE_PROFILES -> PerformanceProfilesSection(uiState, viewModel)
        SettingsSection.PERFORMANCE_PROFILE_EDITOR -> PerformanceProfileEditorSection(uiState, viewModel)
        SettingsSection.GAME_OVERLAY -> OverlayEditorSection(uiState, viewModel)
        SettingsSection.ABOUT -> AboutSection(uiState, viewModel)
        SettingsSection.SOCIAL -> SocialSection(uiState, viewModel)
    }
}
