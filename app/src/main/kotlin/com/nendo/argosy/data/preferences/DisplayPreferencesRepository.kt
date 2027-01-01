package com.nendo.argosy.data.preferences

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import com.nendo.argosy.data.cache.GradientPreset
import com.nendo.argosy.domain.model.GripAutoControllers
import com.nendo.argosy.domain.model.ScreenLayouts
import com.nendo.argosy.ui.theme.generated.ComponentDefaults
import com.nendo.argosy.util.AynThor
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

data class DisplayPreferences(
    val showStatusClock: Boolean = true,
    val showStatusBattery: Boolean = true,
    val showStatusNetwork: Boolean = false,
    val compactStatusBar: Boolean = false,
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val primaryColor: Int? = null,
    val surfaceTintBleed: Int = 0,
    val surfaceMaterial: SurfaceMaterial = SurfaceMaterial.AUTO,
    val surfaceMaterialStrength: Int = ComponentDefaults.SurfaceMaterial.strengthDefault,
    val backdropEnabled: Boolean = true,
    val backdropPreset: BackdropPreset = BackdropPreset.COVER_GLOW,
    val backdropCellSize: Int = ComponentDefaults.SurfaceBackdrop.cellSizeDefaultDp,
    val backdropScatter: Int = 200,
    val backdropScaleJitter: Int = 100,
    val backdropStrength: Int = 20,
    val backdropEdgeStyle: BackdropEdgeStyle = BackdropEdgeStyle.NONE,
    val backdropVertexIcons: BackdropVertexIcon = BackdropVertexIcon.NONE,
    val backdropSeed: Long = 0L,
    val backdropMotion: BackdropMotion = BackdropMotion.OFF,
    val backdropMotionSpeed: Int = 75,
    val backdropDriftAngle: Float = 45f,
    val displayFontPath: String? = null,
    val displayFontName: String? = null,
    val bodyFontPath: String? = null,
    val bodyFontName: String? = null,
    val displayFontScale: Int = 100,
    val bodyFontScale: Int = 100,
    val gridDensity: GridDensity = GridDensity.NORMAL,
    val libraryLayout: LibraryLayout = LibraryLayout.GRID,
    val gameSetView: GameSetViewPreferences = GameSetViewPreferences(),
    val libraryBoxArt3d: Boolean = false,
    val libraryShowTitles: Boolean = false,
    val libraryDetailsPane: Boolean = true,
    val libraryDefaultSort: String = "TITLE",
    val libraryDefaultSortDescending: Boolean? = null,
    val sortInstalledFirst: Boolean = false,
    val sortFavoritesFirst: Boolean = false,
    val libraryDefaultSource: String = "ALL",
    val libraryDefaultPlatformId: Long? = null,
    val libraryDefaultRegions: Set<String> = emptySet(),
    val libraryDefaultPlayers: com.nendo.argosy.domain.model.PlayerCountBucket? = null,
    val uiScaleStep: UiScaleStep = UiScaleStep.DEFAULT,
    val largestUiScale: UiScaleStep = UiScaleStep.EXTRA_LARGE,
    val reduceAnimations: Boolean = false,
    val gripReserveMode: GripReserveMode = GripReserveMode.OFF,
    val gripReservePercent: Int = 35,
    val gripAutoControllers: com.nendo.argosy.domain.model.GripAutoControllers =
        com.nendo.argosy.domain.model.GripAutoControllers(),
    val homeArtBlur: Int = ComponentDefaults.Background.homeArtBlur,
    val backgroundSaturation: Int = 100,
    val backgroundOpacity: Int = 100,
    val customBackgroundPath: String? = null,
    val homeBackground: HomeBackground = HomeBackground.GAME_ART,
    val homeLayout: com.nendo.argosy.domain.model.HomeLayoutSettings =
        com.nendo.argosy.domain.model.HomeLayoutSettings(),
    val presentationStyle: com.nendo.argosy.domain.model.PresentationStyle =
        com.nendo.argosy.domain.model.PresentationStyle(),
    val presentationBackgroundBlur: Int = 0,
    val hideSystemNavigationBar: Boolean = true,
    val hideSystemStatusBar: Boolean = true,
    val screenOrientation: ScreenOrientationMode = ScreenOrientationMode.AUTO,
    val filePicker: FilePickerMode? = null,
    val lockScreen: LockScreenSettings = LockScreenSettings(),
    val homeAppAvailable: Boolean = true,
    val iconPack: String? = null,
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
    val defaultView: DefaultView = DefaultView.HOME,
    val videoWallpaperEnabled: Boolean = false,
    val videoWallpaperDelaySeconds: Int = 3,
    val videoWallpaperMuted: Boolean = ComponentDefaults.Background.videoWallpaperMuted,
    val videoWallpaperStyle: VideoWallpaperStyle = VideoWallpaperStyle.FULL_SCREEN,
    val videoWallpaperDim: VideoWallpaperDim = VideoWallpaperDim.MEDIUM,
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
    val screenDimmerEnabled: Boolean = true,
    val screenDimmerTimeoutMinutes: Int = 2,
    val screenDimmerLevel: Int = 50,
    val lidSleepEnabled: Boolean = true,
    val dualScreenEnabled: Boolean = false,
    val displayRoleOverride: DisplayRoleOverride = DisplayRoleOverride.AUTO,
    val gamesDisplayTarget: EmulatorDisplayTarget = EmulatorDisplayTarget.PRESENTATION,
    val appsDisplayTarget: EmulatorDisplayTarget = EmulatorDisplayTarget.DEFAULT,
    val dualScreenInputFocus: DualScreenInputFocus = DualScreenInputFocus.AUTO,
    val screenLayouts: ScreenLayouts = ScreenLayouts(),
    val installedOnlyHome: Boolean = false,
    val recentNewGamesLimit: Int = RecentNewGamesLimit.DEFAULT,
    val newBadgePlacement: NewBadgePlacement = NewBadgePlacement.RIGHT
)

/**
 * How many never-played, newly added games the home Recent row may hold. [ALL] lifts the cap.
 */
object RecentNewGamesLimit {
    const val ALL = -1
    const val DEFAULT = 5
    val STEPS = listOf(0, 3, 5, 10, ALL)

    fun normalize(value: Int): Int = if (value in STEPS) value else DEFAULT

    fun capTo(limit: Int, pool: Int): Int = if (limit == ALL) pool else minOf(limit, pool)
}

@Singleton
class DisplayPreferencesRepository @Inject constructor(
    private val dataStore: DataStore<Preferences>,
    private val screenRoom: ScreenRoomStore = ScreenRoomStore()
) {
    private object Keys {
        val SHOW_STATUS_CLOCK = booleanPreferencesKey("show_status_clock")
        val SHOW_STATUS_BATTERY = booleanPreferencesKey("show_status_battery")
        val SHOW_STATUS_NETWORK = booleanPreferencesKey("show_status_network")
        val COMPACT_STATUS_BAR = booleanPreferencesKey("compact_status_bar")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val PRIMARY_COLOR = intPreferencesKey("primary_color")
        val SURFACE_TINT_BLEED = intPreferencesKey("surface_tint_bleed")
        val SURFACE_MATERIAL = stringPreferencesKey("surface_material")
        val SURFACE_MATERIAL_STRENGTH = intPreferencesKey("surface_material_strength")
        val BACKDROP_ENABLED = booleanPreferencesKey("backdrop_enabled")
        val BACKDROP_PRESET = stringPreferencesKey("backdrop_preset")
        val BACKDROP_CELL_SIZE = intPreferencesKey("backdrop_cell_size")
        val BACKDROP_SCATTER = intPreferencesKey("backdrop_scatter")
        val BACKDROP_SCALE_JITTER = intPreferencesKey("backdrop_scale_jitter")
        val BACKDROP_STRENGTH = intPreferencesKey("backdrop_strength")
        val BACKDROP_EDGE_STYLE = stringPreferencesKey("backdrop_edge_style")
        val BACKDROP_VERTEX_ICONS = stringPreferencesKey("backdrop_vertex_icons")
        val BACKDROP_SEED = longPreferencesKey("backdrop_seed")
        val BACKDROP_MOTION = stringPreferencesKey("backdrop_motion")
        val BACKDROP_MOTION_SPEED = intPreferencesKey("backdrop_motion_speed")
        val BACKDROP_DRIFT_ANGLE = floatPreferencesKey("backdrop_drift_angle")
        val FONT_DISPLAY_PATH = stringPreferencesKey("font_display_path")
        val FONT_DISPLAY_NAME = stringPreferencesKey("font_display_name")
        val FONT_BODY_PATH = stringPreferencesKey("font_body_path")
        val FONT_BODY_NAME = stringPreferencesKey("font_body_name")
        val FONT_DISPLAY_SCALE = intPreferencesKey("font_display_scale")
        val FONT_BODY_SCALE = intPreferencesKey("font_body_scale")
        val UI_DENSITY = stringPreferencesKey("ui_density")
        val LIBRARY_LAYOUT = stringPreferencesKey("library_layout")
        val GAME_SET_LAYOUT = stringPreferencesKey("game_set_layout")
        val GAME_SET_DENSITY = stringPreferencesKey("game_set_density")
        val LIBRARY_BOX_ART_3D = booleanPreferencesKey("library_box_art_3d")
        val LIBRARY_SHOW_TITLES = booleanPreferencesKey("library_show_titles")
        val LIBRARY_DETAILS_PANE = booleanPreferencesKey("library_details_pane")
        val LIBRARY_DEFAULT_SORT = stringPreferencesKey("library_default_sort")
        val LIBRARY_DEFAULT_SORT_DESC = booleanPreferencesKey("library_default_sort_desc")
        val SORT_INSTALLED_FIRST = booleanPreferencesKey("sort_installed_first")
        val SORT_FAVORITES_FIRST = booleanPreferencesKey("sort_favorites_first")
        val LIBRARY_DEFAULT_SOURCE = stringPreferencesKey("library_default_source")
        val LIBRARY_DEFAULT_PLATFORM_LEGACY_NAME = stringPreferencesKey("library_default_platform")
        val LIBRARY_DEFAULT_PLATFORM_ID = longPreferencesKey("library_default_platform_id")
        val LIBRARY_DEFAULT_REGIONS = stringSetPreferencesKey("library_default_regions")
        val LIBRARY_DEFAULT_PLAYERS = stringPreferencesKey("library_default_players")
        val UI_SCALE_STEP = stringPreferencesKey("ui_scale_step")
        val REDUCE_ANIMATIONS = booleanPreferencesKey("reduce_animations")
        val GRIP_RESERVE_ENABLED = booleanPreferencesKey("grip_reserve_enabled")
        val GRIP_RESERVE_PERCENT = intPreferencesKey("grip_reserve_percent")
        val LEGACY_BACKGROUND_BLUR = intPreferencesKey("background_blur")
        val HOME_ART_BLUR = intPreferencesKey("home_art_blur")
        val BACKGROUND_SATURATION = intPreferencesKey("background_saturation")
        val BACKGROUND_OPACITY = intPreferencesKey("background_opacity")
        val USE_GAME_BACKGROUND = booleanPreferencesKey("use_game_background")
        val CUSTOM_BACKGROUND_PATH = stringPreferencesKey("custom_background_path")
        val HOME_BACKGROUND_MODE = stringPreferencesKey("home_background_mode")
        val HOME_LAYOUT_CONFIG = stringPreferencesKey("home_layout_config")
        val PRESENTATION_STYLE = stringPreferencesKey("presentation_style")
        val PRESENTATION_BACKGROUND_BLUR = intPreferencesKey("presentation_background_blur")
        val HIDE_SYSTEM_NAVIGATION_BAR = booleanPreferencesKey("hide_system_navigation_bar")
        val HIDE_SYSTEM_STATUS_BAR = booleanPreferencesKey("hide_system_status_bar")
        val SCREEN_ORIENTATION = stringPreferencesKey("screen_orientation")
        val FILE_PICKER = stringPreferencesKey("file_picker")
        val LOCK_SCREEN_ART = booleanPreferencesKey("lock_screen_art")
        val LOCK_SCREEN_STYLE = stringPreferencesKey("lock_screen_style")
        val LOCK_SCREEN_ART_APPLIED = booleanPreferencesKey("lock_screen_art_applied")
        val LIVE_WALLPAPER_OFFERED = booleanPreferencesKey("live_wallpaper_offered")
        val HOME_APP_AVAILABLE = booleanPreferencesKey("home_app_available")
        val HOME_APP_DEFAULT_APPLIED = booleanPreferencesKey("home_app_default_applied")
        val ICON_PACK = stringPreferencesKey("icon_pack")
        val GRIP_AUTO_CONTROLLERS = stringPreferencesKey("grip_auto_controllers")
        val GRIP_RESERVE_MODE = stringPreferencesKey("grip_reserve_mode")
        val BOX_ART_SHAPE = stringPreferencesKey("box_art_shape")
        val BOX_ART_CORNER_RADIUS = stringPreferencesKey("box_art_corner_radius")
        val BOX_ART_BORDER_THICKNESS = stringPreferencesKey("box_art_border_thickness")
        val BOX_ART_BORDER_STYLE = stringPreferencesKey("box_art_border_style")
        val GLASS_BORDER_TINT = stringPreferencesKey("glass_border_tint")
        val BOX_ART_GLOW_STRENGTH = stringPreferencesKey("box_art_glow_strength")
        val BOX_ART_OUTER_EFFECT = stringPreferencesKey("box_art_outer_effect")
        val BOX_ART_OUTER_EFFECT_THICKNESS = stringPreferencesKey("box_art_outer_effect_thickness")
        val GLOW_COLOR_MODE = stringPreferencesKey("glow_color_mode")
        val BOX_ART_INNER_EFFECT = stringPreferencesKey("box_art_inner_effect")
        val BOX_ART_INNER_EFFECT_THICKNESS = stringPreferencesKey("box_art_inner_effect_thickness")
        val GRADIENT_PRESET = stringPreferencesKey("gradient_preset")
        val GRADIENT_ADVANCED_MODE = booleanPreferencesKey("gradient_advanced_mode")
        val SYSTEM_ICON_POSITION = stringPreferencesKey("system_icon_position")
        val SYSTEM_ICON_PADDING = stringPreferencesKey("system_icon_padding")
        val PLATFORM_INDICATOR_STYLE = stringPreferencesKey("platform_indicator_style")
        val PLATFORM_INDICATOR_CONTENT = stringPreferencesKey("platform_indicator_content")
        val DEFAULT_VIEW = stringPreferencesKey("default_view")
        val VIDEO_WALLPAPER_ENABLED = booleanPreferencesKey("video_wallpaper_enabled")
        val VIDEO_WALLPAPER_DELAY_SECONDS = intPreferencesKey("video_wallpaper_delay_seconds")
        val VIDEO_WALLPAPER_MUTED = booleanPreferencesKey("video_wallpaper_muted")
        val VIDEO_WALLPAPER_STYLE = stringPreferencesKey("video_wallpaper_style")
        val VIDEO_WALLPAPER_DIM = stringPreferencesKey("video_wallpaper_dim")
        val AMBIENT_LED_ENABLED = booleanPreferencesKey("ambient_led_enabled")
        val AMBIENT_LED_BRIGHTNESS = intPreferencesKey("ambient_led_brightness")
        val AMBIENT_LED_AUDIO_BRIGHTNESS = booleanPreferencesKey("ambient_led_audio_brightness")
        val AMBIENT_LED_AUDIO_COLORS = booleanPreferencesKey("ambient_led_audio_colors")
        val AMBIENT_LED_COLOR_MODE = stringPreferencesKey("ambient_led_color_mode")
        val AMBIENT_LED_COVER_ART_ENABLED = booleanPreferencesKey("ambient_led_cover_art_enabled")
        val AMBIENT_LED_CUSTOM_COLOR = booleanPreferencesKey("ambient_led_custom_color")
        val AMBIENT_LED_CUSTOM_COLOR_HUE = intPreferencesKey("ambient_led_custom_color_hue")
        val AMBIENT_LED_TRANSITION_MS = intPreferencesKey("ambient_led_transition_ms")
        val AMBIENT_LED_SCREEN_ENABLED = booleanPreferencesKey("ambient_led_screen_enabled")
        val AMBIENT_LED_ACHIEVEMENT_FLASH = booleanPreferencesKey("ambient_led_achievement_flash")
        val SCREEN_DIMMER_ENABLED = booleanPreferencesKey("screen_dimmer_enabled")
        val SCREEN_DIMMER_TIMEOUT_MINUTES = intPreferencesKey("screen_dimmer_timeout_minutes")
        val SCREEN_DIMMER_LEVEL = intPreferencesKey("screen_dimmer_level")
        val LID_SLEEP_ENABLED = booleanPreferencesKey("lid_sleep_enabled")
        val DUAL_SCREEN_ENABLED = booleanPreferencesKey("dual_screen_enabled")
        val DISPLAY_ROLE_OVERRIDE = stringPreferencesKey("display_role_override")
        val GAMES_DISPLAY_TARGET = stringPreferencesKey("games_display_target")
        val APPS_DISPLAY_TARGET = stringPreferencesKey("apps_display_target")
        val DUAL_SCREEN_INPUT_FOCUS = stringPreferencesKey("dual_screen_input_focus")
        val SCREEN_LAYOUTS = stringPreferencesKey("screen_layouts")
        val SCREEN_LAYOUTS_UNREADABLE = stringPreferencesKey("screen_layouts_unreadable")
        val INSTALLED_ONLY_HOME = booleanPreferencesKey("installed_only_home")
        val RECENT_NEW_GAMES_LIMIT = intPreferencesKey("recent_new_games_limit")
        val NEW_BADGE_PLACEMENT = stringPreferencesKey("new_badge_placement")
    }

    /**
     * [settings] for the screen that draws Home, ahead of the next [preferences] value.
     */
    fun homeLayoutOnScreen(
        settings: com.nendo.argosy.domain.model.HomeLayoutSettings
    ): com.nendo.argosy.domain.model.HomeLayoutSettings = screenRoom.room.value.fit(settings)

    val room: StateFlow<ScreenRoom> get() = screenRoom.room

    fun reportScreenRoom(reporter: Any, room: ScreenRoom) = screenRoom.report(reporter, room)

    fun withdrawScreenRoom(reporter: Any) = screenRoom.withdraw(reporter)

    val preferences: Flow<DisplayPreferences> = combine(dataStore.data, screenRoom.room) { prefs, room ->
        DisplayPreferences(
            showStatusClock = prefs[Keys.SHOW_STATUS_CLOCK] ?: true,
            showStatusBattery = prefs[Keys.SHOW_STATUS_BATTERY] ?: true,
            showStatusNetwork = prefs[Keys.SHOW_STATUS_NETWORK] ?: false,
            compactStatusBar = prefs[Keys.COMPACT_STATUS_BAR] ?: false,
            themeMode = ThemeMode.fromString(prefs[Keys.THEME_MODE]),
            primaryColor = prefs[Keys.PRIMARY_COLOR],
            surfaceTintBleed = prefs[Keys.SURFACE_TINT_BLEED] ?: 0,
            surfaceMaterial = SurfaceMaterial.fromString(prefs[Keys.SURFACE_MATERIAL]),
            surfaceMaterialStrength = clampSurfaceMaterialStrength(
                prefs[Keys.SURFACE_MATERIAL_STRENGTH] ?: ComponentDefaults.SurfaceMaterial.strengthDefault
            ),
            backdropEnabled = backdropEnabledIn(prefs),
            backdropPreset = backdropPresetIn(prefs),
            backdropCellSize = prefs[Keys.BACKDROP_CELL_SIZE] ?: ComponentDefaults.SurfaceBackdrop.cellSizeDefaultDp,
            backdropScatter = prefs[Keys.BACKDROP_SCATTER] ?: 200,
            backdropScaleJitter = prefs[Keys.BACKDROP_SCALE_JITTER] ?: 100,
            backdropStrength = prefs[Keys.BACKDROP_STRENGTH] ?: 20,
            backdropEdgeStyle = BackdropEdgeStyle.fromString(prefs[Keys.BACKDROP_EDGE_STYLE]),
            backdropVertexIcons = BackdropVertexIcon.fromString(prefs[Keys.BACKDROP_VERTEX_ICONS]),
            backdropSeed = prefs[Keys.BACKDROP_SEED] ?: 0L,
            backdropMotion = BackdropMotion.fromString(prefs[Keys.BACKDROP_MOTION]),
            backdropMotionSpeed = prefs[Keys.BACKDROP_MOTION_SPEED] ?: 75,
            backdropDriftAngle = prefs[Keys.BACKDROP_DRIFT_ANGLE] ?: 45f,
            displayFontPath = prefs[Keys.FONT_DISPLAY_PATH],
            displayFontName = prefs[Keys.FONT_DISPLAY_NAME],
            bodyFontPath = prefs[Keys.FONT_BODY_PATH],
            bodyFontName = prefs[Keys.FONT_BODY_NAME],
            displayFontScale = prefs[Keys.FONT_DISPLAY_SCALE] ?: 100,
            bodyFontScale = prefs[Keys.FONT_BODY_SCALE] ?: 100,
            gridDensity = GridDensity.fromString(prefs[Keys.UI_DENSITY]),
            libraryLayout = LibraryLayout.fromString(prefs[Keys.LIBRARY_LAYOUT]),
            gameSetView = GameSetViewPreferences(
                layout = LibraryLayout.fromString(prefs[Keys.GAME_SET_LAYOUT] ?: prefs[Keys.LIBRARY_LAYOUT]),
                density = GridDensity.fromString(prefs[Keys.GAME_SET_DENSITY] ?: prefs[Keys.UI_DENSITY])
            ),
            libraryBoxArt3d = prefs[Keys.LIBRARY_BOX_ART_3D] ?: false,
            libraryShowTitles = prefs[Keys.LIBRARY_SHOW_TITLES] ?: false,
            libraryDetailsPane = prefs[Keys.LIBRARY_DETAILS_PANE] ?: true,
            libraryDefaultSort = prefs[Keys.LIBRARY_DEFAULT_SORT] ?: "TITLE",
            libraryDefaultSortDescending = prefs[Keys.LIBRARY_DEFAULT_SORT_DESC],
            sortInstalledFirst = prefs[Keys.SORT_INSTALLED_FIRST] ?: false,
            sortFavoritesFirst = prefs[Keys.SORT_FAVORITES_FIRST] ?: false,
            libraryDefaultSource = prefs[Keys.LIBRARY_DEFAULT_SOURCE] ?: "ALL",
            libraryDefaultPlatformId = prefs[Keys.LIBRARY_DEFAULT_PLATFORM_ID],
            libraryDefaultRegions = prefs[Keys.LIBRARY_DEFAULT_REGIONS].orEmpty(),
            libraryDefaultPlayers = com.nendo.argosy.domain.model.PlayerCountBucket.fromName(
                prefs[Keys.LIBRARY_DEFAULT_PLAYERS]
            ),
            uiScaleStep = UiScaleStep.fromString(prefs[Keys.UI_SCALE_STEP]),
            largestUiScale = room.largestUiScale,
            reduceAnimations = prefs[Keys.REDUCE_ANIMATIONS] ?: false,
            gripReserveMode = readGripReserveMode(prefs),
            gripReservePercent = (prefs[Keys.GRIP_RESERVE_PERCENT] ?: 35).coerceIn(10, 40),
            gripAutoControllers = readGripAutoControllers(prefs),
            homeArtBlur = prefs[Keys.HOME_ART_BLUR] ?: prefs[Keys.LEGACY_BACKGROUND_BLUR]
                ?: ComponentDefaults.Background.homeArtBlur,
            backgroundSaturation = prefs[Keys.BACKGROUND_SATURATION] ?: 100,
            backgroundOpacity = prefs[Keys.BACKGROUND_OPACITY] ?: 100,
            customBackgroundPath = prefs[Keys.CUSTOM_BACKGROUND_PATH],
            homeBackground = homeBackgroundIn(prefs),
            homeLayout = room.fit(
                com.nendo.argosy.domain.model.HomeLayoutSettings.fromJson(prefs[Keys.HOME_LAYOUT_CONFIG])
            ),
            presentationStyle = com.nendo.argosy.domain.model.PresentationStyle.fromJson(
                prefs[Keys.PRESENTATION_STYLE]
            ),
            presentationBackgroundBlur = prefs[Keys.PRESENTATION_BACKGROUND_BLUR] ?: 0,
            hideSystemNavigationBar = prefs[Keys.HIDE_SYSTEM_NAVIGATION_BAR] ?: true,
            hideSystemStatusBar = prefs[Keys.HIDE_SYSTEM_STATUS_BAR] ?: true,
            screenOrientation = ScreenOrientationMode.fromString(prefs[Keys.SCREEN_ORIENTATION]),
            filePicker = FilePickerMode.fromString(prefs[Keys.FILE_PICKER]),
            lockScreen = LockScreenSettings(
                showsArt = prefs[Keys.LOCK_SCREEN_ART] ?: true,
                style = LockScreenStyle.fromString(prefs[Keys.LOCK_SCREEN_STYLE])
            ),
            homeAppAvailable = prefs[Keys.HOME_APP_AVAILABLE] ?: true,
            iconPack = prefs[Keys.ICON_PACK],
            boxArtShape = BoxArtShape.fromString(prefs[Keys.BOX_ART_SHAPE]),
            boxArtCornerRadius = BoxArtCornerRadius.fromString(prefs[Keys.BOX_ART_CORNER_RADIUS]),
            boxArtBorderThickness = BoxArtBorderThickness.fromString(prefs[Keys.BOX_ART_BORDER_THICKNESS]),
            boxArtBorderStyle = BoxArtBorderStyle.fromString(prefs[Keys.BOX_ART_BORDER_STYLE]),
            glassBorderTint = GlassBorderTint.fromString(prefs[Keys.GLASS_BORDER_TINT]),
            boxArtGlowStrength = BoxArtGlowStrength.fromString(prefs[Keys.BOX_ART_GLOW_STRENGTH]),
            boxArtOuterEffect = BoxArtOuterEffect.fromString(prefs[Keys.BOX_ART_OUTER_EFFECT]),
            boxArtOuterEffectThickness = BoxArtOuterEffectThickness.fromString(prefs[Keys.BOX_ART_OUTER_EFFECT_THICKNESS]),
            glowColorMode = GlowColorMode.fromString(prefs[Keys.GLOW_COLOR_MODE]),
            boxArtInnerEffect = BoxArtInnerEffect.fromString(prefs[Keys.BOX_ART_INNER_EFFECT]),
            boxArtInnerEffectThickness = BoxArtInnerEffectThickness.fromString(prefs[Keys.BOX_ART_INNER_EFFECT_THICKNESS]),
            gradientPreset = GradientPreset.fromString(prefs[Keys.GRADIENT_PRESET]),
            gradientAdvancedMode = prefs[Keys.GRADIENT_ADVANCED_MODE] ?: false,
            systemIconPosition = SystemIconPosition.fromString(prefs[Keys.SYSTEM_ICON_POSITION]),
            systemIconPadding = SystemIconPadding.fromString(prefs[Keys.SYSTEM_ICON_PADDING]),
            platformIndicatorStyle = if (prefs[Keys.SYSTEM_ICON_POSITION] == "OFF" && prefs[Keys.PLATFORM_INDICATOR_STYLE] == null) {
                PlatformIndicatorStyle.OFF
            } else {
                PlatformIndicatorStyle.fromString(prefs[Keys.PLATFORM_INDICATOR_STYLE])
            },
            platformIndicatorContent = PlatformIndicatorContent.fromString(prefs[Keys.PLATFORM_INDICATOR_CONTENT]),
            defaultView = DefaultView.fromString(prefs[Keys.DEFAULT_VIEW]),
            videoWallpaperEnabled = prefs[Keys.VIDEO_WALLPAPER_ENABLED] ?: false,
            videoWallpaperDelaySeconds = prefs[Keys.VIDEO_WALLPAPER_DELAY_SECONDS] ?: 3,
            videoWallpaperMuted = prefs[Keys.VIDEO_WALLPAPER_MUTED] ?: ComponentDefaults.Background.videoWallpaperMuted,
            videoWallpaperStyle = VideoWallpaperStyle.fromString(prefs[Keys.VIDEO_WALLPAPER_STYLE]),
            videoWallpaperDim = VideoWallpaperDim.fromString(prefs[Keys.VIDEO_WALLPAPER_DIM]),
            ambientLedEnabled = prefs[Keys.AMBIENT_LED_ENABLED] ?: false,
            ambientLedBrightness = prefs[Keys.AMBIENT_LED_BRIGHTNESS] ?: 100,
            ambientLedAudioBrightness = prefs[Keys.AMBIENT_LED_AUDIO_BRIGHTNESS] ?: true,
            ambientLedAudioColors = prefs[Keys.AMBIENT_LED_AUDIO_COLORS] ?: false,
            ambientLedColorMode = AmbientLedColorMode.fromString(prefs[Keys.AMBIENT_LED_COLOR_MODE]),
            ambientLedCoverArtEnabled = prefs[Keys.AMBIENT_LED_COVER_ART_ENABLED] ?: true,
            ambientLedCustomColor = prefs[Keys.AMBIENT_LED_CUSTOM_COLOR] ?: false,
            ambientLedCustomColorHue = prefs[Keys.AMBIENT_LED_CUSTOM_COLOR_HUE] ?: 200,
            ambientLedTransitionMs = prefs[Keys.AMBIENT_LED_TRANSITION_MS] ?: 250,
            ambientLedScreenEnabled = prefs[Keys.AMBIENT_LED_SCREEN_ENABLED] ?: false,
            ambientLedAchievementFlash = prefs[Keys.AMBIENT_LED_ACHIEVEMENT_FLASH] ?: true,
            screenDimmerEnabled = prefs[Keys.SCREEN_DIMMER_ENABLED] ?: true,
            screenDimmerTimeoutMinutes = prefs[Keys.SCREEN_DIMMER_TIMEOUT_MINUTES] ?: 2,
            screenDimmerLevel = prefs[Keys.SCREEN_DIMMER_LEVEL] ?: 50,
            lidSleepEnabled = prefs[Keys.LID_SLEEP_ENABLED] ?: true,
            dualScreenEnabled = prefs[Keys.DUAL_SCREEN_ENABLED] ?: AynThor.matches(),
            displayRoleOverride = DisplayRoleOverride.fromString(prefs[Keys.DISPLAY_ROLE_OVERRIDE]),
            gamesDisplayTarget = EmulatorDisplayTarget.gamesDefaultFrom(prefs[Keys.GAMES_DISPLAY_TARGET]),
            appsDisplayTarget = EmulatorDisplayTarget.appsDefaultFrom(prefs[Keys.APPS_DISPLAY_TARGET]),
            dualScreenInputFocus = DualScreenInputFocus.fromString(prefs[Keys.DUAL_SCREEN_INPUT_FOCUS]),
            screenLayouts = ScreenLayouts.fromJson(prefs[Keys.SCREEN_LAYOUTS]),
            installedOnlyHome = prefs[Keys.INSTALLED_ONLY_HOME] ?: false,
            recentNewGamesLimit = RecentNewGamesLimit.normalize(
                prefs[Keys.RECENT_NEW_GAMES_LIMIT] ?: RecentNewGamesLimit.DEFAULT
            ),
            newBadgePlacement = NewBadgePlacement.fromString(prefs[Keys.NEW_BADGE_PLACEMENT])
        )
    }

    val iconPack: Flow<String?> = dataStore.data
        .map { it[Keys.ICON_PACK] }
        .distinctUntilChanged()

    suspend fun setThemeMode(mode: ThemeMode) {
        dataStore.edit { it[Keys.THEME_MODE] = mode.name }
    }

    suspend fun setShowStatusClock(show: Boolean) {
        dataStore.edit { it[Keys.SHOW_STATUS_CLOCK] = show }
    }

    suspend fun setShowStatusBattery(show: Boolean) {
        dataStore.edit { it[Keys.SHOW_STATUS_BATTERY] = show }
    }

    suspend fun setShowStatusNetwork(show: Boolean) {
        dataStore.edit { it[Keys.SHOW_STATUS_NETWORK] = show }
    }

    suspend fun setCompactStatusBar(compact: Boolean) {
        dataStore.edit { it[Keys.COMPACT_STATUS_BAR] = compact }
    }

    /**
     * Stores the player's accent, null for the default one. The 16-bit look then uses it in place of
     * the console's or the cover's.
     */
    suspend fun setPrimaryColor(color: Int?) {
        dataStore.edit { prefs ->
            if (color != null) prefs[Keys.PRIMARY_COLOR] = color else prefs.remove(Keys.PRIMARY_COLOR)
            val layout = prefs[Keys.HOME_LAYOUT_CONFIG]
                ?.let(com.nendo.argosy.domain.model.HomeLayoutSettings::fromJson) ?: return@edit
            prefs[Keys.HOME_LAYOUT_CONFIG] = layout.copy(retro = layout.retro.withOwnAccent()).toJson()
        }
    }

    suspend fun setSurfaceTintBleed(bleed: Int) {
        dataStore.edit { it[Keys.SURFACE_TINT_BLEED] = bleed.coerceIn(0, 100) }
    }

    suspend fun setSurfaceMaterial(material: SurfaceMaterial) {
        dataStore.edit { it[Keys.SURFACE_MATERIAL] = material.name }
    }

    suspend fun setSurfaceMaterialStrength(strength: Int) {
        dataStore.edit { it[Keys.SURFACE_MATERIAL_STRENGTH] = clampSurfaceMaterialStrength(strength) }
    }

    private fun backdropUntouched(prefs: Preferences): Boolean =
        Keys.BACKDROP_ENABLED !in prefs && Keys.BACKDROP_PRESET !in prefs

    private fun backdropEnabledIn(prefs: Preferences): Boolean =
        prefs[Keys.BACKDROP_ENABLED] ?: backdropUntouched(prefs)

    private fun backdropPresetIn(prefs: Preferences): BackdropPreset =
        if (backdropUntouched(prefs)) BackdropPreset.COVER_GLOW else BackdropPreset.fromString(prefs[Keys.BACKDROP_PRESET])

    private fun homeBackgroundIn(prefs: Preferences): HomeBackground =
        HomeBackground.fromStored(prefs[Keys.HOME_BACKGROUND_MODE], prefs[Keys.USE_GAME_BACKGROUND], backdropEnabledIn(prefs))

    suspend fun setBackdropEnabled(enabled: Boolean) {
        dataStore.edit {
            if (Keys.HOME_BACKGROUND_MODE in it) it[Keys.HOME_BACKGROUND_MODE] = homeBackgroundIn(it).storedMode
            it[Keys.BACKDROP_PRESET] = backdropPresetIn(it).name
            it[Keys.BACKDROP_ENABLED] = enabled
        }
    }

    /** Applies a preset as a saved layer config: writes the preset plus its default edge and vertex layers. */
    suspend fun setBackdropPreset(preset: BackdropPreset, edgeStyle: BackdropEdgeStyle, vertexIcons: BackdropVertexIcon) {
        dataStore.edit {
            it[Keys.BACKDROP_ENABLED] = backdropEnabledIn(it)
            it[Keys.BACKDROP_PRESET] = preset.name
            it[Keys.BACKDROP_EDGE_STYLE] = edgeStyle.name
            it[Keys.BACKDROP_VERTEX_ICONS] = vertexIcons.name
        }
    }

    suspend fun setBackdropCellSize(sizeDp: Int) {
        dataStore.edit {
            it[Keys.BACKDROP_CELL_SIZE] = sizeDp.coerceIn(
                ComponentDefaults.SurfaceBackdrop.cellSizeMinDp,
                ComponentDefaults.SurfaceBackdrop.cellSizeMaxDp
            )
        }
    }

    suspend fun setBackdropScatter(scatter: Int) {
        dataStore.edit { it[Keys.BACKDROP_SCATTER] = scatter.coerceIn(0, 200) }
    }

    suspend fun setBackdropScaleJitter(jitter: Int) {
        dataStore.edit { it[Keys.BACKDROP_SCALE_JITTER] = jitter.coerceIn(0, 200) }
    }

    suspend fun setBackdropStrength(strength: Int) {
        dataStore.edit { it[Keys.BACKDROP_STRENGTH] = strength.coerceIn(10, 100) }
    }

    suspend fun setBackdropEdgeStyle(style: BackdropEdgeStyle) {
        dataStore.edit { it[Keys.BACKDROP_EDGE_STYLE] = style.name }
    }

    suspend fun setBackdropVertexIcons(icons: BackdropVertexIcon) {
        dataStore.edit { it[Keys.BACKDROP_VERTEX_ICONS] = icons.name }
    }

    suspend fun setBackdropSeed(seed: Long) {
        dataStore.edit { it[Keys.BACKDROP_SEED] = seed }
    }

    suspend fun setBackdropMotion(motion: BackdropMotion) {
        dataStore.edit { it[Keys.BACKDROP_MOTION] = motion.name }
    }

    suspend fun setBackdropMotionSpeed(speed: Int) {
        dataStore.edit { it[Keys.BACKDROP_MOTION_SPEED] = speed.coerceIn(25, 200) }
    }

    suspend fun setBackdropDriftAngle(angle: Float) {
        dataStore.edit { it[Keys.BACKDROP_DRIFT_ANGLE] = angle.mod(360f) }
    }

    suspend fun setCustomFont(slot: FontSlot, path: String?, name: String?) {
        val (pathKey, nameKey) = when (slot) {
            FontSlot.DISPLAY -> Keys.FONT_DISPLAY_PATH to Keys.FONT_DISPLAY_NAME
            FontSlot.BODY -> Keys.FONT_BODY_PATH to Keys.FONT_BODY_NAME
        }
        dataStore.edit { prefs ->
            if (path != null) prefs[pathKey] = path else prefs.remove(pathKey)
            if (name != null) prefs[nameKey] = name else prefs.remove(nameKey)
        }
    }

    suspend fun setFontScale(slot: FontSlot, scale: Int) {
        val key = when (slot) {
            FontSlot.DISPLAY -> Keys.FONT_DISPLAY_SCALE
            FontSlot.BODY -> Keys.FONT_BODY_SCALE
        }
        dataStore.edit { it[key] = scale.coerceIn(50, 150) }
    }

    suspend fun setGridDensity(density: GridDensity) {
        dataStore.edit { it[Keys.UI_DENSITY] = density.name }
    }

    suspend fun setLibraryLayout(layout: LibraryLayout) {
        dataStore.edit { it[Keys.LIBRARY_LAYOUT] = layout.name }
    }

    suspend fun setGameSetLayout(layout: LibraryLayout) {
        dataStore.edit { it[Keys.GAME_SET_LAYOUT] = layout.name }
    }

    suspend fun setGameSetDensity(density: GridDensity) {
        dataStore.edit { it[Keys.GAME_SET_DENSITY] = density.name }
    }

    suspend fun setLibraryBoxArt3d(enabled: Boolean) {
        dataStore.edit { it[Keys.LIBRARY_BOX_ART_3D] = enabled }
    }

    suspend fun setLibraryShowTitles(enabled: Boolean) {
        dataStore.edit { it[Keys.LIBRARY_SHOW_TITLES] = enabled }
    }

    suspend fun setLibraryDetailsPane(enabled: Boolean) {
        dataStore.edit { it[Keys.LIBRARY_DETAILS_PANE] = enabled }
    }

    suspend fun setLibraryDefaultSort(option: String, descending: Boolean) {
        dataStore.edit {
            it[Keys.LIBRARY_DEFAULT_SORT] = option
            it[Keys.LIBRARY_DEFAULT_SORT_DESC] = descending
        }
    }

    suspend fun setSortInstalledFirst(enabled: Boolean) {
        dataStore.edit { it[Keys.SORT_INSTALLED_FIRST] = enabled }
    }

    suspend fun setSortFavoritesFirst(enabled: Boolean) {
        dataStore.edit { it[Keys.SORT_FAVORITES_FIRST] = enabled }
    }

    suspend fun setLibraryDefaultSource(source: String) {
        dataStore.edit { it[Keys.LIBRARY_DEFAULT_SOURCE] = source }
    }

    suspend fun setLibraryDefaultPlatformId(platformId: Long?) {
        dataStore.edit { prefs ->
            if (platformId != null) {
                prefs[Keys.LIBRARY_DEFAULT_PLATFORM_ID] = platformId
            } else {
                prefs.remove(Keys.LIBRARY_DEFAULT_PLATFORM_ID)
            }
        }
    }

    suspend fun setLibraryDefaultRegions(regions: Set<String>) {
        dataStore.edit { prefs ->
            if (regions.isEmpty()) {
                prefs.remove(Keys.LIBRARY_DEFAULT_REGIONS)
            } else {
                prefs[Keys.LIBRARY_DEFAULT_REGIONS] = regions
            }
        }
    }

    suspend fun setLibraryDefaultPlayers(bucket: com.nendo.argosy.domain.model.PlayerCountBucket?) {
        dataStore.edit { prefs ->
            if (bucket != null) {
                prefs[Keys.LIBRARY_DEFAULT_PLAYERS] = bucket.name
            } else {
                prefs.remove(Keys.LIBRARY_DEFAULT_PLAYERS)
            }
        }
    }

    /**
     * Converts a default platform stored by display name into a stored platform id, then drops the
     * name so this runs once. A name [idForDisplayName] cannot place becomes no default platform.
     */
    suspend fun migrateLegacyDefaultPlatform(idForDisplayName: (String) -> Long?) {
        dataStore.edit { prefs ->
            val legacyName = prefs[Keys.LIBRARY_DEFAULT_PLATFORM_LEGACY_NAME] ?: return@edit
            prefs.remove(Keys.LIBRARY_DEFAULT_PLATFORM_LEGACY_NAME)
            if (prefs[Keys.LIBRARY_DEFAULT_PLATFORM_ID] != null) return@edit
            legacyName.takeIf { it.isNotBlank() }
                ?.let(idForDisplayName)
                ?.let { prefs[Keys.LIBRARY_DEFAULT_PLATFORM_ID] = it }
        }
    }

    suspend fun setUiScaleStep(step: UiScaleStep) {
        dataStore.edit { it[Keys.UI_SCALE_STEP] = step.token }
    }

    suspend fun setReduceAnimations(enabled: Boolean) {
        dataStore.edit { it[Keys.REDUCE_ANIMATIONS] = enabled }
    }

    suspend fun setGripReserveEnabled(enabled: Boolean) {
        dataStore.edit { it[Keys.GRIP_RESERVE_ENABLED] = enabled }
    }

    suspend fun setGripReservePercent(percent: Int) {
        dataStore.edit { it[Keys.GRIP_RESERVE_PERCENT] = percent.coerceIn(10, 40) }
    }

    suspend fun setHomeArtBlur(blur: Int) {
        dataStore.edit { it[Keys.HOME_ART_BLUR] = blur.coerceIn(0, 100) }
    }

    suspend fun setBackgroundSaturation(saturation: Int) {
        dataStore.edit { it[Keys.BACKGROUND_SATURATION] = saturation.coerceIn(0, 100) }
    }

    suspend fun setBackgroundOpacity(opacity: Int) {
        dataStore.edit { it[Keys.BACKGROUND_OPACITY] = opacity.coerceIn(0, 100) }
    }

    suspend fun setCustomBackgroundPath(path: String?) {
        dataStore.edit { prefs ->
            if (path != null) prefs[Keys.CUSTOM_BACKGROUND_PATH] = path
            else prefs.remove(Keys.CUSTOM_BACKGROUND_PATH)
        }
    }

    suspend fun setHomeBackground(background: HomeBackground) {
        dataStore.edit { prefs ->
            prefs[Keys.HOME_BACKGROUND_MODE] = background.storedMode
            background.usesGameArt?.let { prefs[Keys.USE_GAME_BACKGROUND] = it }
        }
    }

    /**
     * Stores [settings], keeping the stored sections. Those change through [updateHomeSections].
     */
    suspend fun setHomeLayout(settings: com.nendo.argosy.domain.model.HomeLayoutSettings) {
        dataStore.edit { prefs ->
            val stored = com.nendo.argosy.domain.model.HomeLayoutSettings.fromJson(prefs[Keys.HOME_LAYOUT_CONFIG])
            prefs[Keys.HOME_LAYOUT_CONFIG] = settings.copy(sections = stored.sections).toJson()
        }
    }

    suspend fun updateHomeSections(
        change: (com.nendo.argosy.domain.model.HomeSections) -> com.nendo.argosy.domain.model.HomeSections
    ) {
        dataStore.edit { prefs ->
            val stored = com.nendo.argosy.domain.model.HomeLayoutSettings.fromJson(prefs[Keys.HOME_LAYOUT_CONFIG])
            prefs[Keys.HOME_LAYOUT_CONFIG] = stored.copy(sections = change(stored.sections)).toJson()
        }
    }

    /**
     * Writes [settings] only when no home layout is stored yet, in the same edit that checks.
     */
    suspend fun setHomeLayoutIfAbsent(settings: com.nendo.argosy.domain.model.HomeLayoutSettings) {
        dataStore.edit { prefs ->
            if (Keys.HOME_LAYOUT_CONFIG !in prefs) prefs[Keys.HOME_LAYOUT_CONFIG] = settings.toJson()
        }
    }

    suspend fun setPresentationStyle(style: com.nendo.argosy.domain.model.PresentationStyle) {
        dataStore.edit { it[Keys.PRESENTATION_STYLE] = style.toJson() }
    }

    suspend fun setPresentationBackgroundBlur(blur: Int) {
        dataStore.edit { it[Keys.PRESENTATION_BACKGROUND_BLUR] = blur.coerceIn(0, 100) }
    }

    suspend fun setHideSystemNavigationBar(hide: Boolean) {
        dataStore.edit { it[Keys.HIDE_SYSTEM_NAVIGATION_BAR] = hide }
    }

    suspend fun setHideSystemStatusBar(hide: Boolean) {
        dataStore.edit { it[Keys.HIDE_SYSTEM_STATUS_BAR] = hide }
    }

    suspend fun setScreenOrientation(mode: ScreenOrientationMode) {
        dataStore.edit { it[Keys.SCREEN_ORIENTATION] = mode.name }
    }

    suspend fun setFilePicker(mode: FilePickerMode) {
        dataStore.edit { it[Keys.FILE_PICKER] = mode.name }
    }

    suspend fun setLockScreenArt(enabled: Boolean) {
        dataStore.edit { it[Keys.LOCK_SCREEN_ART] = enabled }
    }

    suspend fun setLockScreenStyle(style: LockScreenStyle) {
        dataStore.edit { it[Keys.LOCK_SCREEN_STYLE] = style.name }
    }

    suspend fun setIconPack(packageName: String?) {
        dataStore.edit { prefs ->
            if (packageName != null) prefs[Keys.ICON_PACK] = packageName
            else prefs.remove(Keys.ICON_PACK)
        }
    }

    suspend fun isLockScreenArtApplied(): Boolean =
        dataStore.data.first()[Keys.LOCK_SCREEN_ART_APPLIED] ?: false

    suspend fun setLockScreenArtApplied(applied: Boolean) {
        dataStore.edit { it[Keys.LOCK_SCREEN_ART_APPLIED] = applied }
    }

    suspend fun isLiveWallpaperOffered(): Boolean =
        dataStore.data.first()[Keys.LIVE_WALLPAPER_OFFERED] ?: false

    suspend fun setLiveWallpaperOffered() {
        dataStore.edit { it[Keys.LIVE_WALLPAPER_OFFERED] = true }
    }

    suspend fun setHomeAppAvailable(available: Boolean) {
        dataStore.edit {
            it[Keys.HOME_APP_AVAILABLE] = available
            it[Keys.HOME_APP_DEFAULT_APPLIED] = true
        }
    }

    suspend fun isHomeAppDefaultApplied(): Boolean =
        dataStore.data.first()[Keys.HOME_APP_DEFAULT_APPLIED] ?: false

    suspend fun setGripAutoControllers(
        controllers: com.nendo.argosy.domain.model.GripAutoControllers
    ) {
        dataStore.edit { it[Keys.GRIP_AUTO_CONTROLLERS] = controllers.toJson() }
    }

    suspend fun setGripReserveMode(mode: GripReserveMode) {
        dataStore.edit { it[Keys.GRIP_RESERVE_MODE] = mode.name }
    }

    suspend fun setBoxArtShape(shape: BoxArtShape) {
        dataStore.edit { it[Keys.BOX_ART_SHAPE] = shape.name }
    }

    suspend fun setBoxArtCornerRadius(radius: BoxArtCornerRadius) {
        dataStore.edit { it[Keys.BOX_ART_CORNER_RADIUS] = radius.name }
    }

    suspend fun setBoxArtBorderThickness(thickness: BoxArtBorderThickness) {
        dataStore.edit { it[Keys.BOX_ART_BORDER_THICKNESS] = thickness.name }
    }

    suspend fun setBoxArtBorderStyle(style: BoxArtBorderStyle) {
        dataStore.edit { it[Keys.BOX_ART_BORDER_STYLE] = style.name }
    }

    suspend fun setGlassBorderTint(tint: GlassBorderTint) {
        dataStore.edit { it[Keys.GLASS_BORDER_TINT] = tint.name }
    }

    suspend fun setBoxArtGlowStrength(strength: BoxArtGlowStrength) {
        dataStore.edit { it[Keys.BOX_ART_GLOW_STRENGTH] = strength.name }
    }

    suspend fun setBoxArtOuterEffect(effect: BoxArtOuterEffect) {
        dataStore.edit { it[Keys.BOX_ART_OUTER_EFFECT] = effect.name }
    }

    suspend fun setBoxArtOuterEffectThickness(thickness: BoxArtOuterEffectThickness) {
        dataStore.edit { it[Keys.BOX_ART_OUTER_EFFECT_THICKNESS] = thickness.name }
    }

    suspend fun setGlowColorMode(mode: GlowColorMode) {
        dataStore.edit { it[Keys.GLOW_COLOR_MODE] = mode.name }
    }

    suspend fun setBoxArtInnerEffect(effect: BoxArtInnerEffect) {
        dataStore.edit { it[Keys.BOX_ART_INNER_EFFECT] = effect.name }
    }

    suspend fun setBoxArtInnerEffectThickness(thickness: BoxArtInnerEffectThickness) {
        dataStore.edit { it[Keys.BOX_ART_INNER_EFFECT_THICKNESS] = thickness.name }
    }

    suspend fun setGradientPreset(preset: GradientPreset) {
        dataStore.edit { it[Keys.GRADIENT_PRESET] = preset.name }
    }

    suspend fun setGradientAdvancedMode(enabled: Boolean) {
        dataStore.edit { it[Keys.GRADIENT_ADVANCED_MODE] = enabled }
    }

    suspend fun setSystemIconPosition(position: SystemIconPosition) {
        dataStore.edit { it[Keys.SYSTEM_ICON_POSITION] = position.name }
    }

    suspend fun setSystemIconPadding(padding: SystemIconPadding) {
        dataStore.edit { it[Keys.SYSTEM_ICON_PADDING] = padding.name }
    }

    suspend fun setPlatformIndicatorStyle(style: PlatformIndicatorStyle) {
        dataStore.edit { it[Keys.PLATFORM_INDICATOR_STYLE] = style.name }
    }

    suspend fun setPlatformIndicatorContent(content: PlatformIndicatorContent) {
        dataStore.edit { it[Keys.PLATFORM_INDICATOR_CONTENT] = content.name }
    }

    suspend fun setDefaultView(view: DefaultView) {
        dataStore.edit { it[Keys.DEFAULT_VIEW] = view.name }
    }

    suspend fun setVideoWallpaperEnabled(enabled: Boolean) {
        dataStore.edit { it[Keys.VIDEO_WALLPAPER_ENABLED] = enabled }
    }

    suspend fun setVideoWallpaperDelaySeconds(seconds: Int) {
        dataStore.edit { it[Keys.VIDEO_WALLPAPER_DELAY_SECONDS] = seconds.coerceIn(0, 10) }
    }

    suspend fun setVideoWallpaperMuted(muted: Boolean) {
        dataStore.edit { it[Keys.VIDEO_WALLPAPER_MUTED] = muted }
    }

    suspend fun setVideoWallpaperStyle(style: VideoWallpaperStyle) {
        dataStore.edit { it[Keys.VIDEO_WALLPAPER_STYLE] = style.name }
    }

    suspend fun setVideoWallpaperDim(dim: VideoWallpaperDim) {
        dataStore.edit { it[Keys.VIDEO_WALLPAPER_DIM] = dim.name }
    }

    suspend fun setAmbientLedEnabled(enabled: Boolean) {
        dataStore.edit { it[Keys.AMBIENT_LED_ENABLED] = enabled }
    }

    suspend fun setAmbientLedBrightness(brightness: Int) {
        dataStore.edit { it[Keys.AMBIENT_LED_BRIGHTNESS] = brightness.coerceIn(0, 100) }
    }

    suspend fun setAmbientLedAudioBrightness(enabled: Boolean) {
        dataStore.edit { it[Keys.AMBIENT_LED_AUDIO_BRIGHTNESS] = enabled }
    }

    suspend fun setAmbientLedAudioColors(enabled: Boolean) {
        dataStore.edit { it[Keys.AMBIENT_LED_AUDIO_COLORS] = enabled }
    }

    suspend fun setAmbientLedColorMode(mode: AmbientLedColorMode) {
        dataStore.edit { it[Keys.AMBIENT_LED_COLOR_MODE] = mode.name }
    }

    suspend fun setAmbientLedCoverArtEnabled(enabled: Boolean) {
        dataStore.edit { it[Keys.AMBIENT_LED_COVER_ART_ENABLED] = enabled }
    }

    suspend fun setAmbientLedCustomColor(enabled: Boolean) {
        dataStore.edit { it[Keys.AMBIENT_LED_CUSTOM_COLOR] = enabled }
    }

    suspend fun setAmbientLedCustomColorHue(hue: Int) {
        dataStore.edit { it[Keys.AMBIENT_LED_CUSTOM_COLOR_HUE] = hue.coerceIn(0, 360) }
    }

    suspend fun setAmbientLedTransitionMs(ms: Int) {
        dataStore.edit { it[Keys.AMBIENT_LED_TRANSITION_MS] = ms }
    }

    suspend fun setAmbientLedScreenEnabled(enabled: Boolean) {
        dataStore.edit { it[Keys.AMBIENT_LED_SCREEN_ENABLED] = enabled }
    }

    suspend fun setAmbientLedAchievementFlash(enabled: Boolean) {
        dataStore.edit { it[Keys.AMBIENT_LED_ACHIEVEMENT_FLASH] = enabled }
    }

    suspend fun setScreenDimmerEnabled(enabled: Boolean) {
        dataStore.edit { it[Keys.SCREEN_DIMMER_ENABLED] = enabled }
    }

    suspend fun setScreenDimmerTimeoutMinutes(minutes: Int) {
        dataStore.edit { it[Keys.SCREEN_DIMMER_TIMEOUT_MINUTES] = minutes.coerceIn(1, 5) }
    }

    suspend fun setScreenDimmerLevel(level: Int) {
        dataStore.edit { it[Keys.SCREEN_DIMMER_LEVEL] = level.coerceIn(40, 70) }
    }

    suspend fun setLidSleepEnabled(enabled: Boolean) {
        dataStore.edit { it[Keys.LID_SLEEP_ENABLED] = enabled }
    }

    suspend fun setDualScreenEnabled(enabled: Boolean, onlyIfUnset: Boolean = false) {
        dataStore.edit { if (!onlyIfUnset || Keys.DUAL_SCREEN_ENABLED !in it) it[Keys.DUAL_SCREEN_ENABLED] = enabled }
    }

    suspend fun setDisplayRoleOverride(override: DisplayRoleOverride) {
        dataStore.edit { it[Keys.DISPLAY_ROLE_OVERRIDE] = override.name }
    }

    suspend fun setGamesDisplayTarget(target: EmulatorDisplayTarget) {
        dataStore.edit { it[Keys.GAMES_DISPLAY_TARGET] = EmulatorDisplayTarget.gamesDefaultFrom(target.name).name }
    }

    suspend fun setAppsDisplayTarget(target: EmulatorDisplayTarget) {
        dataStore.edit { prefs ->
            if (target == EmulatorDisplayTarget.DEFAULT) prefs.remove(Keys.APPS_DISPLAY_TARGET)
            else prefs[Keys.APPS_DISPLAY_TARGET] = target.name
        }
    }

    suspend fun setDualScreenInputFocus(focus: DualScreenInputFocus) {
        dataStore.edit { it[Keys.DUAL_SCREEN_INPUT_FOCUS] = focus.name }
    }

    suspend fun setScreenLayouts(layouts: ScreenLayouts) {
        dataStore.edit { prefs ->
            val stored = prefs[Keys.SCREEN_LAYOUTS]
            if (stored != null && !isJsonObject(stored) && prefs[Keys.SCREEN_LAYOUTS_UNREADABLE] == null) {
                prefs[Keys.SCREEN_LAYOUTS_UNREADABLE] = stored
            }
            prefs[Keys.SCREEN_LAYOUTS] = layouts.toJson()
        }
    }

    private fun isJsonObject(raw: String): Boolean =
        runCatching { org.json.JSONObject(raw) }.isSuccess

    suspend fun setInstalledOnlyHome(enabled: Boolean) {
        dataStore.edit { it[Keys.INSTALLED_ONLY_HOME] = enabled }
    }

    suspend fun setRecentNewGamesLimit(limit: Int) {
        dataStore.edit { it[Keys.RECENT_NEW_GAMES_LIMIT] = RecentNewGamesLimit.normalize(limit) }
    }

    suspend fun setNewBadgePlacement(placement: NewBadgePlacement) {
        dataStore.edit { it[Keys.NEW_BADGE_PLACEMENT] = placement.name }
    }

    /**
     * The mode a stored preference resolves to. A build that predates the three-way mode only ever
     * wrote [Keys.GRIP_RESERVE_ENABLED], so that is the one value read forward.
     */
    private fun readGripReserveMode(prefs: Preferences): GripReserveMode {
        prefs[Keys.GRIP_RESERVE_MODE]?.let { return GripReserveMode.fromString(it) }
        return if (prefs[Keys.GRIP_RESERVE_ENABLED] == true) GripReserveMode.ON else GripReserveMode.OFF
    }

    private fun readGripAutoControllers(prefs: Preferences): GripAutoControllers {
        val stored = prefs[Keys.GRIP_AUTO_CONTROLLERS]
        if (stored.isNullOrBlank()) return GripAutoControllers()
        return GripAutoControllers.fromJson(stored)
    }
}
