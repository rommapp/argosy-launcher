package com.nendo.argosy.ui.screens.settings

import androidx.annotation.StringRes
import com.nendo.argosy.R
import com.nendo.argosy.data.launcher.DroidDeckLauncher
import com.nendo.argosy.data.launcher.GameNativeLauncher
import com.nendo.argosy.data.model.GameOverlayLayout
import com.nendo.argosy.data.model.PrivilegedReach
import com.nendo.argosy.ui.common.OverlayPageUi
import com.nendo.argosy.data.model.PrivilegedRoute
import com.nendo.argosy.ui.common.BuiltinCoreSummary
import com.nendo.argosy.ui.common.DisplayText
import com.nendo.argosy.ui.components.TextEntryFocus
import com.nendo.argosy.ui.screens.settings.search.SettingsSearchState
import com.nendo.argosy.ui.components.TextEntryRow
import com.nendo.argosy.hardware.ClockLimits
import com.nendo.argosy.ui.components.tuning.ClockLimitRow
import com.nendo.argosy.ui.components.tuning.toClockLimits
import com.nendo.argosy.core.emulator.EmulatorDownloadState
import com.nendo.argosy.data.cache.GradientExtractionConfig
import com.nendo.argosy.ui.common.GradientExtractionResult
import com.nendo.argosy.data.cache.GradientPreset
import com.nendo.argosy.data.emulator.EmulatorDef
import com.nendo.argosy.data.emulator.EmulatorRegistry
import com.nendo.argosy.data.platform.PlatformDefinitions
import com.nendo.argosy.data.emulator.ExtensionOption
import com.nendo.argosy.data.emulator.InstalledEmulator
import com.nendo.argosy.data.emulator.RetroArchCore
import com.nendo.argosy.data.emulator.savepath.SavePathProblem
import com.nendo.argosy.data.local.entity.GameListItem
import com.nendo.argosy.data.local.entity.MissingLocalGame
import com.nendo.argosy.data.local.entity.PlatformEntity
import com.nendo.argosy.data.local.entity.PlatformLibretroSettingsEntity
import com.nendo.argosy.data.preferences.AppLanguage
import com.nendo.argosy.data.preferences.RecentNewGamesLimit
import com.nendo.argosy.data.preferences.ControlsPreferences
import com.nendo.argosy.data.repository.HardResetPreview
import com.nendo.argosy.domain.usecase.storage.GameStorageLocation
import com.nendo.argosy.data.preferences.BoxArtBorderStyle
import com.nendo.argosy.data.preferences.GripReserveMode
import com.nendo.argosy.data.preferences.BoxArtBorderThickness
import com.nendo.argosy.data.preferences.BoxArtCornerRadius
import com.nendo.argosy.data.preferences.BoxArtShape
import com.nendo.argosy.data.preferences.BoxArtGlowStrength
import com.nendo.argosy.data.preferences.BoxArtInnerEffect
import com.nendo.argosy.data.preferences.GlassBorderTint
import com.nendo.argosy.data.preferences.BoxArtInnerEffectThickness
import com.nendo.argosy.data.preferences.BoxArtOuterEffect
import com.nendo.argosy.data.preferences.BoxArtOuterEffectThickness
import com.nendo.argosy.data.preferences.GlowColorMode
import com.nendo.argosy.data.preferences.GridDensity
import com.nendo.argosy.data.preferences.MediaDownloadQuality
import com.nendo.argosy.data.preferences.MediaStreamingQuality
import com.nendo.argosy.data.preferences.MediaAudioLanguage
import com.nendo.argosy.data.preferences.MediaSubtitleLanguage
import com.nendo.argosy.data.preferences.MediaSubtitleMode
import com.nendo.argosy.data.preferences.NewBadgePlacement
import com.nendo.argosy.data.preferences.VideoWallpaperDim
import com.nendo.argosy.data.preferences.VideoWallpaperStyle
import com.nendo.argosy.data.preferences.HomeBackground
import com.nendo.argosy.data.preferences.SyncFilterPreferences
import com.nendo.argosy.data.preferences.PlatformIndicatorContent
import com.nendo.argosy.data.preferences.PlatformIndicatorStyle
import com.nendo.argosy.data.preferences.SystemIconPadding
import com.nendo.argosy.data.preferences.SystemIconPosition
import com.nendo.argosy.data.preferences.ThemeMode
import com.nendo.argosy.data.preferences.AmbientLedColorMode
import com.nendo.argosy.data.preferences.DisplayRoleOverride
import com.nendo.argosy.domain.model.ScreenRole
import com.nendo.argosy.domain.model.ArgosyPermission
import com.nendo.argosy.domain.model.PermissionAvailability
import com.nendo.argosy.domain.model.PermissionSnapshot
import com.nendo.argosy.data.preferences.EmulatorDisplayTarget
import com.nendo.argosy.core.input.SoundConfig
import com.nendo.argosy.ui.input.SoundPreset
import com.nendo.argosy.ui.theme.GRIP_RESERVE_DEFAULT_PERCENT
import com.nendo.argosy.ui.theme.backdrop.BackdropConfig
import com.nendo.argosy.core.input.SoundType
import com.nendo.argosy.util.LogLevel
import com.nendo.argosy.util.PlatformFilterLogic
import com.nendo.argosy.BuildConfig
import com.nendo.argosy.data.social.discord.DiscordPresenceState
import com.nendo.argosy.ui.screens.common.ClientCertState

enum class BuiltinPathType { SAVE, STATE }

data class BuiltinPathMigration(
    val pathType: BuiltinPathType,
    val oldPath: String,
    val newPath: String,
    val existingFileCount: Int
)

data class MusicRelocationPrompt(
    val oldPath: String,
    val newPath: String,
    val fileCount: Int
)

data class MediaRelocationPrompt(
    val oldPath: String,
    val newPath: String,
    val fileCount: Int
)

enum class SettingsSection {
    MAIN,
    ACCOUNTS,
    ROMM,
    SAVES,
    SYNC_SETTINGS,
    STEAM_SETTINGS,
    JELLYFIN,
    NAVIDROME,
    AUDIOBOOKSHELF,
    AUDIOBOOKSHELF_SERVER,
    NETWORK_BLUETOOTH,
    RETRO_ACHIEVEMENTS,
    METADATA_PROVIDERS,
    MISSING_ROMS,
    STORAGE,
    STORAGE_GAMES,
    STORAGE_MEDIA,
    STORAGE_AUDIOBOOKS,
    STORAGE_PLATFORM_GAMES,
    STORAGE_CACHES,
    PLAY_TIME,
    PLAY_TIME_PLATFORMS,
    PLAY_TIME_DEVICES,
    PLAY_TIME_GAMES,
    BIOS,
    THEME,
    AUDIO,
    CUSTOMIZE_SOUNDS,
    THEME_FONTS,
    THEME_BACKDROP,
    PRESENTATION_PAGES,
    INTERFACE,
    BOX_ART,
    BACKDROP_PATTERNS,
    SCREENSAVER,
    CONTROLLER_GRIP,
    GAME_BUTTONS,
    CONTROLS,
    HOME_SCREEN,
    HOME_SECTIONS,
    PRESENTATION,
    LIBRARY_VIEW,
    DISPLAYS,
    SCREENS,
    LAUNCH_TARGETS,
    AMBIENT_LED,
    CONTROLLER,
    NAVIGATION,
    SHORTCUTS,
    PLATFORMS,
    CUSTOM_EMULATORS,
    BUILTIN_EMULATOR,
    BUILTIN_VIDEO,
    BUILTIN_CONTROLS,
    BUILTIN_SAVES,
    SHADER_STACK,
    FRAME_PICKER,
    CORE_MANAGEMENT,
    CORE_OPTIONS,
    PLATFORM_DETAIL,
    EMULATOR_OPTIONS,
    SOCIAL,
    PERMISSIONS,
    DRIVERS,
    PERFORMANCE_PROFILES,
    PERFORMANCE_PROFILE_EDITOR,
    GAME_OVERLAY,
    MANAGED_INSTALLERS,
    ABOUT
}

enum class ConnectionStatus {
    CHECKING,
    ONLINE,
    OFFLINE,
    NOT_CONFIGURED
}

fun com.nendo.argosy.data.remote.romm.ServerState.toConnectionStatus(): ConnectionStatus = when (this) {
    com.nendo.argosy.data.remote.romm.ServerState.ONLINE -> ConnectionStatus.ONLINE
    com.nendo.argosy.data.remote.romm.ServerState.CONFIGURED_OFFLINE -> ConnectionStatus.OFFLINE
    com.nendo.argosy.data.remote.romm.ServerState.NOT_CONFIGURED -> ConnectionStatus.NOT_CONFIGURED
}

enum class RomMAuthMethod {
    DEVICE,
    PAIRING_CODE
}

internal const val ROMM_AUTH_METHOD_PICKER_KEY = "rommAuthMethod"

internal const val SYNC_REGION_MODE_PICKER_KEY = "syncRegionMode"

/**
 * Whether the external RetroArch configuration behind a platform's save and state paths was
 * read, was present but unreadable, or was not found at all.
 */
enum class RetroArchConfigStatus { LOADED, UNREADABLE, MISSING }

data class PlatformEmulatorConfig(
    val platform: PlatformEntity,
    val selectedEmulator: String?,
    val selectedEmulatorPackage: String? = null,
    val selectedCore: String? = null,
    val isUserConfigured: Boolean,
    val availableEmulators: List<InstalledEmulator>,
    val downloadableEmulators: List<EmulatorDef> = emptyList(),
    val availableCores: List<RetroArchCore> = emptyList(),
    val effectiveEmulatorIsRetroArch: Boolean = false,
    val effectiveEmulatorId: String? = null,
    val effectiveEmulatorPackage: String? = null,
    val effectiveEmulatorName: String? = null,
    val effectiveSavePath: String? = null,
    val savesBesideRom: Boolean = false,
    val isUserSavePathOverride: Boolean = false,
    val isEvaluatedSavePath: Boolean = false,
    val isFallbackSavePath: Boolean = false,
    val isPreferredSavePathReadable: Boolean = true,
    val showSavePath: Boolean = false,
    val retroArchConfigStatus: RetroArchConfigStatus = RetroArchConfigStatus.MISSING,
    val retroArchConfigPath: String? = null,
    val extensionOptions: List<ExtensionOption> = emptyList(),
    val selectedExtension: String? = null,
    val useFileUri: Boolean = false,
    val displayTarget: EmulatorDisplayTarget = EmulatorDisplayTarget.DEFAULT,
    val hasSecondaryDisplay: Boolean = false,
    val biosEmulatorId: String? = null,
    val biosEmulatorName: String? = null,
    val biosFolder: PlatformBiosFolder? = null,
    val extraSavePaths: List<ExtraSavePathEntry> = emptyList(),
    val builtinSaveLayout: String? = null
) {
    val hasInstalledEmulators: Boolean get() = availableEmulators.isNotEmpty()
    val isRetroArchSelected: Boolean get() = selectedEmulatorPackage?.startsWith("com.retroarch") == true
    val showCoreSelection: Boolean get() = com.nendo.argosy.data.emulator.EmulatorSettingScope
        .showsCoreSelection(effectiveEmulatorIsRetroArch || effectiveEmulatorId == EmulatorRegistry.BUILTIN_ID, availableCores.size)
    val showExtensionSelection: Boolean get() = com.nendo.argosy.data.emulator.EmulatorSettingScope
        .showsExtensionSelection(extensionOptions.size)
    val showLegacyModeOption: Boolean get() = effectiveEmulatorId == "drastic"
    val showDisplayTargetOption: Boolean get() = com.nendo.argosy.data.emulator.EmulatorSettingScope
        .showsDisplayTarget(hasSecondaryDisplay)

    fun savePathTarget(entry: ExtraSavePathEntry): EmulatorSavePathTarget =
        EmulatorSavePathTarget(platform.id, platform.slug, entry)
}

/**
 * A save folder for an emulator that per-game overrides launch on a platform whose own emulator
 * is a different one. [saveConfigId] keys the save configuration; [emulatorId] is the emulator.
 */
data class ExtraSavePathEntry(
    val emulatorId: String,
    val saveConfigId: String,
    val emulatorPackage: String,
    val emulatorName: String,
    val effectiveSavePath: String?,
    val isUserOverride: Boolean,
    val gameCount: Int
)

data class EmulatorSavePathTarget(
    val platformId: Long,
    val platformSlug: String,
    val entry: ExtraSavePathEntry
)

/**
 * The BIOS folder the platform's launch emulator reads, as the BIOS section shows it. [path] is
 * the first folder tried, null when the emulator names none.
 */
data class PlatformBiosFolder(
    val path: String?,
    val source: com.nendo.argosy.data.emulator.BiosFolderSource
) {
    companion object {
        fun of(folder: com.nendo.argosy.data.emulator.EffectiveBiosFolder): PlatformBiosFolder =
            PlatformBiosFolder(folder.paths.firstOrNull(), folder.source)
    }
}

data class EmulatorBiosFolderEditor(
    val emulatorId: String,
    val emulatorName: String,
    val text: String,
    val focus: TextEntryFocus = TextEntryFocus()
) {
    val isValid: Boolean get() = text.trim().startsWith("/")
}

data class EmulatorBiosFolderPick(
    val emulatorId: String,
    val emulatorName: String,
    val currentPath: String?
)

internal fun <T> List<T>.inPlatformsListOrder(platformOf: (T) -> PlatformEntity): List<T> =
    filter { platformOf(it).slug != "steam" }
        .sortedByDescending { platformOf(it).syncEnabled }

data class EmulatorUpdateInfo(
    val emulatorId: String,
    val currentVersion: String?,
    val latestVersion: String,
    val downloadUrl: String,
    val assetName: String,
    val assetSize: Long,
    val installedVariant: String? = null
)

data class EmulatorPickerInfo(
    val platformId: Long,
    val platformSlug: String,
    val platformName: String,
    val installedEmulators: List<InstalledEmulator>,
    val downloadableEmulators: List<EmulatorDef>,
    val selectedEmulatorName: String?,
    val updates: Map<String, EmulatorUpdateInfo> = emptyMap(),
    val downloadState: EmulatorDownloadState = EmulatorDownloadState.Idle,
    val downloadingEmulatorId: String? = null,
    val builtinCore: BuiltinCoreSummary? = null
)

data class VariantOption(
    val assetName: String,
    val downloadUrl: String,
    val fileSize: Long,
    val variant: String
)

data class VariantPickerInfo(
    val emulatorId: String,
    val emulatorName: String,
    val variants: List<VariantOption>
)

data class CorePickerInfo(
    val platformId: Long,
    val platformSlug: String,
    val platformName: String,
    val availableCores: List<RetroArchCore>,
    val selectedCoreId: String?
)

data class DisplayState(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val primaryColor: Int? = null,
    val surfaceTintBleed: Int = 0,
    val surfaceMaterial: com.nendo.argosy.data.preferences.SurfaceMaterial =
        com.nendo.argosy.data.preferences.SurfaceMaterial.AUTO,
    val surfaceMaterialStrength: Int = com.nendo.argosy.ui.theme.generated.ComponentDefaults.SurfaceMaterial.strengthDefault,
    val surfaceBackdrop: BackdropConfig = BackdropConfig(),
    val displayFontName: String? = null,
    val bodyFontName: String? = null,
    val displayFontScale: Int = 100,
    val bodyFontScale: Int = 100,
    val gridDensity: GridDensity = GridDensity.NORMAL,
    val libraryLayout: com.nendo.argosy.data.preferences.LibraryLayout =
        com.nendo.argosy.data.preferences.LibraryLayout.GRID,
    val homeArtBlur: Int = 0,
    val backgroundSaturation: Int = 100,
    val backgroundOpacity: Int = 100,
    val customBackgroundPath: String? = null,
    val homeBackground: HomeBackground = HomeBackground.GAME_ART,
    val homeLayout: com.nendo.argosy.domain.model.HomeLayoutSettings =
        com.nendo.argosy.domain.model.HomeLayoutSettings(),
    val presentationStyle: com.nendo.argosy.domain.model.PresentationStyle =
        com.nendo.argosy.domain.model.PresentationStyle(),
    val presentationBackgroundBlur: Int = 0,
    val box3dCapableGames: Int = 0,
    val libraryBoxArt3d: Boolean = false,
    val hideSystemNavigationBar: Boolean = true,
    val hideSystemStatusBar: Boolean = true,
    val screenOrientation: com.nendo.argosy.data.preferences.ScreenOrientationMode =
        com.nendo.argosy.data.preferences.ScreenOrientationMode.AUTO,
    val filePicker: com.nendo.argosy.data.preferences.FilePickerMode =
        com.nendo.argosy.data.preferences.FilePickerMode.SYSTEM,
    val quickPanelInEmulators: Boolean = false,
    val showAccessibilityPrompt: Boolean = false,
    val lockScreen: com.nendo.argosy.data.preferences.LockScreenSettings =
        com.nendo.argosy.data.preferences.LockScreenSettings(),
    val homeAppAvailable: Boolean = true,
    val isDefaultHome: Boolean = false,
    val preLaunchRecaps: Boolean = true,
    val monthlyRecap: Boolean = true,
    val notificationsEnabled: Boolean = true,
    val notifyDownloadsFinished: Boolean = true,
    val notifyBattery: Boolean = true,
    val notifyCharging: Boolean = true,
    val notifyControllers: Boolean = true,
    val noticeCorner: com.nendo.argosy.data.preferences.NoticeCorner =
        com.nendo.argosy.data.preferences.NoticeCorner.DEFAULT,
    val iconPack: String? = null,
    val iconPacks: List<com.nendo.argosy.data.model.IconPack> = emptyList(),
    val boxArtShape: BoxArtShape = BoxArtShape.STANDARD,
    val boxArtCornerRadius: BoxArtCornerRadius = BoxArtCornerRadius.MEDIUM,
    val boxArtBorderThickness: BoxArtBorderThickness = BoxArtBorderThickness.MEDIUM,
    val boxArtBorderStyle: BoxArtBorderStyle = BoxArtBorderStyle.SOLID,
    val glassBorderTint: GlassBorderTint = GlassBorderTint.OFF,
    val boxArtGlowStrength: BoxArtGlowStrength = BoxArtGlowStrength.MEDIUM,
    val boxArtOuterEffect: BoxArtOuterEffect = BoxArtOuterEffect.GLOW,
    val boxArtOuterEffectThickness: BoxArtOuterEffectThickness = BoxArtOuterEffectThickness.MEDIUM,
    val glowColorMode: GlowColorMode = GlowColorMode.AUTO,
    val boxArtInnerEffect: BoxArtInnerEffect = BoxArtInnerEffect.SHADOW,
    val boxArtInnerEffectThickness: BoxArtInnerEffectThickness = BoxArtInnerEffectThickness.MEDIUM,
    val gradientPreset: GradientPreset = GradientPreset.BALANCED,
    val gradientAdvancedMode: Boolean = false,
    val systemIconPosition: SystemIconPosition = SystemIconPosition.TOP_LEFT,
    val systemIconPadding: SystemIconPadding = SystemIconPadding.MEDIUM,
    val platformIndicatorStyle: PlatformIndicatorStyle = PlatformIndicatorStyle.TAB,
    val platformIndicatorContent: PlatformIndicatorContent = PlatformIndicatorContent.NAME,
    val libraryDefaultSort: String = "TITLE",
    val libraryDefaultSortDescending: Boolean? = null,
    val sortInstalledFirst: Boolean = false,
    val sortFavoritesFirst: Boolean = false,
    val libraryDefaultSource: String = "ALL",
    val libraryDefaultPlatformId: Long? = null,
    val libraryDefaultRegions: Set<String> = emptySet(),
    val libraryDefaultPlayers: com.nendo.argosy.domain.model.PlayerCountBucket? = null,
    val libraryRegionOptions: List<String> = emptyList(),
    val videoWallpaperEnabled: Boolean = false,
    val videoWallpaperDelaySeconds: Int = 3,
    val videoWallpaperMuted: Boolean = com.nendo.argosy.ui.theme.generated.ComponentDefaults.Background.videoWallpaperMuted,
    val videoWallpaperStyle: VideoWallpaperStyle = VideoWallpaperStyle.FULL_SCREEN,
    val videoWallpaperDim: VideoWallpaperDim = VideoWallpaperDim.MEDIUM,
    val uiScaleStep: com.nendo.argosy.data.preferences.UiScaleStep =
        com.nendo.argosy.data.preferences.UiScaleStep.DEFAULT,
    val largestUiScale: com.nendo.argosy.data.preferences.UiScaleStep =
        com.nendo.argosy.data.preferences.UiScaleStep.EXTRA_LARGE,
    val reduceAnimations: Boolean = false,
    val gripReserveMode: GripReserveMode = GripReserveMode.OFF,
    val gripReservePercent: Int = GRIP_RESERVE_DEFAULT_PERCENT,
    val gripAutoControllers: com.nendo.argosy.domain.model.GripAutoControllers =
        com.nendo.argosy.domain.model.GripAutoControllers(),
    val showGripControllerModal: Boolean = false,
    val ambientLedEnabled: Boolean = false,
    val ambientLedBrightness: Int = 100,
    val ambientLedAudioBrightness: Boolean = true,
    val ambientLedAudioColors: Boolean = false,
    val ambientLedColorMode: AmbientLedColorMode = AmbientLedColorMode.DOMINANT_3,
    val ambientLedCoverArtEnabled: Boolean = true,
    val ambientLedCustomColor: Boolean = false,
    val ambientLedCustomColorHue: Int = 200,
    val ambientLedTransitionMs: Int = 250,
    val ambientLedScreenEnabled: Boolean = false,
    val ambientLedAchievementFlash: Boolean = true,
    val ambientLedAvailable: Boolean = false,
    val hasScreenCapturePermission: Boolean = true,
    val hasSecondaryDisplay: Boolean = false,
    val hasPhysicalSecondaryDisplay: Boolean = false,
    val lidSleepSupported: Boolean = false,
    val lidSleepEnabled: Boolean = true,
    val dualScreenEnabled: Boolean = false,
    val dualScreenMatchSize: Boolean = false,
    val dualScreenMatchSizeAvailable: Boolean = false,
    val displayRoleOverride: DisplayRoleOverride = DisplayRoleOverride.AUTO,
    val gamesLaunchTarget: EmulatorDisplayTarget = EmulatorDisplayTarget.PRESENTATION,
    val appsLaunchTarget: EmulatorDisplayTarget = EmulatorDisplayTarget.DEFAULT,
    val launchTargetScreens: LaunchTargetScreens = LaunchTargetScreens(),
    val launchTargetSetCount: Int = 0,
    val controlScreens: ControlScreenNumbers = ControlScreenNumbers(),
    val navigationMenu: NavigationMenuChoices = NavigationMenuChoices(),
    val dockPin: com.nendo.argosy.domain.model.DockPin = com.nendo.argosy.domain.model.DockPin.CONTROL,
    val screens: List<ScreenAssignment> = emptyList(),
    val screenRoleModalOpen: Boolean = false,
    val screenRoleModalFocus: Int = 0,
    val installedOnlyHome: Boolean = false,
    val recentNewGamesLimit: Int = RecentNewGamesLimit.DEFAULT,
    val newBadgePlacement: NewBadgePlacement = NewBadgePlacement.RIGHT,
    val showStatusClock: Boolean = true,
    val showStatusBattery: Boolean = true,
    val showStatusNetwork: Boolean = false,
    val compactStatusBar: Boolean = false
) {
    /**
     * The step this screen draws at: the stored one, or the largest it has room for.
     */
    val drawnUiScale: com.nendo.argosy.data.preferences.UiScaleStep
        get() = minOf(uiScaleStep, largestUiScale)

    val secondaryDisplayUnsupported: Boolean
        get() = dualScreenEnabled && hasPhysicalSecondaryDisplay && !hasSecondaryDisplay

    val iconPackOptions: List<String?>
        get() = listOf<String?>(null) + iconPacks.map { it.packageName }

    val selectedIconPackIndex: Int
        get() = iconPackOptions.indexOf(iconPack).coerceAtLeast(0)
}

/**
 * The screen number holding each launch role right now, role swap applied. Null for a role no
 * attached screen holds.
 */
data class LaunchTargetScreens(
    val primary: Int? = null,
    val presentation: Int? = null,
    val appScreen: Int? = null
) {
    val options: List<EmulatorDisplayTarget>
        get() = listOfNotNull(
            EmulatorDisplayTarget.PRESENTATION,
            EmulatorDisplayTarget.PRIMARY,
            EmulatorDisplayTarget.APP_SCREEN.takeIf { appScreen != null }
        )

    fun shown(stored: EmulatorDisplayTarget): EmulatorDisplayTarget = when {
        stored != EmulatorDisplayTarget.DEFAULT -> stored
        appScreen != null -> EmulatorDisplayTarget.APP_SCREEN
        else -> EmulatorDisplayTarget.PRESENTATION
    }

    fun numberFor(target: EmulatorDisplayTarget): Int? = when (target) {
        EmulatorDisplayTarget.PRIMARY -> primary
        EmulatorDisplayTarget.PRESENTATION -> presentation
        EmulatorDisplayTarget.APP_SCREEN -> appScreen
        EmulatorDisplayTarget.DEFAULT -> null
    }

    fun lacksAppScreen(target: EmulatorDisplayTarget): Boolean =
        target == EmulatorDisplayTarget.APP_SCREEN && appScreen == null
}

data class ScreenAssignment(
    val key: String,
    val displayId: Int,
    val number: Int,
    val widthPx: Int,
    val heightPx: Int,
    val builtIn: Boolean,
    val role: ScreenRole
)

data class ControlsState(
    val hapticEnabled: Boolean = true,
    val vibrationStrength: Float = ControlsPreferences.DEFAULT_HAPTIC_STRENGTH,
    val controllerLayout: String = "auto",
    val detectedLayout: String? = null,
    val detectedDeviceName: String? = null,
    val swapAB: Boolean = false,
    val swapXY: Boolean = false,
    val swapStartSelect: Boolean = false,
    val buttonIcons: String = com.nendo.argosy.core.input.ControllerProfile.ICONS_POSITION,
    val controllerProfileSaved: Boolean = false,
    val selectLCombo: String = "quick_menu",
    val selectRCombo: String = "quick_settings",
    val hasUsageStatsPermission: Boolean = false,
    val hasSecondaryDisplay: Boolean = false,
    val menuWrapMode: com.nendo.argosy.data.preferences.MenuWrapMode = com.nendo.argosy.data.preferences.MenuWrapMode.HARD_STOP,
    val selectSwapMode: com.nendo.argosy.data.preferences.SelectSwapMode = com.nendo.argosy.data.preferences.SelectSwapMode.HOLD,
    val gameButtons: com.nendo.argosy.data.model.GameButtons = com.nendo.argosy.data.model.GameButtons(),
    val gameButtonsGesture: com.nendo.argosy.data.model.GameButtonGesture =
        com.nendo.argosy.data.model.GameButtonGesture.PRESS,
    val gameButtonsPicker: com.nendo.argosy.data.model.GameButtonSlot? = null,
    val gameButtonsPickerFocus: Int = 0,
    val controlsGuideView: com.nendo.argosy.data.model.GameButtonView = com.nendo.argosy.data.model.GameButtonView.HOME,
    val openNavigationKey: Int = com.nendo.argosy.data.preferences.ControlsPreferences.DEFAULT_OPEN_NAVIGATION_KEY,
    val openQuickPanelKey: Int = com.nendo.argosy.data.preferences.ControlsPreferences.DEFAULT_OPEN_QUICK_PANEL_KEY,
    val shortcutCaptureTarget: com.nendo.argosy.ui.input.UiShortcut? = null,
    val navRingRoutes: List<String> = com.nendo.argosy.ui.navigation.NavRing.DEFAULT_TOKENS,
    val quickNavigation: Boolean = true,
    val navBarAutoHide: Boolean = true,
    val ignoreControllerTouchpad: Boolean = true,
    val systemHotkeysEnabled: Boolean = true,
    val homeButtonInGames: Boolean = true,
    val systemHomeCombo: List<Int>? = null,
    val systemBackCombo: List<Int>? = null,
    val systemScreenshotCombo: List<Int>? = null,
    val overlayCombos: com.nendo.argosy.data.preferences.OverlayCombos = com.nendo.argosy.data.preferences.OverlayCombos(),
    val systemComboCaptureTarget: com.nendo.argosy.hardware.SystemHotkeyAction? = null,
    val showNavRingModal: Boolean = false,
    val navRingFocusIndex: Int = 0,
    val navRingReorder: com.nendo.argosy.ui.components.ListReorder<String>? = null,
    val showButtonCheck: Boolean = false,
    val navRingHidden: Set<String> = emptySet(),
    val drawerHiddenPages: Set<String> = emptySet(),
    val showDrawerPagesModal: Boolean = false,
    val drawerPagesFocusIndex: Int = 0,
    val virtualControllers: com.nendo.argosy.ui.screens.settings.delegates.VirtualControllersUi =
        com.nendo.argosy.ui.screens.settings.delegates.VirtualControllersUi()
) {
    val navRingVisible: List<String>
        get() = com.nendo.argosy.ui.navigation.NavRing.visible(navRingRoutes, navRingHidden)

    val navRingRows: List<String>
        get() = com.nendo.argosy.ui.navigation.NavRing.rows(navRingRoutes, navRingHidden)

    val navRingHeld: String?
        get() = navRingReorder?.let { navRingVisible.getOrNull(it.heldIndex) }

    fun systemCombo(action: com.nendo.argosy.hardware.SystemHotkeyAction): List<Int> = when (action) {
        com.nendo.argosy.hardware.SystemHotkeyAction.HOME ->
            com.nendo.argosy.hardware.SystemHotkeyCombos.home(systemHomeCombo)
        com.nendo.argosy.hardware.SystemHotkeyAction.BACK ->
            com.nendo.argosy.hardware.SystemHotkeyCombos.back(systemBackCombo, swapAB, swapStartSelect)
        com.nendo.argosy.hardware.SystemHotkeyAction.QUICK_PANEL ->
            com.nendo.argosy.hardware.SystemHotkeyCombos.overlay(overlayCombos.quickPanel)
        com.nendo.argosy.hardware.SystemHotkeyAction.RESUME ->
            com.nendo.argosy.hardware.SystemHotkeyCombos.overlay(overlayCombos.resume)
        com.nendo.argosy.hardware.SystemHotkeyAction.SCREENSHOT ->
            com.nendo.argosy.hardware.SystemHotkeyCombos.screenshot(systemScreenshotCombo)
    }

    fun isSystemComboCustom(action: com.nendo.argosy.hardware.SystemHotkeyAction): Boolean {
        val stored = when (action) {
            com.nendo.argosy.hardware.SystemHotkeyAction.HOME -> systemHomeCombo
            com.nendo.argosy.hardware.SystemHotkeyAction.BACK -> systemBackCombo
            com.nendo.argosy.hardware.SystemHotkeyAction.QUICK_PANEL -> overlayCombos.quickPanel
            com.nendo.argosy.hardware.SystemHotkeyAction.RESUME -> overlayCombos.resume
            com.nendo.argosy.hardware.SystemHotkeyAction.SCREENSHOT -> systemScreenshotCombo
        }
        return stored != null && com.nendo.argosy.hardware.SystemHotkeyCombos.isValid(stored)
    }
}

fun ControlsState.shortcutKey(shortcut: com.nendo.argosy.ui.input.UiShortcut): Int = when (shortcut) {
    com.nendo.argosy.ui.input.UiShortcut.OPEN_NAVIGATION -> openNavigationKey
    com.nendo.argosy.ui.input.UiShortcut.OPEN_QUICK_PANEL -> openQuickPanelKey
}

data class ManagedInstallerRow(
    val id: Long,
    val displayName: String,
    val repoLabel: String,
    val packageName: String?,
    val installed: Boolean,
    val locked: Boolean,
    val updateAvailable: Boolean,
    val tagAtInstall: String?,
    val latestSeenTag: String?,
    val includePrereleases: Boolean = false,
    val imeEnabled: Boolean = false,
    val imeActive: Boolean = false
)

data class ManagedInstallersState(
    val rows: List<ManagedInstallerRow> = emptyList(),
    val busyId: Long? = null,
    val busyProgress: Float = 0f,
    @androidx.annotation.StringRes val statusRes: Int? = null,
    val failedId: Long? = null,
    @androidx.annotation.StringRes val failedRes: Int? = null,
    val checking: Boolean = false,
    val showAddModal: Boolean = false,
    val addText: String = "",
    val addFocus: TextEntryFocus = TextEntryFocus(),
    @androidx.annotation.StringRes val addErrorRes: Int? = null,
    val showVariantPicker: Boolean = false,
    val variantAssetNames: List<String> = emptyList(),
    val variantFocusIndex: Int = 0,
    val confirmRemoveId: Long? = null,
    val confirmRemoveName: String = ""
)

data class ArgosyKeyboardSettingsState(
    val status: com.nendo.argosy.ime.ArgosyKeyboardStatus = com.nendo.argosy.ime.ArgosyKeyboardStatus.UNAVAILABLE,
    val size: com.nendo.argosy.data.preferences.SystemKeyboardSize =
        com.nendo.argosy.data.preferences.SystemKeyboardSize.COMFORT
)

data class DsScreenLayoutSettingsState(
    val upright: com.nendo.argosy.data.preferences.DsScreenLayout =
        com.nendo.argosy.data.preferences.DsScreenLayouts().upright,
    val sideways: com.nendo.argosy.data.preferences.DsScreenLayout =
        com.nendo.argosy.data.preferences.DsScreenLayouts().sideways
) {
    fun layoutFor(
        orientation: com.nendo.argosy.data.preferences.DsScreenOrientation
    ): com.nendo.argosy.data.preferences.DsScreenLayout = when (orientation) {
        com.nendo.argosy.data.preferences.DsScreenOrientation.UPRIGHT -> upright
        com.nendo.argosy.data.preferences.DsScreenOrientation.SIDEWAYS -> sideways
    }
}

data class PerformanceProfileRow(
    val id: String,
    val name: String,
    val deviceModel: String,
    val cpuMaxKhz: List<Int>,
    val gpuMaxHz: Int,
    val usable: Boolean
)

data class PerformanceProfileEditorState(
    val profileId: String,
    val name: String,
    val limits: List<ClockLimitRow>,
    val savedIndices: List<Int>,
    val saving: Boolean = false,
    val showDiscardPrompt: Boolean = false
) {
    val dirty: Boolean get() = limits.map { it.index } != savedIndices
    val clockLimits: ClockLimits get() = limits.toClockLimits()
}

enum class PerformanceProfileAction(@StringRes val labelRes: Int) {
    RENAME(R.string.settings_perf_profiles_action_rename),
    DUPLICATE(R.string.settings_perf_profiles_action_duplicate),
    DELETE(R.string.settings_perf_profiles_action_delete)
}

data class PerformancePlatformRow(val slug: String, val name: String)

data class PerformanceProfilesState(
    val available: Boolean = false,
    val tuningEnabled: Boolean = false,
    val profiles: List<PerformanceProfileRow> = emptyList(),
    val defaultProfileId: String? = null,
    val platformProfileIds: Map<String, String> = emptyMap(),
    val platforms: List<PerformancePlatformRow> = emptyList(),
    val optionsFor: String? = null,
    val optionsFocusIndex: Int = 0,
    val renameFor: String? = null,
    val renameText: String = "",
    val renameFocus: TextEntryFocus = TextEntryFocus(),
    val deleteFor: String? = null,
    val editor: PerformanceProfileEditorState? = null
) {
    val usableProfiles: List<PerformanceProfileRow> get() = profiles.filter { it.usable }

    /**
     * Picker choices for an assignment tier in display order: null for no assignment at that tier,
     * the built-in Stock id, then every profile usable on this device.
     */
    val tierChoices: List<String?>
        get() = listOf(null, com.nendo.argosy.data.model.PerformanceProfile.STOCK_ID) + usableProfiles.map { it.id }

    fun profile(id: String?): PerformanceProfileRow? = profiles.firstOrNull { it.id == id }
}

data class SoundValueLabel(
    val primary: DisplayText,
    val secondary: String? = null,
    val secondaryPrefix: String? = null
)

data class SoundState(
    val enabled: Boolean = false,
    val volume: Int = 40,
    val soundConfigs: Map<SoundType, SoundConfig> = emptyMap(),
    val showSoundPicker: Boolean = false,
    val soundPickerType: SoundType? = null,
    val soundPickerFocusIndex: Int = 0,
    val musicApiSupported: Boolean = false
) {
    val presets: List<SoundPreset>
        get() = buildList {
            add(SoundPreset.DEFAULT)
            if (musicApiSupported) add(SoundPreset.ROMM_MUSIC)
            add(SoundPreset.CUSTOM)
            add(SoundPreset.SILENT)
        }

    fun getCurrentPresetForType(type: SoundType): SoundPreset? {
        val config = soundConfigs[type] ?: return SoundPreset.DEFAULT
        if (config.isRommSource) return SoundPreset.ROMM_MUSIC
        if (config.customFilePath != null) return SoundPreset.CUSTOM
        return SoundPreset.entries.find { it.name == config.presetName }
    }

    fun getSoundValueForType(type: SoundType): SoundValueLabel {
        val defaultLabel = DisplayText.Res(R.string.settings_sound_value_default)
        val config = soundConfigs[type] ?: return SoundValueLabel(defaultLabel)
        val path = config.customFilePath
        if (path != null) {
            val rawTrackName = path.substringAfterLast('/')
                .substringBeforeLast('.')
                .replace(TRACK_NUMBER_PREFIX, "")
            val trackName = if (rawTrackName.isBlank()) {
                DisplayText.Res(R.string.settings_sound_value_custom_fallback)
            } else {
                DisplayText.Raw(rawTrackName)
            }
            if (config.isRommSource) {
                val gameDir = path.substringBeforeLast('/')
                val gameName = gameDir.substringAfterLast('/')
                val platformFolder = gameDir.substringBeforeLast('/').substringAfterLast('/')
                val platform = PlatformDefinitions.shortNameForDisplayName(platformFolder) ?: platformFolder
                return SoundValueLabel(trackName, gameName, platform)
            }
            return SoundValueLabel(trackName)
        }
        val presetLabel = SoundPreset.entries.find { it.name == config.presetName }?.displayName
        return SoundValueLabel(presetLabel?.let { DisplayText.Raw(it) } ?: defaultLabel)
    }

    companion object {
        private val TRACK_NUMBER_PREFIX = Regex("^\\d+\\s*-\\s*")
    }
}

data class AmbientAudioState(
    val enabled: Boolean = false,
    val volume: Int = 50,
    val gameVolume: Int = ControlsPreferences.DEFAULT_AMBIENT_AUDIO_GAME_VOLUME,
    val bookGameVolume: Int = 100,
    val shuffle: Boolean = false,
    val gameDetailThemeEnabled: Boolean = false,
    val currentTrackName: String? = null,
    val playlistEntryCount: Int = 0,
    val musicDirPath: String? = null,
    val defaultMusicDirPath: String? = null,
    val pendingMusicRelocation: MusicRelocationPrompt? = null
) {
    val isCustomMusicLocation: Boolean
        get() = musicDirPath != null && defaultMusicDirPath != null && musicDirPath != defaultMusicDirPath
}

data class OverlaySettingsState(
    val layout: GameOverlayLayout = GameOverlayLayout(),
    val canDrag: Boolean = true,
    val hasRoot: Boolean = false,
    val chip: Int = 0,
    val backdropPath: String? = null
) {
    val page: OverlayPageUi
        get() = OverlayPageUi(layout = layout, canDrag = canDrag, hasRoot = hasRoot, overlayOn = layout.enabled)
}

data class EmulatorState(
    val platforms: List<PlatformEmulatorConfig> = emptyList(),
    val systemIds: List<com.nendo.argosy.data.platform.PlatformSystemId> = emptyList(),
    val installedEmulators: List<InstalledEmulator> = emptyList(),
    val platformSubFocusIndex: Int = 0,
    val showEmulatorPicker: Boolean = false,
    val emulatorPickerInfo: EmulatorPickerInfo? = null,
    val emulatorPickerFocusIndex: Int = 0,
    val showSavePathModal: Boolean = false,
    val savePathModalInfo: SavePathModalInfo? = null,
    val savePathModalFocusIndex: Int = 0,
    val savePathModalButtonIndex: Int = 0,
    val installedCoreCount: Int = 0,
    val totalCoreCount: Int = 0,
    val coreUpdatesAvailable: Int = 0,
    val builtinLibretroEnabled: Boolean = true,
    val closeEmulatorOnSessionEnd: Boolean = false,
    val externalGamesStayOpen: Boolean = false,
    val architectureDisplay: String = "",
    val ingameMenuTwoColumn: Boolean = false,
    val emulatorUpdateVersions: Map<String, String> = emptyMap(),
    val showVariantPicker: Boolean = false,
    val variantPickerInfo: VariantPickerInfo? = null,
    val variantPickerFocusIndex: Int = 0,
    val updateModal: EmulatorUpdateModal? = null,
    val updateModalFocusIndex: Int = 0,
    val showLaunchArgsModal: Boolean = false,
    val launchArgsModalState: LaunchArgsModalState? = null,
    val showAppPickerModal: Boolean = false,
    val appPickerModalState: AppPickerModalState? = null,
    val showMemcardPicker: Boolean = false,
    val memcardPickerInfo: MemcardPickerInfo? = null,
    val memcardPickerFocusIndex: Int = 0,
    val platformReorder: com.nendo.argosy.ui.components.ListReorder<PlatformEmulatorConfig>? = null,
    val emulatorListCheck: EmulatorListCheck = EmulatorListCheck.IDLE
) {
    val assignedUpdatesAvailable: Int
        get() = platforms.count { config ->
            config.effectiveEmulatorId != null && config.effectiveEmulatorId in emulatorUpdateVersions
        }

    val activePlatforms: List<PlatformEmulatorConfig>
        get() = platforms.filter { it.platform.syncEnabled }

    val isReorderingPlatforms: Boolean
        get() = platformReorder != null

    val heldPlatformId: Long?
        get() = platformReorder?.let { activePlatforms.getOrNull(it.heldIndex)?.platform?.id }
}

enum class EmulatorListCheck {
    IDLE,
    CHECKING,
    UPDATED,
    UNCHANGED,
    FAILED,
    NEEDS_NEWER_APP
}

data class EmulatorUpdateModal(
    val emulatorId: String,
    val emulatorName: String,
    val state: UpdateModalState = UpdateModalState.Fetching
)

data class CustomEmulatorWarningUi(
    val text: com.nendo.argosy.ui.common.DisplayText,
    val platformSlugs: Set<String> = emptySet()
)

data class CustomEmulatorFileUi(
    val fileName: String,
    val loadedCount: Int,
    val errors: List<com.nendo.argosy.ui.common.DisplayText>
)

/**
 * The custom emulator folder as last loaded. [warnings] holds only errors that name a platform;
 * [folderErrors] and every file error show in the Custom Emulators screen.
 */
data class CustomEmulatorsState(
    val files: List<CustomEmulatorFileUi> = emptyList(),
    val folderErrors: List<com.nendo.argosy.ui.common.DisplayText> = emptyList(),
    val warnings: List<CustomEmulatorWarningUi> = emptyList(),
    val reloading: Boolean = false
) {
    val loadedCount: Int get() = files.sumOf { it.loadedCount }
    val errorCount: Int get() = folderErrors.size + files.sumOf { it.errors.size }

    fun warningsFor(platformSlug: String): List<CustomEmulatorWarningUi> {
        val canonical = com.nendo.argosy.data.platform.PlatformDefinitions.getCanonicalSlug(platformSlug)
        return warnings.filter { canonical in it.platformSlugs }
    }
}

data class AppPickerModalState(
    val platformId: Long,
    val platformName: String,
    val platformSlug: String,
    val apps: List<com.nendo.argosy.data.platform.LaunchableApp> = emptyList(),
    val focusIndex: Int = 0,
    val createCustomProfile: Boolean = false
)

data class LaunchArgsModalState(
    val platformId: Long,
    val platformName: String,
    val emulatorId: String,
    val emulatorName: String,
    val focusIndex: Int = 0,
    val override: com.nendo.argosy.data.local.entity.EmulatorLaunchArgsEntity? = null,
    val defaultLaunchMethod: String = "INTENT",
    val defaultFlagsMask: Int = 0,
    val defaultMimeType: String? = null,
    val defaultDataBinding: String = "None",
    val defaultExtraBinding: String = "None",
    val defaultClipDataBinding: String = "None",
    /** Opaque data binding (scheme URI, game ID) -- not user-cycleable. */
    val dataBindingLocked: Boolean = false,
    /** Non-path extras (title ID array) -- not user-cycleable. */
    val extraBindingLocked: Boolean = false,
    val showCustomExtrasInput: Boolean = false
)

sealed interface RootScriptDialogState {
    data class ConfirmBackup(
        val script: com.nendo.argosy.data.model.RootScript,
        val backupPath: String,
        val focusIndex: Int = CANCEL_FOCUS
    ) : RootScriptDialogState {
        companion object {
            const val CANCEL_FOCUS = 0
            const val CONTINUE_FOCUS = 1
        }
    }
    data class Running(val script: com.nendo.argosy.data.model.RootScript) : RootScriptDialogState
    data class Finished(
        val result: com.nendo.argosy.data.model.RootScriptResult,
        val focusIndex: Int = 0
    ) : RootScriptDialogState {
        val offersReboot: Boolean
            get() = result is com.nendo.argosy.data.model.RootScriptResult.Ran &&
                result.script.needsReboot &&
                result.outcome == com.nendo.argosy.data.model.RootScriptOutcome.OK
    }
}

sealed class UpdateModalState {
    data object Fetching : UpdateModalState()
    data class SelectVariant(val variants: List<VariantOption>) : UpdateModalState()
    data class Downloading(val progress: Float) : UpdateModalState()
    data object WaitingForInstall : UpdateModalState()
    data object Installed : UpdateModalState()
    data class Failed(val message: String) : UpdateModalState()
}

data class PlatformContext(
    val platformId: Long,
    val platformName: String,
    val platformSlug: String
)

data class PlatformDetailState(
    val platformIndex: Int = 0,
    val showRemoveConfirm: Boolean = false,
    val combineRestoreCount: Int = 0,
    val totalGames: Int = 0,
    val downloadedGames: Int = 0,
    val removableFiles: Int = 0,
    val favorites: Int = 0,
    val totalPlayTimeMs: Long = 0,
    val packagePathAccess: com.nendo.argosy.data.emulator.PackageDataAccess? = null,
    val biosTotal: Int = 0,
    val biosDownloaded: Int = 0,
    val hasBiosRequirements: Boolean = false,
    val effectiveRomPath: String? = null,
    val customRomPath: String? = null,
    val effectiveSavePath: String? = null,
    val isUserSavePathOverride: Boolean = false,
    val effectiveStatePath: String? = null,
    val isUserStatePathOverride: Boolean = false,
    val supportsStatePath: Boolean = false,
    val isScanning: Boolean = false,
    val downloadedSizeBytes: Long = 0,
    val downloadOverrides: Map<String, Boolean> = emptyMap(),
    val globalDownloadDefaults: Map<String, Boolean> = emptyMap(),
    val showDownloadDefaults: Boolean = false,
    val downloadDefaultsFocusIndex: Int = 0,
    val downloadDefaultsSlug: String? = null,
    val serverConvertsDownloads: Boolean = false
) {
    val playTimeFormatted: String get() {
        if (totalPlayTimeMs <= 0) return "--"
        val totalMinutes = totalPlayTimeMs / 60_000
        val hours = totalMinutes / 60
        val minutes = totalMinutes % 60
        return if (hours > 0) "${hours}h ${minutes}m" else "${minutes}m"
    }
}

data class BuiltinVideoState(
    val shader: String = "None",
    val shaderChainJson: String = "",
    val filter: String = "Auto",
    val aspectRatio: String = "Core Provided",
    val portraitPosition: String = "Auto",
    val skipDuplicateFrames: Boolean = false,
    val blackFrameInsertion: Boolean = false,
    val displayRefreshRate: Float = 60f,
    val fastForwardEnabled: Boolean = true,
    val fastForwardSpeed: String = "4x",
    val rotation: String = "Auto",
    val overscanCrop: String = "Off",
    val framesEnabled: Boolean = false,
    val blurredFill: Boolean = false,
    val lowLatencyAudio: Boolean = true,
    val audioVolume: String = "100%",
    val audioLatency: String = com.nendo.argosy.core.emulator.AudioLatencySteps.AUTO_TOKEN,
    val vsync: Boolean = true,
    val rewindEnabled: Boolean = true,
    val rewindSpeed: String = "1x",
    val rewindBufferDuration: String = "15s",
    val autoSaveState: Boolean = true,
    val autoRestoreState: Boolean = true,
    val preferNewerServerSave: Boolean = true,
    val hwCoreSaveStatesEnabled: Boolean = false,
    val savePath: String = "",
    val statePath: String = "",
    val isCustomSavePath: Boolean = false,
    val isCustomStatePath: Boolean = false,
    val platformContextIndex: Int = 0,
    val availablePlatforms: List<PlatformContext> = emptyList(),
    val gpuDriver: String = com.nendo.argosy.data.emulator.GpuDriverToken.SYSTEM,
    val graphics: BuiltinGraphicsState = BuiltinGraphicsState()
) {
    val canEnableBlackFrameInsertion: Boolean get() = displayRefreshRate >= 120f
    val isGlobalContext: Boolean get() = platformContextIndex == 0
    val currentPlatformContext: PlatformContext? get() =
        if (platformContextIndex > 0 && platformContextIndex <= availablePlatforms.size)
            availablePlatforms[platformContextIndex - 1]
        else null
    val shaderDisplayValue: String get() = shader
}

data class ShaderStackState(
    val entries: List<ShaderStackEntry> = emptyList(),
    val selectedIndex: Int = 0,
    val paramFocusIndex: Int = 0,
    val selectedShaderParams: List<ShaderParamDef> = emptyList(),
    val showShaderPicker: Boolean = false,
    val shaderPickerFocusIndex: Int = 0,
    val shaderPickerCategory: String? = null,
    val shaderPickerCategoryFocusIndex: Int = 0,
    val downloadingShaderId: String? = null,
    val failedShaderId: String? = null,
    val remotePresets: List<com.nendo.argosy.libretro.shader.ShaderRegistry.ShaderEntry> = emptyList(),
    val shaderSources: List<com.nendo.argosy.libretro.shader.ShaderSource> = emptyList(),
    val sourceStatuses: Map<String, ShaderRemoteStatus> = emptyMap(),
    val sourceEntry: ShaderSourceEntryState? = null,
    val sourceRemoval: ShaderSourceRemovalState? = null,
    val showImportBrowser: Boolean = false,
    val importing: Boolean = false,
    val importError: ShaderImportError? = null,
    val pickerRevision: Int = 0,
    val preInstallsSynced: Boolean = false,
    val addTabFocused: Boolean = false,
    val inValues: Boolean = false,
    val optionsFocusIndex: Int? = null
) {
    val isEmpty: Boolean get() = entries.isEmpty()
    val selectedEntry: ShaderStackEntry? get() = entries.getOrNull(selectedIndex)
    val maxParamFocusIndex: Int get() = (selectedShaderParams.size - 1).coerceAtLeast(0)
}

enum class ShaderRemoteStatus { IDLE, LOADING, READY, FAILED }

data class ShaderParamDef(
    val name: String,
    val description: String,
    val initial: Float,
    val min: Float,
    val max: Float,
    val step: Float
)

data class ShaderStackEntry(
    val shaderId: String,
    val displayName: String,
    val params: Map<String, String> = emptyMap()
)

data class ControllerPortChoiceUi(
    val port: Int,
    val deviceIds: List<Int>,
    val deviceNames: List<String>,
    val selectedIndex: Int,
    val autoIndex: Int
)

data class BuiltinControlsState(
    val controllerPorts: List<ControllerPortChoiceUi> = emptyList(),
    val rumbleEnabled: Boolean = true,
    val motionEnabled: Boolean = true,
    val gyroAimInvertX: Boolean = false,
    val gyroAimInvertY: Boolean = false,
    val gyroAimSensitivity: Int = com.nendo.argosy.data.preferences.GyroAimSensitivity.DEFAULT,
    val limitHotkeysToPlayer1: Boolean = true,
    val confirmReturnHome: Boolean = true,
    val speedrunStartOnReset: Boolean = true,
    val speedrunPanelSide: String = "Right",
    val speedrunPanelWidthPercent: Int = 30,
    val fastForwardMode: com.nendo.argosy.data.local.entity.FastForwardMode = com.nendo.argosy.data.local.entity.FastForwardMode.HOLD,
    val selectAsBack: com.nendo.argosy.data.local.entity.SelectAsBackMode = com.nendo.argosy.data.local.entity.SelectAsBackMode.AUTO,
    val fastForwardPreservePitch: Boolean = false,
    val analogAsDpad: Boolean = false,
    val dpadAsAnalog: Boolean = false,
    val showControllerOrderModal: Boolean = false,
    val showInputMappingModal: Boolean = false,
    val showHotkeysModal: Boolean = false,
    val controllerOrderCount: Int = 0,
    val showStickMappings: Boolean = false,
    val showDpadAsAnalog: Boolean = false,
    val showRumble: Boolean = true,
    val showMotion: Boolean = true,
    val showResetAll: Boolean = false,
    val touchEnabled: Boolean = true,
    val touchOpacityLandscape: Float = 0.45f,
    val touchOpacityPortrait: Float = 1.0f,
    val touchSizeScale: Float = 1.0f,
    val touchHaptic: Boolean = true,
    val touchFadeOnIdle: Boolean = false,
    val touchSwapHanded: Boolean = false,
    val touchLockOrientation: Boolean = false,
    val touchMirror180: Boolean = false,
    val touchColouredFaceButtons: Boolean = false,
    val touchGenesis6Button: Boolean = false,
    val showTouchLayoutEditorModal: Boolean = false
)

enum class CoreChipStatus {
    OFFLINE_NOT_DOWNLOADED,
    ONLINE_NOT_DOWNLOADED,
    DOWNLOADED,
    ACTIVE
}

data class CoreUpdateBuilds(
    val installedVersion: String,
    val latestVersion: String
)

data class CoreChipState(
    val coreId: String,
    val displayName: String,
    val isInstalled: Boolean,
    val isActive: Boolean,
    val netplaySupported: Boolean = false,
    val pendingUpdate: CoreUpdateBuilds? = null
) {
    val updateAvailable: Boolean get() = pendingUpdate != null
}

data class CoreBulkUpdateProgress(
    val coreName: String? = null,
    val position: Int = 0,
    val total: Int = 0
)

data class PlatformCoreRow(
    val platformId: Long,
    val platformSlug: String,
    val platformName: String,
    val cores: List<CoreChipState>
) {
    val activeCoreIndex: Int get() = cores.indexOfFirst { it.isActive }.coerceAtLeast(0)
}

data class CoreManagementState(
    val platforms: List<PlatformCoreRow> = emptyList(),
    val focusedRowIndex: Int = 0,
    val focusedCoreIndex: Int = 0,
    val isOnline: Boolean = false,
    val isDownloading: Boolean = false,
    val downloadingCoreId: String? = null,
    val pendingUpdateCount: Int = 0,
    val bulkUpdate: CoreBulkUpdateProgress? = null,
    val bulkUpdateFailedCount: Int = 0
) {
    val showUpdateAll: Boolean get() = pendingUpdateCount > 0 || bulkUpdate != null
}

data class CoreOptionsCoreContext(
    val coreId: String,
    val displayName: String,
    val isInstalled: Boolean
)

data class CoreOptionViewItem(
    val key: String,
    val displayName: String,
    val description: String?,
    val values: List<String>,
    val currentValue: String,
    val isOverridden: Boolean,
    val valueLabels: Map<String, String> = emptyMap(),
    val isHeldByDualScreen: Boolean = false
) {
    val displayValue: String get() = valueLabels[currentValue] ?: currentValue
    fun displayValueFor(value: String): String = valueLabels[value] ?: value
}

data class CoreOptionsState(
    val platformContextIndex: Int = 0,
    val availablePlatforms: List<PlatformContext> = emptyList(),
    val coresForCurrentPlatform: List<CoreOptionsCoreContext> = emptyList(),
    val selectedCoreIndex: Int = 0,
    val options: List<CoreOptionViewItem> = emptyList(),
    val overrides: Map<String, String> = emptyMap(),
    val isDownloading: Boolean = false,
    val downloadingCoreId: String? = null,
    val pendingDeleteCoreId: String? = null
) {
    val currentPlatformContext: PlatformContext? get() =
        if (platformContextIndex in availablePlatforms.indices)
            availablePlatforms[platformContextIndex]
        else null
    val selectedCore: CoreOptionsCoreContext? get() =
        coresForCurrentPlatform.getOrNull(selectedCoreIndex)
}

/**
 * [chosenPath] holds what the user picked when it differed from the root their platform
 * actually scans from, so the modal can say the path was moved rather than silently
 * showing something else than what was selected.
 */
data class SavePathModalInfo(
    val emulatorId: String,
    val emulatorName: String,
    val platformName: String,
    val savePath: String?,
    val isUserOverride: Boolean,
    val platformSlug: String? = null,
    val platformId: Long? = null,
    val emulatorPackage: String? = null,
    val savesBesideRom: Boolean = false,
    val besideRomSupported: Boolean = false,
    val chosenPath: String? = null,
    val pathPresent: Boolean = true,
    /**
     * Argosy settled on [savePath] itself at a session start rather than the user choosing it.
     * [isFallbackDefault] narrows that to the case where the folder the registry prefers could
     * not be read, which is the one worth telling the user about and offering a Reset for.
     */
    val isEvaluatedDefault: Boolean = false,
    val isFallbackDefault: Boolean = false,
    val isPreferredReadable: Boolean = true,
    /**
     * Why the chosen folder does not look like this platform's save location, when it does not.
     * Advisory: the path is still used, because a legitimate layout can sit outside the shapes
     * Argosy knows about.
     */
    val shapeWarning: SavePathProblem? = null,
    /**
     * What gets appended below [savePath] once a game is known, for platforms whose saves sit in a
     * per-game directory. Shown so the folder on screen matches what a file browser reveals.
     */
    val unresolvedShape: String? = null
) {
    val canReset: Boolean get() = isUserOverride || isEvaluatedDefault
}

data class MemcardPickerInfo(
    val emulatorId: String,
    val emulatorName: String,
    val platformName: String,
    val cards: List<com.nendo.argosy.data.sync.platform.MemcardInfo>,
    val selectedCardPath: String?
)

data class PlatformStorageConfig(
    val platformId: Long,
    val platformName: String,
    val platformSlug: String,
    val gameCount: Int,
    val downloadedCount: Int = 0,
    val syncEnabled: Boolean,
    val combineContent: Boolean = false,
    val decompressNsw: Boolean = true,
    val downloadFormat: String? = null,
    val skipFullSync: Boolean = false,
    val customRomPath: String?,
    val effectivePath: String,
    val isExpanded: Boolean = false,
    val emulatorId: String? = null,
    val emulatorName: String? = null,
    val effectiveSavePath: String? = null,
    val customSavePath: String? = null,
    val isUserSavePathOverride: Boolean = false,
    val isEvaluatedSavePath: Boolean = false,
    val isFallbackSavePath: Boolean = false,
    val effectiveStatePath: String? = null,
    val customStatePath: String? = null,
    val isUserStatePathOverride: Boolean = false,
    val supportsStatePath: Boolean = false,
    val folderMemcardCount: Int = -1,
    val onlyMemcardPath: String? = null,
    val selectedMemcardPath: String? = null
) {
    val canResetSavePath: Boolean get() = isUserSavePathOverride || isEvaluatedSavePath

    val memcardResettable: Boolean get() = selectedMemcardPath != null && !isUserSavePathOverride
}

data class StorageState(
    val romStoragePath: String = "",
    val downloadedGamesSize: Long = 0,
    val downloadedGamesCount: Int = 0,
    val localOnlyGamesCount: Int = 0,
    val maxConcurrentDownloads: Int = 1,
    val allowRemoteInstalls: Boolean = true,
    val autoStartDownloads: Boolean = true,
    val instantDownloadThresholdMb: Int = 50,
    val stageDownloadsInternally: Boolean = true,
    val folderNameFromRom: Boolean = false,
    val platformFoldersFromServer: Boolean = false,
    val showFolderNameSwitchConfirm: FolderNameSwitchInfo? = null,
    val availableSpace: Long = 0,
    val hasAllFilesAccess: Boolean = false,
    val platformConfigs: List<PlatformStorageConfig> = emptyList(),
    val showPurgePlatformConfirm: Long? = null,
    val purgeOfferedAfterDisable: Boolean = false,
    val purgePlatformPendingUploads: Int = 0,
    val showMigratePlatformConfirm: PlatformMigrationInfo? = null,
    val platformSettingsModalId: Long? = null,
    val platformSettingsFocusIndex: Int = 0,
    val platformSettingsButtonIndex: Int = 0,
    val platformsExpanded: Boolean = false,
    val screenDimmerEnabled: Boolean = true,
    val screenDimmerTimeoutMinutes: Int = 2,
    val screenDimmerLevel: Int = 30,
    val isValidatingCache: Boolean = false,
    val isValidatingDownloads: Boolean = false,
    val showPurgeAllConfirm: Boolean = false,
    val purgeAllPendingUploads: Int = 0,
    val purgeAllLocalHistory: Int = 0,
    val isPurgingAll: Boolean = false,
    val showHardResetModal: Boolean = false,
    val hardResetPendingUploads: Int = 0,
    val hardResetLocalHistory: Int = 0,
    val hardResetPreview: HardResetPreview = HardResetPreview(),
    val isHardResetting: Boolean = false,
    val weeklyIntegrityCheckEnabled: Boolean = true,
    val busyPlatformIds: Set<Long> = emptySet(),
    val isLibrarySyncing: Boolean = false,
    val peanutsBuildPath: String? = null
)

enum class StorageGamesSortMode { PLATFORM, SIZE }

data class StorageAttributionState(
    val snapshot: com.nendo.argosy.data.storage.StorageSnapshot? = null,
    val volumes: List<com.nendo.argosy.data.storage.StorageVolumeInfo> = emptyList(),
    val isRefreshing: Boolean = false,
    val gamesSortMode: StorageGamesSortMode = StorageGamesSortMode.PLATFORM,
    val steamTileLatched: Boolean = false,
    val mediaTileLatched: Boolean = false
)

data class GameStorageCategoryDeleteConfirm(
    val gameId: Long,
    val bucket: com.nendo.argosy.domain.usecase.storage.GameStorageBucket,
    val fileCount: Int,
    val totalBytes: Long
)

data class StoragePlatformGamesState(
    val selectedPlatformId: Long = -1L,
    val platformName: String = "",
    val localOnly: Boolean = false,
    val isLoading: Boolean = false,
    val games: List<com.nendo.argosy.domain.usecase.storage.GameStorageBreakdown> = emptyList(),
    val coverPaths: Map<Long, String?> = emptyMap(),
    val highlightedCategoryIndex: Int = 0,
    val deleteConfirm: com.nendo.argosy.ui.common.GameConfirm.DeleteDownload? = null,
    val removeOriginalConfirm: com.nendo.argosy.ui.common.GameConfirm.RemoveOriginal? = null,
    val categoryDeleteConfirm: GameStorageCategoryDeleteConfirm? = null,
    val locationFilter: StorageLocationFilter = StorageLocationFilter.ALL,
    val sort: StorageGameSort = StorageGameSort.SIZE,
    val focusZone: StoragePlatformFocusZone = StoragePlatformFocusZone.LIST
) {
    val showsLocationTabs: Boolean
        get() = localOnly || StorageLocationFilter.entries.count { filter ->
            filter != StorageLocationFilter.ALL && games.any(filter::matches)
        } > 1

    val visibleGames: List<com.nendo.argosy.domain.usecase.storage.GameStorageBreakdown>
        get() = sort.order(if (showsLocationTabs) games.filter(locationFilter::matches) else games)
}

/**
 * Where focus sits on the platform games screen. LIST is the game list, which the settings focus
 * index walks; DETAIL is the focused game's content groups, stepped by
 * `highlightedCategoryIndex`, whose last stop is Delete Game.
 */
enum class StoragePlatformFocusZone { SORT, TABS, LIST, DETAIL }

enum class StorageGameSort {
    SIZE,
    TITLE,
    LEAST_RECENTLY_PLAYED;

    fun next(): StorageGameSort = entries[(ordinal + 1).mod(entries.size)]

    fun order(
        games: List<com.nendo.argosy.domain.usecase.storage.GameStorageBreakdown>
    ): List<com.nendo.argosy.domain.usecase.storage.GameStorageBreakdown> = when (this) {
        SIZE -> games.sortedByDescending { it.totalBytes }
        TITLE -> games
        LEAST_RECENTLY_PLAYED -> games.sortedWith(
            compareBy<com.nendo.argosy.domain.usecase.storage.GameStorageBreakdown, java.time.Instant?>(
                nullsFirst()
            ) { it.lastPlayed }.thenByDescending { it.totalBytes }
        )
    }
}

enum class StorageLocationFilter(private val location: GameStorageLocation?) {
    ALL(null),
    INTERNAL(GameStorageLocation.INTERNAL),
    REMOVABLE(GameStorageLocation.REMOVABLE),
    UNKNOWN(GameStorageLocation.UNKNOWN);

    fun matches(game: com.nendo.argosy.domain.usecase.storage.GameStorageBreakdown): Boolean {
        val target = location ?: return true
        val held = game.files.map { it.location }.toSet().ifEmpty { setOf(GameStorageLocation.UNKNOWN) }
        return target in held
    }
}

enum class CachesClearTarget {
    IMAGE_CACHE,
    ROM_EXTRACTION,
    ROM_STAGING,
    SFX_CACHE,
    EMULATOR_APKS,
    MISC_DOWNLOADS,
    SHADERS_CATALOG,
    FRAMES
}

data class StorageCachesState(
    val pendingClear: CachesClearTarget? = null,
    val busyClears: Set<CachesClearTarget> = emptySet(),
    val twoColumns: Boolean = false
)

enum class PlayTimeGamesSortMode { HOURS, SESSIONS, RECENT }

/**
 * The axes a d-pad can scrub along in the Play Time overview. Each keeps its own index so moving
 * focus between figures does not lose a reading; WEEKDAY and HOUR are the two axes of the waveform.
 */
enum class PlayTimeScrub { CALENDAR, WEEKDAY, HOUR }

enum class PlayTimeFigure { CALENDAR, WAVEFORM }

/**
 * The figures of the Play Time screen, in strip order. One shows at a time.
 */
enum class PlayTimeTab { CALENDAR, HOURS, PLATFORMS, DEVICES, GAMES }

/**
 * Which drill-in list the shared Play Time list section is rendering; the section enum
 * decides it, the list items are shaped the same way for all three.
 */
enum class PlayTimeListKind { PLATFORMS, DEVICES, GAMES }

/**
 * One row of a Play Time list. [name] is blank when a pulled session's rom could not be
 * named, and the row shows its placeholder label instead. A device row that names no real
 * device carries [nameRes], which the row shows in place of [name].
 */
data class PlayTimeEntryUi(
    val key: String,
    val name: String,
    @StringRes val nameRes: Int? = null,
    val platformName: String = "",
    val platformSlug: String = "",
    val coverPath: String? = null,
    val activeMs: Long,
    val sessionCount: Int,
    val lastPlayed: java.time.Instant,
    val isThisDevice: Boolean = false,
    val platformKey: String = platformSlug
)

data class PlayTimeSessionUi(
    val id: Long,
    val gameId: Long,
    val gameTitle: String,
    val platformSlug: String,
    val platformName: String,
    val startTime: java.time.Instant,
    val activeMs: Long,
    val deviceName: String,
    val isThisDevice: Boolean,
    val platformKey: String = platformSlug
)

/**
 * The readings the overview sentence is written from. [hour] is 0 to 23 in the device zone.
 */
data class PlayTimeSummaryUi(
    val totalActiveMs: Long,
    val platformCount: Int,
    val platformName: String,
    val weekday: java.time.DayOfWeek,
    val hour: Int,
    val deviceName: String,
    @StringRes val deviceNameRes: Int? = null,
    val isThisDevice: Boolean
)

data class PlayTimeState(
    val isLoading: Boolean = false,
    val hasLoaded: Boolean = false,
    val scrubs: Map<PlayTimeScrub, Int> = emptyMap(),
    val engagedFigure: PlayTimeFigure? = null,
    val tab: PlayTimeTab = PlayTimeTab.CALENDAR,
    val summary: PlayTimeSummaryUi? = null,
    val days: List<com.nendo.argosy.data.model.PlayDay> = emptyList(),
    val currentStreak: Int = 0,
    val longestStreak: Int = 0,
    val weekHourMs: List<List<Long>> = emptyList(),
    val sessions: List<PlayTimeSessionUi> = emptyList(),
    val coverPaths: Map<Long, String> = emptyMap(),
    val platforms: List<PlayTimeEntryUi> = emptyList(),
    val devices: List<PlayTimeEntryUi> = emptyList(),
    val games: List<PlayTimeEntryUi> = emptyList(),
    val gamesSortMode: PlayTimeGamesSortMode = PlayTimeGamesSortMode.HOURS,
    val sessionCount: Int = 0,
    val sessionsOnRomm: Int = 0,
    val sessionsPending: Int = 0,
    val sessionsUnlinked: Int = 0,
    val sessionsFromOtherDevices: Int = 0,
    val lastUploadAt: java.time.Instant? = null,
    val lastPullAt: java.time.Instant? = null,
    val isUploading: Boolean = false,
    val isPulling: Boolean = false,
    val uploadNotice: com.nendo.argosy.ui.common.DisplayText? = null,
    val pullNotice: com.nendo.argosy.ui.common.DisplayText? = null,
    val deleteConfirm: PlayTimeDeleteConfirm? = null,
    val deleteRecordsFocusIndex: Int? = null
) {
    val isEmpty: Boolean get() = hasLoaded && sessionCount == 0
}

data class PlayTimeDeleteConfirm(
    val gameId: Long,
    val gameTitle: String
)

data class FolderNameSwitchInfo(
    val useServerNames: Boolean,
    val gameCount: Int
)

data class PlatformMigrationInfo(
    val platformId: Long,
    val platformName: String,
    val oldPath: String,
    val newPath: String,
    val isResetToGlobal: Boolean
)

data class PlatformLibretroState(
    val platformSettings: Map<Long, PlatformLibretroSettingsEntity> = emptyMap()
)

/**
 * Which stored column an address row writes to: LOCAL is the per-instance `lanBaseUrl`, REMOTE
 * the account's `baseUrl`. With two rows exactly one is LOCAL.
 */
enum class RomMAddressRole { LOCAL, REMOTE }

/**
 * What the address card's subtitle reports about its address. NONE is nothing yet this
 * session; VERIFIED follows a probe that reached the signed-in server; UNVERIFIED follows a
 * save the user kept after the probe failed, or a Verify now that failed.
 */
enum class RomMAddressVerification { NONE, VERIFIED, UNVERIFIED }

/**
 * One stored address. [stored] is the value committed to the row's column and is what the
 * card shows; [text] is the editor draft, equal to [stored] whenever no editor is open.
 * [inUse] marks the address the live session is on.
 */
data class RomMAddressRow(
    val text: String,
    val stored: String,
    val role: RomMAddressRole,
    val inUse: Boolean = false,
    val saving: Boolean = false,
    val verification: RomMAddressVerification = RomMAddressVerification.NONE
)

enum class RomMAddressAction(@StringRes val labelRes: Int) {
    EDIT(R.string.settings_romm_config_menu_edit),
    VERIFY(R.string.settings_romm_config_menu_verify),
    USE_AS_LOCAL(R.string.settings_romm_config_menu_use_as_local),
    USE_AS_REMOTE(R.string.settings_romm_config_menu_use_as_remote),
    REMOVE(R.string.settings_romm_config_menu_remove)
}

/**
 * The entries the action modal offers for [row]. Swapping roles and removing need the
 * second address to exist: a lone address is the account's base URL and cannot leave that
 * column, and Remove only ever clears the local-network column.
 */
fun rommAddressActions(rows: List<RomMAddressRow>, row: Int): List<RomMAddressAction> {
    val target = rows.getOrNull(row) ?: return emptyList()
    val hasBoth = rows.size == 2
    return buildList {
        add(RomMAddressAction.EDIT)
        add(RomMAddressAction.VERIFY)
        if (hasBoth) {
            add(
                when (target.role) {
                    RomMAddressRole.LOCAL -> RomMAddressAction.USE_AS_REMOTE
                    RomMAddressRole.REMOTE -> RomMAddressAction.USE_AS_LOCAL
                }
            )
        }
        if (hasBoth && target.role == RomMAddressRole.LOCAL) add(RomMAddressAction.REMOVE)
    }
}

data class RomMAddressMenu(
    val row: Int,
    val focusIndex: Int = 0
)

data class RomMAddressEditor(
    val row: Int,
    val focus: TextEntryFocus = TextEntryFocus()
)

/**
 * The verification-failed prompt for one address row. [url] is what the user typed, [reason]
 * the probe's own description of the failure.
 */
data class RomMAddressVerifyPrompt(
    val row: Int,
    val url: String,
    val reason: String
)

data class ServerState(
    val connectionStatus: ConnectionStatus = ConnectionStatus.NOT_CONFIGURED,
    val rommUrl: String = "",
    val rommUsername: String = "",
    val rommVersion: String? = null,
    val lastRommSync: java.time.Instant? = null,
    val rommConfiguring: Boolean = false,
    /**
     * True when the config form belongs to a signed-in account, which replaces the single pairing
     * field with the address cards. [rommConfigUrl] then mirrors the first row's text so the
     * pairing rows below keep reading the address the user sees.
     */
    val rommEditingAddresses: Boolean = false,
    val importedCertCount: Int = 0,
    val rommAuthMethod: RomMAuthMethod = RomMAuthMethod.PAIRING_CODE,
    val rommConfigUrl: String = "",
    val rommAddressRows: List<RomMAddressRow> = emptyList(),
    val rommAddressMenu: RomMAddressMenu? = null,
    val rommAddressEditor: RomMAddressEditor? = null,
    val rommAddressVerifyPrompt: RomMAddressVerifyPrompt? = null,
    val rommAddressVerifyFocusIndex: Int = 0,
    val rommConfigPairingCode: String = "",
    val rommConnecting: Boolean = false,
    val rommConfigError: String? = null,
    val rommFocusField: Int? = null,
    val rommDevicePairing: Boolean = false,
    val rommDeviceUserCode: String? = null,
    val rommDeviceVerificationUrl: String? = null,
    val rommSigningOut: Boolean = false,
    val showRommSignOutConfirm: Boolean = false,
    val rommSignOutPendingUploads: Int = 0,
    /**
     * The tally of work a sign-out would throw away, or null when nothing stopped it. Separate
     * from `rommConfigError`, which renders only inside the connection form.
     */
    val rommSignOutBlockedBy: String? = null,
    val syncScreenshotsEnabled: Boolean = false,
    val uploadScreenshotsEnabled: Boolean = true,
    val boxArtCacheEnabled: Boolean = true,
    val screenshotUploadSupported: Boolean = false,
    val musicApiSupported: Boolean = false,
    val deviceInstallSupported: Boolean = false,
    val streamingAvailable: Boolean = false,
    val notOnDeviceAction: com.nendo.argosy.data.preferences.NotOnDeviceAction =
        com.nendo.argosy.data.preferences.NotOnDeviceAction.DOWNLOAD
)

/**
 * One paired RomM account as the accounts list renders it.
 */
data class AccountUi(
    val id: Long,
    val username: String,
    val serverLabel: String,
    val isActive: Boolean
)

/**
 * The per-row action the d-pad has selected. An account row carries more than one verb, and
 * A/Confirm commits whichever is selected rather than adjusting anything.
 */
enum class AccountRowAction { SWITCH, REMOVE }

data class AccountPairingState(
    val active: Boolean = false,
    val connecting: Boolean = false,
    val userCode: String? = null,
    val verificationUrl: String? = null,
    val error: String? = null
)

data class AccountsState(
    val accounts: List<AccountUi> = emptyList(),
    val isLoading: Boolean = true,
    val rowActionIndex: Int = 0,
    val pairing: AccountPairingState = AccountPairingState(),
    val notice: String? = null,
    val exitPromptAccountId: Long? = null,
    val exitPromptIsForAdd: Boolean = false,
    val switchInProgress: Boolean = false,
    val switchProgressLabel: String? = null,
    val switchBlocker: String? = null,
    val switchFailure: String? = null,
    val isResumingSwitch: Boolean = false,
    val removalAccountId: Long? = null,
    val removalPendingSummary: String? = null,
    val removalHasPendingWork: Boolean = false,
    val removalIsLastAccount: Boolean = false,
    val isRemoving: Boolean = false,
    val needsSyncSaveTitles: List<String> = emptyList(),
    val needsSyncStateTitles: List<String> = emptyList()
) {
    val activeAccount: AccountUi? get() = accounts.firstOrNull { it.isActive }
    val removalAccount: AccountUi? get() = accounts.firstOrNull { it.id == removalAccountId }
    val exitPromptAccount: AccountUi? get() = accounts.firstOrNull { it.id == exitPromptAccountId }

    fun actionsFor(account: AccountUi): List<AccountRowAction> = buildList {
        if (!account.isActive) add(AccountRowAction.SWITCH)
        add(AccountRowAction.REMOVE)
    }

    /**
     * Removing the live account while another is paired would leave the device signed out with
     * accounts still on it, so the switch has to happen first. The last account is removable:
     * that case is the sign-out, and the teardown runs with no incoming account.
     */
    /**
     * Only a signed-out account can be removed, which also means the last one never can: it is
     * necessarily active, and forgetting it would clear the credential mirror without promoting a
     * survivor. Signing out is the way to leave a single account.
     */
    fun canRemove(account: AccountUi): Boolean = !account.isActive && accounts.size > 1

    fun selectedActionFor(account: AccountUi): AccountRowAction? {
        val actions = actionsFor(account)
        if (actions.isEmpty()) return null
        return actions[rowActionIndex.mod(actions.size)]
    }
}

data class PlatformFilterItem(
    val id: Long,
    val name: String,
    val slug: String,
    val romCount: Int,
    val syncEnabled: Boolean
)

data class SyncSettingsState(
    val downloadDefaults: Map<String, Boolean> = emptyMap(),
    val syncFilters: SyncFilterPreferences = SyncFilterPreferences(),
    val showSyncFiltersModal: Boolean = false,
    val syncFiltersModalFocusIndex: Int = 0,
    val showRegionPicker: Boolean = false,
    val regionPickerFocusIndex: Int = 0,
    val regionPriority: List<String> = SyncFilterPreferences.ALL_KNOWN_REGIONS,
    val showRegionPriority: Boolean = false,
    val regionPriorityFocusIndex: Int = 0,
    val regionPriorityReorder: com.nendo.argosy.ui.components.ListReorder<String>? = null,
    val showPlatformFiltersModal: Boolean = false,
    val platformFiltersModalFocusIndex: Int = 0,
    val platformFiltersList: List<PlatformFilterItem> = emptyList(),
    val platformFiltersAllPlatforms: List<PlatformFilterItem> = emptyList(),
    val platformFilterSortMode: PlatformFilterLogic.SortMode = PlatformFilterLogic.SortMode.DEFAULT,
    val platformFilterMode: PlatformFilterLogic.FilterMode = PlatformFilterLogic.FilterMode.ALL,
    val platformFilterSearchQuery: String = "",
    val platformFiltersHeaderFocused: Boolean = false,
    val platformFiltersHeaderIndex: Int = 0,
    val platformFiltersSearchActive: Boolean = false,
    val platformFiltersSortMenuOpen: Boolean = false,
    val platformFiltersSortMenuIndex: Int = 0,
    val isLoadingPlatforms: Boolean = false,
    val enabledPlatformCount: Int = 0,
    val totalGames: Int = 0,
    val totalPlatforms: Int = 0,
    val saveSyncEnabled: Boolean = false,
    val secureSaves: Boolean = true,
    val showSecureSavesConfirm: Boolean = false,
    val saveCacheLimit: Int = 10,
    val pendingUploadsCount: Int = 0,
    val hasStoragePermission: Boolean = false,
    val isSyncing: Boolean = false,
    val imageCachePath: String? = null,
    val defaultImageCachePath: String? = null,
    val imageCacheActionIndex: Int = 0,
    val isImageCacheMigrating: Boolean = false,
    val showResetSaveCacheConfirm: Boolean = false,
    val resetSaveCacheLocalHistory: Int = 0,
    val isResettingSaveCache: Boolean = false,
    val showClearStateCacheConfirm: Boolean = false,
    val clearStateCacheLocalHistory: Int = 0,
    val isClearingStateCache: Boolean = false,
    val stateCacheEnabled: Boolean = true,
    val showClearPathCacheConfirm: Boolean = false,
    val isClearingPathCache: Boolean = false,
    val showForceSyncConfirm: Boolean = false,
    val syncConfirmButtonIndex: Int = 1,
    val saveCacheCount: Int = 0,
    val stateCacheCount: Int = 0,
    val pathCacheCount: Int = 0
) {
    val regionPriorityHeld: String?
        get() = regionPriorityReorder?.let { regionPriority.getOrNull(it.heldIndex) }
}

data class InstalledSteamLauncher(
    val packageName: String,
    val displayName: String,
    val gameCount: Int = 0,
    val scanMayIncludeUninstalled: Boolean = false
)

data class NotInstalledSteamLauncher(
    val emulatorId: String,
    val displayName: String,
    val hasDirectDownload: Boolean
)

data class SteamSettingsState(
    val gnStoragePath: String? = null,

    val gameNativeSyncDirs: Map<com.nendo.argosy.data.launcher.GameNativeSyncFolder, String> = emptyMap(),
    val gameNativeMissingDirs: Set<com.nendo.argosy.data.launcher.GameNativeSyncFolder> = emptySet(),
    val gameNativeActionIndex: Int = 0,
    val isGameNativeScanning: Boolean = false,
    val showGameNativeFoldersModal: Boolean = false,
    val gameNativeFoldersFocusIndex: Int = 0,
    val gameNativeFoldersActionIndex: Int = 0,

    // Steam connection
    val connectionState: com.nendo.argosy.data.steam.SteamConnectionState =
        com.nendo.argosy.data.steam.SteamConnectionState.DISCONNECTED,
    val username: String? = null,
    val error: String? = null,

    // QR auth
    val qrUrl: String? = null,
    val authPolling: Boolean = false,

    // Library sync
    val syncState: com.nendo.argosy.data.steam.LibrarySyncState =
        com.nendo.argosy.data.steam.LibrarySyncState.Idle,

    // Manual add
    val showAddGameDialog: Boolean = false,
    val addGameAppId: String = "",
    val addGameLauncherPackage: String? = null,
    val addGameError: String? = null,
    val isAddingGame: Boolean = false,

    val hasStoragePermission: Boolean = false,
    val installedLaunchers: List<InstalledSteamLauncher> = emptyList(),
    val notInstalledLaunchers: List<NotInstalledSteamLauncher> = emptyList(),
    val downloadingLauncherId: String? = null,
    val downloadProgress: Float? = null,
    val isSyncing: Boolean = false,
    val syncingLauncher: String? = null,
    val selectedLauncherPackage: String? = null,
    val variantPickerInfo: VariantPickerInfo? = null,
    val variantPickerFocusIndex: Int = 0
) {
    val gnInstalled: Boolean get() = installedLaunchers.any { it.packageName == GameNativeLauncher.packageName }
    val droidDeckInstalled: Boolean get() = installedLaunchers.any { it.packageName == DroidDeckLauncher.packageName }
}

/**
 * Everything the Jellyfin section renders. [quickConnectRequested] is set once the connection
 * layer has a Quick Connect exchange in flight, so the account row can say so; the exchange
 * itself runs there and writes the resulting credentials back through the preferences.
 *
 * [quickConnectCode] is what the user types into a client that is already signed in, so it is
 * the one thing the waiting state has to put on screen. [quickConnectAvailable] stays true while
 * the answer is unknown: Quick Connect is the primary path on a controller, and a server that
 * turns out not to offer it says so by refusing the exchange, which drops the user onto the
 * password form rather than stranding them.
 *
 * [passwordFallbackOffered] is what keeps that escape open afterwards. Quick Connect needs a
 * second device that is already signed in, so a code that simply expires is the normal shape of
 * "this user has no other client" - once any attempt has failed, the password route stays on the
 * screen until the account is signed in.
 */
data class JellyfinState(
    val serverUrl: String = "",
    val secondServerUrl: String = "",
    val configuring: Boolean = false,
    val configUrl: String = "",
    val configSecondUrl: String = "",
    val configChecking: Boolean = false,
    val configFocusField: Int? = null,
    val configError: String? = null,
    val isSignedIn: Boolean = false,
    val userName: String = "",
    val quickConnectRequested: Boolean = false,
    val quickConnectCode: String = "",
    val quickConnectAvailable: Boolean = true,
    val passwordFallbackOffered: Boolean = false,
    val showLoginForm: Boolean = false,
    val loginUsername: String = "",
    val loginPassword: String = "",
    val loginFocusField: Int? = null,
    val isSigningIn: Boolean = false,
    val signInError: String? = null,
    val showSignOutConfirm: Boolean = false,
    val downloadQuality: MediaDownloadQuality = MediaDownloadQuality.ORIGINAL,
    val streamingQuality: MediaStreamingQuality = MediaStreamingQuality.AUTO,
    val audioLanguage: MediaAudioLanguage = MediaAudioLanguage.ENGLISH,
    val subtitleMode: MediaSubtitleMode = MediaSubtitleMode.PREFERRED,
    val subtitleLanguage: MediaSubtitleLanguage = MediaSubtitleLanguage.ENGLISH,
    val burnInImageSubtitles: Boolean = false,
    val confirmPlayerExit: Boolean = false,
    val sharePresence: Boolean = true,
    val mediaDirPath: String? = null,
    val pendingMediaRelocation: MediaRelocationPrompt? = null,
    val isSyncingLibrary: Boolean = false,
    val lastLibrarySync: java.time.Instant? = null,
    val librarySyncError: String? = null
) {
    val hasServer: Boolean get() = serverUrl.isNotBlank()
    val hasQuickConnectCode: Boolean get() = quickConnectRequested && quickConnectCode.isNotBlank()
}

enum class NavidromeConnectionStatus { UNKNOWN, CHECKING, CONNECTED, FAILED }

data class NavidromeState(
    val serverUrl: String = "",
    val configuring: Boolean = false,
    val configUrl: String = "",
    val configFocusField: Int? = null,
    val configError: String? = null,
    val isSignedIn: Boolean = false,
    val userName: String = "",
    val serverVersion: String? = null,
    val showLoginForm: Boolean = false,
    val loginUsername: String = "",
    val loginPassword: String = "",
    val loginFocusField: Int? = null,
    val isSigningIn: Boolean = false,
    val signInError: String? = null,
    val showSignOutConfirm: Boolean = false,
    val connectionStatus: NavidromeConnectionStatus = NavidromeConnectionStatus.UNKNOWN,
    val connectionError: String? = null
) {
    val hasServer: Boolean get() = serverUrl.isNotBlank()

    override fun toString(): String =
        "NavidromeState(serverUrl=$serverUrl, isSignedIn=$isSignedIn, userName=$userName, " +
            "connectionStatus=$connectionStatus)"
}

data class UpdateCheckState(
    val isChecking: Boolean = false,
    val hasChecked: Boolean = false,
    val latest: com.nendo.argosy.data.model.AppUpdateRelease? = null,
    val isSkipped: Boolean = false,
    val isStored: Boolean = false,
    val error: String? = null,
    val isDownloading: Boolean = false,
    val downloadProgress: Int = 0,
    val awaitingRestart: Boolean = false,
    val isInstalling: Boolean = false
) {
    val updateAvailable: Boolean get() = latest != null
}

enum class AboutUpdateAction { PRIMARY, REDOWNLOAD, CHANGELOG }

data class ChangelogRelease(
    val tag: String,
    val name: String,
    val body: String?,
    val prerelease: Boolean,
    val publishedAt: String?
)

data class ChangelogState(
    val visible: Boolean = false,
    val releases: List<ChangelogRelease> = emptyList(),
    val page: Int = 0,
    val canLoadMore: Boolean = false,
    val isLoading: Boolean = false
)

data class PermissionsState(
    val snapshot: PermissionSnapshot = PermissionSnapshot(),
    val privilegedRoute: PrivilegedRoute? = null,
    val privilegedReach: PrivilegedReach = PrivilegedReach.NONE,
    val saveSyncWarning: ArgosyPermission? = null
) {
    private val counted: List<ArgosyPermission>
        get() = ArgosyPermission.entries.filter {
            it in snapshot.relevant && snapshot.of(it) != PermissionAvailability.UNAVAILABLE
        }
    val grantedCount: Int get() = counted.count { snapshot.isGranted(it) }
    val totalCount: Int get() = counted.size
    val allGranted: Boolean get() = grantedCount == totalCount
}

enum class RAWebApiKeyAction { PASTE, CLEAR, CANCEL, SAVE }

enum class RAWebApiKeyStatus { IDLE, VALIDATING, REJECTED, UNREACHABLE, CLIPBOARD_EMPTY }

enum class IgdbCredentialField { CLIENT_ID, SECRET }

enum class IgdbEditorAction { PASTE, CLEAR, CANCEL, SAVE }

enum class IgdbConnectionStatus { NOT_SET_UP, CHECKING, CONNECTED, INVALID, UNREACHABLE }

/**
 * The open IGDB credential editor for one [field]. [buttonIndex] points into [actions] while [row]
 * is the button row.
 */
data class IgdbCredentialEditor(
    val field: IgdbCredentialField,
    val actions: List<IgdbEditorAction>,
    val draft: String = "",
    val row: TextEntryRow = TextEntryRow.FIELD,
    val buttonIndex: Int = actions.indexOf(IgdbEditorAction.SAVE).coerceAtLeast(0),
    val clipboardEmpty: Boolean = false,
    val keyboardRequest: Int = 0
) {
    val focusedAction: IgdbEditorAction?
        get() = if (row == TextEntryRow.BUTTONS) actions.getOrNull(buttonIndex) else null

    companion object {
        fun actionsFor(hasStoredValue: Boolean): List<IgdbEditorAction> = buildList {
            add(IgdbEditorAction.PASTE)
            if (hasStoredValue) add(IgdbEditorAction.CLEAR)
            add(IgdbEditorAction.CANCEL)
            add(IgdbEditorAction.SAVE)
        }
    }
}

enum class RescanNotice { NONE, NO_FOLDER, FOLDER_UNREACHABLE, ALL_MISSING }

data class MetadataProvidersState(
    val igdbClientId: String = "",
    val hasIgdbSecret: Boolean = false,
    val igdbSecretSuffix: String? = null,
    val igdbStatus: IgdbConnectionStatus = IgdbConnectionStatus.NOT_SET_UP,
    val hasheousEnabled: Boolean = true,
    val libretroThumbnailsEnabled: Boolean = true,
    val refreshRunning: Boolean = false,
    val refreshEvaluated: Int = 0,
    val refreshTotal: Int = 0,
    val rescanRunning: Boolean = false,
    val romFolderSet: Boolean = false,
    val rescanNotice: RescanNotice = RescanNotice.NONE,
    val showScanChooser: Boolean = false,
    val scanChooserFocus: Int = 0,
    val igdbEditor: IgdbCredentialEditor? = null
) {
    val igdbConfigured: Boolean get() = igdbClientId.isNotBlank() && hasIgdbSecret
    val jobRunning: Boolean get() = refreshRunning || rescanRunning
}

/**
 * The missing games page. [searchingGameId] names the one game being searched for, or is null
 * while [searching] covers every game. [choices] queues the games whose file matched several
 * places; the first is on screen.
 */
data class MissingRomsState(
    val games: List<MissingLocalGame> = emptyList(),
    val searching: Boolean = false,
    val searchingGameId: Long? = null,
    val scannedFiles: Int = 0,
    val notFoundIds: Set<Long> = emptySet(),
    val lastFound: Int? = null,
    val lastSearched: Int = 0,
    val actionsFor: Long? = null,
    val actionsFocus: Int = 0,
    val confirmDeleteId: Long? = null,
    val confirmDeleteAll: Boolean = false,
    val choices: List<MissingRomChoice> = emptyList(),
    val choiceFocus: Int = 0
) {
    val actionsGame: MissingLocalGame? get() = actionsFor?.let { id -> games.firstOrNull { it.id == id } }
    val confirmDeleteGame: MissingLocalGame? get() = confirmDeleteId?.let { id -> games.firstOrNull { it.id == id } }
}

data class MissingRomChoice(val gameId: Long, val title: String, val paths: List<String>)

enum class MissingRomAction { FIND, DELETE }

/**
 * The open web API key editor. [buttonIndex] points into [actions] while [row] is the button row.
 */
data class RAWebApiKeyEditor(
    val draft: String = "",
    val actions: List<RAWebApiKeyAction>,
    val row: TextEntryRow = TextEntryRow.FIELD,
    val buttonIndex: Int = actions.indexOf(RAWebApiKeyAction.SAVE).coerceAtLeast(0),
    val status: RAWebApiKeyStatus = RAWebApiKeyStatus.IDLE,
    val keyboardRequest: Int = 0
) {
    val focusedAction: RAWebApiKeyAction?
        get() = if (row == TextEntryRow.BUTTONS) actions.getOrNull(buttonIndex) else null

    companion object {
        fun actionsFor(hasStoredKey: Boolean): List<RAWebApiKeyAction> = buildList {
            add(RAWebApiKeyAction.PASTE)
            if (hasStoredKey) add(RAWebApiKeyAction.CLEAR)
            add(RAWebApiKeyAction.CANCEL)
            add(RAWebApiKeyAction.SAVE)
        }
    }
}

data class RASettingsState(
    val isLoggedIn: Boolean = false,
    val username: String? = null,
    val isLoggingIn: Boolean = false,
    val isLoggingOut: Boolean = false,
    val showLoginForm: Boolean = false,
    val loginUsername: String = "",
    val loginPassword: String = "",
    val loginError: String? = null,
    val focusField: Int? = null,
    val pendingAchievementsCount: Int = 0,
    val proxyEnabled: Boolean = false,
    val proxyAddress: String = "",
    val canPushToRetroArch: Boolean = false,
    val defaultToHardcore: String = "ask",
    val hasWebApiKey: Boolean = false,
    val webApiKeySuffix: String? = null,
    val webApiKeyRejected: Boolean = false,
    val webApiKeyEditor: RAWebApiKeyEditor? = null
)

data class BiosFirmwareItem(
    val id: Long,
    val rommId: Long,
    val platformSlug: String,
    val fileName: String,
    val fileSizeBytes: Long,
    val isDownloaded: Boolean,
    val localPath: String? = null,
    val isSkipped: Boolean = false,
    val isFromDevice: Boolean = false
)

data class BiosPlatformGroup(
    val platformSlug: String,
    val platformName: String,
    val totalFiles: Int,
    val downloadedFiles: Int,
    val firmwareItems: List<BiosFirmwareItem>,
    val isExpanded: Boolean = false
) {
    val isComplete: Boolean get() = downloadedFiles == totalFiles
    val statusText: String get() = "$downloadedFiles / $totalFiles"
}

data class DistributeResultItem(
    val emulatorId: String,
    val emulatorName: String,
    val platformResults: List<PlatformDistributeResult>
)

data class PlatformDistributeResult(
    val platformSlug: String,
    val platformName: String,
    val filesCopied: Int,
    @StringRes val failureRes: Int? = null,
    val isNextStep: Boolean = false
)

data class BiosDownloadFailureItem(
    val fileName: String,
    val platformName: String
)

data class GpuDriverInfo(
    val name: String,
    val isInstalling: Boolean = false,
    val installProgress: Float = 0f
)

data class BiosState(
    val platformGroups: List<BiosPlatformGroup> = emptyList(),
    val totalFiles: Int = 0,
    val downloadedFiles: Int = 0,
    val isDownloading: Boolean = false,
    val downloadingFileName: String? = null,
    val downloadProgress: Float = 0f,
    val downloadingFileIndex: Int = 0,
    val downloadingFileCount: Int = 0,
    val downloadedBytes: Long = 0,
    val downloadTotalBytes: Long = 0,
    val isDistributing: Boolean = false,
    val showDistributeResultModal: Boolean = false,
    val distributeResults: List<DistributeResultItem> = emptyList(),
    val showDownloadFailureModal: Boolean = false,
    val downloadFailures: List<BiosDownloadFailureItem> = emptyList(),
    val customBiosPath: String? = null,
    val pruneConfirm: BiosFirmwareItem? = null,
    val isBiosMigrating: Boolean = false,
    val expandedPlatformIndex: Int = -1,
    val platformSubFocusIndex: Int = 0,
    val actionIndex: Int = 0,
    val biosPathActionIndex: Int = 0,
    val showGpuDriverPrompt: Boolean = false,
    val gpuDriverInfo: GpuDriverInfo? = null,
    val gpuDriverPromptFocusIndex: Int = 0,
    val hasGpuDriverInstalled: Boolean = false,
    val deviceGpuName: String? = null,
    val isFindingLocal: Boolean = false,
    val emulatorFolderEditor: EmulatorBiosFolderEditor? = null
) {
    val missingFiles: Int get() = totalFiles - downloadedFiles
    val isComplete: Boolean get() = totalFiles > 0 && downloadedFiles == totalFiles
    val summaryText: DisplayText get() = when {
        totalFiles == 0 -> DisplayText.Res(R.string.settings_main_bios_summary_none)
        isComplete -> DisplayText.Plural(
            R.plurals.settings_main_bios_summary_complete,
            totalFiles,
            listOf(totalFiles)
        )
        else -> DisplayText.Res(
            R.string.settings_main_bios_summary_partial,
            listOf(downloadedFiles, totalFiles)
        )
    }
}

data class DriverGroupUi(
    val name: String,
    val repoPath: String,
    val sort: Int,
    val useTagName: Boolean,
    val releases: List<DriverReleaseUi>,
    val error: String? = null,
    val expanded: Boolean = false
)

data class DriverReleaseUi(
    val title: String,
    val tagName: String,
    val body: String,
    val prerelease: Boolean,
    val isLatestStable: Boolean,
    val artifacts: List<DriverArtifactUi>
)

data class DriverArtifactUi(
    val name: String,
    val downloadUrl: String,
    val size: Long
)

data class DriversState(
    val groups: List<DriverGroupUi> = emptyList(),
    val isLoading: Boolean = false,
    val gpuModel: String? = null,
    val recommendedDriver: String = "Unsupported",
    val activeDownload: DriverDownloadState? = null,
    val downloadedFiles: List<String> = emptyList(),
    val pickerGroupIndex: Int? = null,
    val pickerReleaseFocusIndex: Int = 0
) {
    val summary: DisplayText get() = when {
        isLoading && groups.isEmpty() -> DisplayText.Res(R.string.settings_drivers_summary_checking)
        gpuModel.isNullOrBlank() -> DisplayText.Res(R.string.settings_drivers_summary_gpu_not_detected)
        else -> DisplayText.Res(R.string.settings_drivers_summary_available, listOf(gpuModel.orEmpty()))
    }
}

data class DriverDownloadState(
    val artifactName: String,
    val downloaded: Long,
    val total: Long,
    val isComplete: Boolean = false,
    val error: String? = null
)

enum class SocialAuthStatus {
    NOT_LINKED,
    AWAITING_AUTH,
    CONNECTED,
    CONNECTING,
    ERROR
}

data class SocialState(
    val authStatus: SocialAuthStatus = SocialAuthStatus.NOT_LINKED,
    val qrUrl: String? = null,
    val loginCode: String? = null,
    val username: String? = null,
    val displayName: String? = null,
    val avatarColor: String? = null,
    val avatarDoodle: String? = null,
    val avatarUseDoodle: Boolean = false,
    val errorMessage: String? = null,
    val failure: com.nendo.argosy.data.social.SocialFailure? = null,
    val onlineStatusEnabled: Boolean = true,
    val showNowPlaying: Boolean = true,
    val notifyFriendOnline: Boolean = true,
    val notifyFriendPlaying: Boolean = true,
    val suppressNotificationsInGame: Boolean = false,
    val discordLinked: Boolean = false,
    val discordUsername: String? = null,
    val discordRichPresenceEnabled: Boolean = true,
    val discordPresenceState: DiscordPresenceState = DiscordPresenceState.Disconnected,
    val quayPassEnabled: Boolean = false
)

/**
 * One ancestor of the section currently on screen, holding the focus the user left it on.
 * `focusedIndex` is captured at push time rather than recomputed on pop, so Back returns to
 * the row that was actually used to leave rather than to a row named by the destination.
 */
data class SettingsNavEntry(
    val section: SettingsSection,
    val focusedIndex: Int
)

/**
 * Enters [section] as a child of the section on screen, remembering the row being left.
 */
internal fun SettingsUiState.pushedSection(
    section: SettingsSection,
    entryFocus: Int = 0
): SettingsUiState = copy(
    backStack = backStack + SettingsNavEntry(currentSection, focusedIndex),
    currentSection = section,
    focusedIndex = entryFocus,
    railFocused = false
)

/**
 * Returns to the parent, restoring the focus it was left on. Null when nothing is above the
 * current screen, which is the caller's signal to leave settings entirely.
 */
internal fun SettingsUiState.poppedSection(restoredFocus: Int? = null): SettingsUiState? {
    val parent = backStack.lastOrNull() ?: return null
    return copy(
        backStack = backStack.dropLast(1),
        currentSection = parent.section,
        focusedIndex = restoredFocus ?: parent.focusedIndex
    )
}

internal fun SettingsUiState.touchFocused(index: Int, maxIndex: Int): SettingsUiState =
    copy(
        focusedIndex = if (index in 0..maxIndex) index else focusedIndex,
        isTouchMode = true
    )

data class SettingsUiState(
    val currentSection: SettingsSection = SettingsRailEntry.THEME.section,
    val focusedIndex: Int = 0,
    val railEntry: SettingsRailEntry = SettingsRailEntry.THEME,
    val railFocused: Boolean = true,
    val railMovedAtMs: Long = 0L,
    /**
     * Settings was opened straight onto [currentSection] by a deep link, so Back from it leaves
     * settings. Cleared when the rail cursor moves.
     */
    val openedAtSection: Boolean = false,
    val isTouchMode: Boolean = false,
    /**
     * Ancestors of [currentSection], oldest first, excluding [currentSection] itself. Empty
     * means there is nothing above the current screen and Back leaves settings, which is
     * also the state a deep link starts in.
     */
    val backStack: List<SettingsNavEntry> = emptyList(),
    val enumPickerKey: String? = null,
    val enumPickerToken: Int = 0,
    val rootScriptDialog: RootScriptDialogState? = null,
    val colorFocusIndex: Int = 0,
    val display: DisplayState = DisplayState(),
    val launchTargets: LaunchTargetsState = LaunchTargetsState(),
    val controls: ControlsState = ControlsState(),
    val managedInstallers: ManagedInstallersState = ManagedInstallersState(),
    val customEmulators: CustomEmulatorsState = CustomEmulatorsState(),
    val argosyKeyboard: ArgosyKeyboardSettingsState = ArgosyKeyboardSettingsState(),
    val dsScreenLayout: DsScreenLayoutSettingsState = DsScreenLayoutSettingsState(),
    val performanceProfiles: PerformanceProfilesState = PerformanceProfilesState(),
    val screensaver: com.nendo.argosy.ui.screens.settings.delegates.ScreensaverPageState =
        com.nendo.argosy.ui.screens.settings.delegates.ScreensaverPageState(),
    val sounds: SoundState = SoundState(),
    val ambientAudio: AmbientAudioState = AmbientAudioState(),
    val emulators: EmulatorState = EmulatorState(),
    val overlay: OverlaySettingsState = OverlaySettingsState(),
    val platformDetail: PlatformDetailState = PlatformDetailState(),
    val emulatorOptions: EmulatorOptionsState = EmulatorOptionsState(),
    val builtinVideo: BuiltinVideoState = BuiltinVideoState(),
    val builtinControls: BuiltinControlsState = BuiltinControlsState(),
    val coreManagement: CoreManagementState = CoreManagementState(),
    val coreOptions: CoreOptionsState = CoreOptionsState(),
    val server: ServerState = ServerState(),
    val storage: StorageState = StorageState(),
    val attribution: StorageAttributionState = StorageAttributionState(),
    val storagePlatformGames: StoragePlatformGamesState = StoragePlatformGamesState(),
    val storageCaches: StorageCachesState = StorageCachesState(),
    val playTime: PlayTimeState = PlayTimeState(),
    val platformLibretro: PlatformLibretroState = PlatformLibretroState(),
    val syncSettings: SyncSettingsState = SyncSettingsState(),
    val steam: SteamSettingsState = SteamSettingsState(),
    val jellyfin: JellyfinState = JellyfinState(),
    val navidrome: NavidromeState = NavidromeState(),
    val audiobookshelf: AudiobookshelfState = AudiobookshelfState(),
    val retroAchievements: RASettingsState = RASettingsState(),
    val metadataProviders: MetadataProvidersState = MetadataProvidersState(),
    val missingRoms: MissingRomsState = MissingRomsState(),
    val clientCert: ClientCertState = ClientCertState(),
    val accounts: AccountsState = AccountsState(),
    val bios: BiosState = BiosState(),
    val drivers: DriversState = DriversState(),
    val social: SocialState = SocialState(),
    val milestoneNotices: com.nendo.argosy.data.preferences.MilestoneNoticeMode? = null,
    val permissions: PermissionsState = PermissionsState(),
    val settingsSearch: SettingsSearchState = SettingsSearchState(),
    val launchFolderPicker: Boolean = false,
    val showImportSettingsConfirm: Boolean = false,
    val showMigrationDialog: Boolean = false,
    val pendingStoragePath: String? = null,
    val isMigrating: Boolean = false,
    val showBuiltinPathMigrationDialog: Boolean = false,
    val pendingBuiltinPathMigration: BuiltinPathMigration? = null,
    val appVersion: String = BuildConfig.VERSION_NAME,
    val updateCheck: UpdateCheckState = UpdateCheckState(),
    val changelog: ChangelogState = ChangelogState(),
    val aboutUpdateActionIndex: Int = 0,
    val autoUpdateCheckEnabled: Boolean = true,
    val betaUpdatesEnabled: Boolean = false,
    val debugUpdateChecksEnabled: Boolean = false,
    val appLanguage: AppLanguage = AppLanguage.SYSTEM,
    val fileLoggingEnabled: Boolean = false,
    val fileLoggingPath: String? = null,
    val fileLogLevel: LogLevel = LogLevel.INFO,
    val saveDebugLoggingEnabled: Boolean = false,
    val previewGame: SettingsPreviewGame? = null,
    val previewGames: List<SettingsPreviewGame> = emptyList(),
    val previewGameIndex: Int = 0,
    val gradientConfig: GradientExtractionConfig = GradientExtractionConfig(),
    val gradientExtractionResult: GradientExtractionResult? = null,
    val frameDownloadingId: String? = null,
    val frameInstalledRefresh: Int = 0,
    val pendingCustomFrameRemovalId: String? = null
)

data class SettingsPreviewGame(
    val id: Long,
    val title: String,
    val platformId: Long,
    val platformSlug: String,
    val genre: String?,
    val isFavorite: Boolean,
    val isDownloaded: Boolean,
    val coverPath: String?
)

fun GameListItem.toSettingsPreviewGame(coverPath: String?) = SettingsPreviewGame(
    id = id,
    title = title,
    platformId = platformId,
    platformSlug = platformSlug,
    genre = genre,
    isFavorite = isFavorite,
    isDownloaded = localPath != null,
    coverPath = coverPath
)
