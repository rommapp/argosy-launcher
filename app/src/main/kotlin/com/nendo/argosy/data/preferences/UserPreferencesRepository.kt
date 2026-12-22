package com.nendo.argosy.data.preferences

import com.nendo.argosy.data.cache.GradientPreset
import com.nendo.argosy.data.emulator.LaunchOrigin
import com.nendo.argosy.data.model.GameButtons
import com.nendo.argosy.core.input.ControllerProfile
import com.nendo.argosy.core.input.ControllerProfiles
import com.nendo.argosy.core.input.SoundConfig
import com.nendo.argosy.ui.theme.generated.ComponentDefaults
import com.nendo.argosy.core.input.SoundType
import com.nendo.argosy.domain.model.ScreenLayouts
import com.nendo.argosy.util.LogLevel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.shareIn
import java.time.Instant
import javax.inject.Inject
import javax.inject.Singleton

private data class PreferencesSources(
    val display: DisplayPreferences,
    val sync: SyncPreferences,
    val controls: ControlsPreferences,
    val storage: StoragePreferences,
    val app: AppPreferences
)

@Singleton
class UserPreferencesRepository @Inject constructor(
    private val displayPrefs: DisplayPreferencesRepository,
    private val syncPrefs: SyncPreferencesRepository,
    private val controlsPrefs: ControlsPreferencesRepository,
    private val storagePrefs: StoragePreferencesRepository,
    private val appPrefs: AppPreferencesRepository,
    private val builtinPrefs: BuiltinEmulatorPreferencesRepository,
    private val jellyfinPrefs: JellyfinPreferencesRepository,
    private val metadataProviderPrefs: MetadataProviderPreferencesRepository
) {
    private val shareScope = com.nendo.argosy.util.SafeCoroutineScope(Dispatchers.Default, "UserPreferences")

    private val preferencesSource: Flow<UserPreferences> = combine(
        combine(
            displayPrefs.preferences,
            syncPrefs.preferences,
            controlsPrefs.preferences,
            storagePrefs.preferences,
            appPrefs.preferences
        ) { display, sync, controls, storage, app ->
            PreferencesSources(display, sync, controls, storage, app)
        },
        builtinPrefs.isBuiltinLibretroEnabled(),
        jellyfinPrefs.preferences,
        metadataProviderPrefs.preferences
    ) { sources, builtinEnabled, jellyfin, metadataProviders ->
        val (display, sync, controls, storage, app) = sources
        UserPreferences(
            display = display,
            sync = sync,
            controls = controls,
            storage = storage,
            app = app,
            jellyfin = jellyfin,
            metadataProviders = metadataProviders,
            builtinLibretroEnabled = builtinEnabled
        )
    }

    val userPreferences: Flow<UserPreferences> = preferencesSource

    val preferences: Flow<UserPreferences> = userPreferences

    private val hotPreferences: SharedFlow<UserPreferences> =
        preferencesSource.shareIn(shareScope, SharingStarted.Eagerly, replay = 1)

    /**
     * The most recent preferences without suspending, or null before the first DataStore read.
     * A seed for a screen's first frame; reads that must see a write just made use [userPreferences].
     */
    val latest: UserPreferences? get() = hotPreferences.replayCache.firstOrNull()

    /**
     * Suspends until [latest] holds a value, then returns it.
     */
    suspend fun awaitLatest(): UserPreferences = hotPreferences.first()

    val menuWrapMode: MenuWrapMode get() = (latest ?: UserPreferences()).controls.menuWrapMode

    val gameButtons: GameButtons get() = (latest ?: UserPreferences()).controls.gameButtons

}

/**
 * Gyro aim sensitivity as a percentage: 100 reaches the right stick's full range at the default
 * turn, 200 at half that turn.
 */
object GyroAimSensitivity {
    const val DEFAULT = 100
    const val MIN = 25
    const val MAX = 300
    const val STEP = 25

    fun clamp(percent: Int): Int = percent.coerceIn(MIN, MAX)

    fun step(percent: Int, direction: Int): Int {
        val next = percent + direction * STEP
        return when {
            next > MAX -> MIN
            next < MIN -> MAX
            else -> next
        }
    }
}

data class BuiltinEmulatorSettings(
    val shader: String = "None",
    val shaderChainJson: String = "",
    val filter: String = "Auto",
    val aspectRatio: String = "Core Provided",
    val portraitPosition: String = "Auto",
    val skipDuplicateFrames: Boolean = false,
    val lowLatencyAudio: Boolean = true,
    val audioVolume: Int = 100,
    val audioLatencyMs: Int = com.nendo.argosy.core.emulator.AudioLatencySteps.AUTO_MS,
    val forceSoftwareTiming: Boolean = false,
    val rumbleEnabled: Boolean = true,
    val motionEnabled: Boolean = true,
    val gyroAimInvertX: Boolean = false,
    val gyroAimInvertY: Boolean = false,
    val gyroAimSensitivity: Int = GyroAimSensitivity.DEFAULT,
    val blackFrameInsertion: Boolean = false,
    val framesEnabled: Boolean = false,
    val frame: String? = null,
    val blurredFill: Boolean = false,
    val limitHotkeysToPlayer1: Boolean = true,
    val confirmReturnHome: Boolean = true,
    val analogAsDpad: Boolean = false,
    val dpadAsAnalog: Boolean = false,
    val fastForwardEnabled: Boolean = true,
    val fastForwardSpeed: Int = 4,
    val fastForwardMode: com.nendo.argosy.data.local.entity.FastForwardMode = com.nendo.argosy.data.local.entity.FastForwardMode.HOLD,
    val selectAsBack: com.nendo.argosy.data.local.entity.SelectAsBackMode = com.nendo.argosy.data.local.entity.SelectAsBackMode.AUTO,
    val dualScreenMatchSize: Boolean = false,
    val fastForwardPreservePitch: Boolean = false,
    val rotation: Int = -1,
    val overscanCrop: Int = 0,
    val rewindEnabled: Boolean = true,
    val rewindSpeed: Int = 1,
    val rewindBufferDuration: Int = 15,
    val autoSaveState: Boolean = true,
    val autoRestoreState: Boolean = true,
    val autoRestoreStateMode: String = "restore",
    val preferNewerServerSave: Boolean = true,
    val hwCoreSaveStatesEnabled: Boolean = false,
    val defaultToHardcore: String = "ask",
    val customSavePath: String? = null,
    val customStatePath: String? = null,
    val architectureOverride: String? = null,
    val gpuDriver: String = com.nendo.argosy.data.emulator.GpuDriverToken.SYSTEM,
    val showTouchControlsWhenNoGamepad: Boolean = true,
    val touchControlsOpacityLandscape: Float = 0.45f,
    val touchControlsOpacityPortrait: Float = 1.0f,
    val touchControlsSizeScale: Float = 1.0f,
    val touchControlsHaptic: Boolean = true,
    val touchControlsFadeOnIdle: Boolean = false,
    val touchControlsSwapHanded: Boolean = false,
    val touchControlsLockOrientation: Boolean = false,
    val touchControlsMirror180: Boolean = false,
    val touchControlsAllowLongPressEdit: Boolean = false,
    val touchControlsColouredFaceButtons: Boolean = false,
    val touchControlsGenesis6Button: Boolean = false,
    val speedrunStartOnReset: Boolean = true,
    val speedrunPanelSide: String = "Right",
    val speedrunPanelWidthPercent: Int = 30,
    val ingameMenuTwoColumn: Boolean = false
) {
    val shaderConfig: com.swordfish.libretrodroid.ShaderConfig
        get() = when (shader) {
            "CRT" -> com.swordfish.libretrodroid.ShaderConfig.CRT
            "LCD" -> com.swordfish.libretrodroid.ShaderConfig.LCD
            "Sharp" -> com.swordfish.libretrodroid.ShaderConfig.Sharp
            "CUT" -> com.swordfish.libretrodroid.ShaderConfig.CUT()
            "CUT2" -> com.swordfish.libretrodroid.ShaderConfig.CUT2()
            "CUT3" -> com.swordfish.libretrodroid.ShaderConfig.CUT3()
            "Custom" -> com.swordfish.libretrodroid.ShaderConfig.Default
            else -> com.swordfish.libretrodroid.ShaderConfig.Default
        }

    val shaderChainConfig: com.nendo.argosy.libretro.shader.ShaderChainConfig
        get() = com.nendo.argosy.libretro.shader.ShaderChainConfig.fromJson(shaderChainJson)

    val filterMode: Int
        get() = when (filter) {
            "Nearest" -> 0
            "Bilinear" -> 1
            else -> -1
        }

    val isIntegerScaling: Boolean
        get() = aspectRatio == "Integer"

    val audioVolumeGain: Float
        get() = audioVolume / 100f

    val audioVolumeDisplay: String
        get() = "${audioVolume}%"

    val audioLatencyDisplay: String
        get() = com.nendo.argosy.core.emulator.AudioLatencySteps.tokenFor(audioLatencyMs)

    val fastForwardSpeedDisplay: String
        get() = "${fastForwardSpeed}x"

    val rewindSpeedDisplay: String
        get() = "${rewindSpeed}x"

    val rewindBufferDurationDisplay: String
        get() = "${rewindBufferDuration}s"

    val rotationDisplay: String
        get() = when (rotation) {
            -1 -> "Auto"
            0 -> "0°"
            90 -> "90°"
            180 -> "180°"
            270 -> "270°"
            else -> "Auto"
        }

    val overscanCropDisplay: String
        get() = when (overscanCrop) {
            0 -> "Off"
            else -> "${overscanCrop}px"
        }
}

data class UserPreferences(
    val display: DisplayPreferences = DisplayPreferences(),
    val sync: SyncPreferences = SyncPreferences(),
    val controls: ControlsPreferences = ControlsPreferences(),
    val storage: StoragePreferences = StoragePreferences(),
    val app: AppPreferences = AppPreferences(),
    val jellyfin: JellyfinPreferences = JellyfinPreferences(),
    val metadataProviders: MetadataProviderPreferences = MetadataProviderPreferences(),
    val builtinLibretroEnabled: Boolean = true
) {
    val statusBar: StatusBarPreferences
        get() = StatusBarPreferences(
            showClock = display.showStatusClock,
            showBattery = display.showStatusBattery,
            showNetwork = display.showStatusNetwork,
            compact = display.compactStatusBar
        )

    val isSocialLinked: Boolean get() = sync.socialSessionToken != null

    val isJellyfinSignedIn: Boolean get() = !jellyfin.accessToken.isNullOrBlank()
}

data class StatusBarPreferences(
    val showClock: Boolean = true,
    val showBattery: Boolean = true,
    val showNetwork: Boolean = false,
    val compact: Boolean = false
)

enum class GripReserveMode(val displayName: String) {
    OFF("Off"),
    ON("On"),
    AUTO("Auto");

    companion object {
        fun fromString(value: String?): GripReserveMode =
            entries.firstOrNull { it.name == value } ?: OFF
    }
}

enum class ThemeMode(val displayName: String) {
    LIGHT("Light"),
    DARK("Dark"),
    SYSTEM("System");

    companion object {
        fun fromString(value: String?): ThemeMode =
            entries.find { it.name == value } ?: SYSTEM
    }
}

enum class ScreenOrientationMode {
    AUTO, LANDSCAPE, PORTRAIT;

    companion object {
        fun fromString(value: String?): ScreenOrientationMode =
            entries.find { it.name == value } ?: AUTO
    }
}

enum class FilePickerMode {
    BUILT_IN, SYSTEM;

    companion object {
        fun fromString(value: String?): FilePickerMode? = entries.find { it.name == value }

        /**
         * The picker in use: the player's choice, else Argosy's browser on a TV, which has no touch
         * and often no system picker, else the system picker.
         */
        fun resolve(chosen: FilePickerMode?, isTelevision: Boolean): FilePickerMode =
            chosen ?: if (isTelevision) BUILT_IN else SYSTEM
    }
}

enum class GridDensity {
    COMPACT, NORMAL, SPACIOUS;

    companion object {
        fun fromString(value: String?): GridDensity =
            entries.find { it.name == value } ?: NORMAL
    }
}

enum class LibraryLayout {
    GRID, LIST;

    companion object {
        fun fromString(value: String?): LibraryLayout =
            entries.find { it.name == value } ?: GRID
    }
}

/**
 * How a collection or category draws its games. Each value reads as the Library's until the
 * player picks one for collections.
 */
data class GameSetViewPreferences(
    val layout: LibraryLayout = LibraryLayout.GRID,
    val density: GridDensity = GridDensity.NORMAL
)

enum class BoxArtCornerRadius(val dp: Int) {
    NONE(0), SMALL(4), MEDIUM(8), LARGE(12), EXTRA_LARGE(16);

    companion object {
        fun fromString(value: String?): BoxArtCornerRadius =
            entries.find { it.name == value } ?: MEDIUM
    }
}

enum class BoxArtBorderThickness(val dp: Int) {
    NONE(0), THIN(1), MEDIUM(2), THICK(4);

    companion object {
        fun fromString(value: String?): BoxArtBorderThickness =
            entries.find { it.name == value } ?: MEDIUM
    }
}

enum class BoxArtBorderStyle {
    SOLID, GLASS, GRADIENT;

    companion object {
        fun fromString(value: String?): BoxArtBorderStyle =
            entries.find { it.name == value } ?: SOLID
    }
}

enum class GlassBorderTint(val alpha: Float) {
    OFF(0f), TINT_5(0.05f), TINT_10(0.10f), TINT_15(0.15f), TINT_20(0.20f), TINT_25(0.25f);

    companion object {
        fun fromString(value: String?): GlassBorderTint =
            entries.find { it.name == value } ?: OFF
    }
}

enum class BoxArtGlowStrength(val alpha: Float, val isShadow: Boolean = false) {
    OFF(0f),
    LOW(0.2f),
    MEDIUM(0.4f),
    HIGH(0.6f),
    SHADOW_SMALL(0.15f, isShadow = true),
    SHADOW_LARGE(0.25f, isShadow = true);

    companion object {
        fun fromString(value: String?): BoxArtGlowStrength =
            entries.find { it.name == value } ?: MEDIUM
    }
}

enum class NewBadgePlacement {
    RIGHT, LEFT, HIDDEN;

    companion object {
        fun fromString(value: String?): NewBadgePlacement =
            entries.find { it.name == value } ?: RIGHT
    }
}

enum class SystemIconPosition {
    OFF, TOP_LEFT, TOP_RIGHT, BOTTOM_LEFT, BOTTOM_RIGHT;

    companion object {
        // Cycleable corner positions only. OFF is reserved as an internal sentinel
        // (BoxArtShapes carve-out gating) and is reached via PlatformIndicatorStyle.OFF.
        val CORNERS: List<SystemIconPosition> = listOf(TOP_LEFT, TOP_RIGHT, BOTTOM_LEFT, BOTTOM_RIGHT)

        fun fromString(value: String?): SystemIconPosition =
            entries.find { it.name == value } ?: TOP_LEFT
    }
}

enum class PlatformIndicatorStyle {
    OFF, TAB, SPINE;

    companion object {
        fun fromString(value: String?): PlatformIndicatorStyle =
            entries.find { it.name == value } ?: TAB
    }
}

enum class PlatformIndicatorContent {
    NAME, ICON, NAME_AND_ICON;

    companion object {
        fun fromString(value: String?): PlatformIndicatorContent =
            entries.find { it.name == value } ?: NAME
    }
}

enum class SystemIconPadding(val dp: Int) {
    SMALL(4), MEDIUM(8), LARGE(12);

    companion object {
        fun fromString(value: String?): SystemIconPadding =
            entries.find { it.name == value } ?: MEDIUM
    }
}

enum class DefaultView {
    HOME, LIBRARY;

    companion object {
        fun fromString(value: String?): DefaultView = when (value) {
            "HOME", "SHOWCASE" -> HOME
            "LIBRARY" -> LIBRARY
            else -> HOME
        }
    }
}

enum class BoxArtInnerEffect {
    OFF, GLOW, SHADOW, GLASS, SHINE;

    companion object {
        fun fromString(value: String?): BoxArtInnerEffect =
            entries.find { it.name == value } ?: SHADOW
    }
}

enum class BoxArtInnerEffectThickness(val px: Float) {
    THIN(6f), MEDIUM(16f), THICK(24f);

    companion object {
        fun fromString(value: String?): BoxArtInnerEffectThickness =
            entries.find { it.name == value } ?: MEDIUM
    }
}

enum class BoxArtOuterEffect {
    OFF, GLOW, SHADOW, SHINE;

    companion object {
        fun fromString(value: String?): BoxArtOuterEffect =
            entries.find { it.name == value } ?: GLOW
    }
}

enum class BoxArtOuterEffectThickness(val px: Float) {
    THIN(8f), MEDIUM(16f), THICK(24f);

    companion object {
        fun fromString(value: String?): BoxArtOuterEffectThickness =
            entries.find { it.name == value } ?: MEDIUM
    }
}

enum class GlowColorMode {
    AUTO, ACCENT, ACCENT_GRADIENT, COVER;

    companion object {
        fun fromString(value: String?): GlowColorMode =
            entries.find { it.name == value } ?: AUTO
    }
}

enum class BoxArtShape(val aspectRatio: Float, val displayName: String) {
    TALL(2f / 3f, "2:3"),
    STANDARD(3f / 4f, "3:4"),
    SQUARE(1f, "1:1"),
    NATIVE(3f / 4f, "Native");

    /** Whether covers should use their real image proportions instead of [aspectRatio]. */
    val isNative: Boolean get() = this == NATIVE

    companion object {
        fun fromString(value: String?): BoxArtShape =
            entries.find { it.name == value } ?: STANDARD
    }
}

enum class AmbientLedColorMode(val displayName: String) {
    DOMINANT_3("Dominant Colors"),
    VIBRANT_MUTED("Vibrant & Muted"),
    HUE_FAMILIES("Hue Families");

    companion object {
        fun fromString(value: String?): AmbientLedColorMode =
            entries.find { it.name == value } ?: DOMINANT_3
    }
}

enum class DisplayRoleOverride(val displayName: String) {
    AUTO("Auto"),
    STANDARD("Standard"),
    SWAPPED("Swapped");

    /**
     * The override to record once a screen layout puts the roles at [rolesSwapped]. AUTO stays
     * AUTO; an explicit choice follows the layout, so the two never name different arrangements.
     */
    fun followingLayout(rolesSwapped: Boolean): DisplayRoleOverride =
        if (this == AUTO) AUTO else matching(rolesSwapped)

    companion object {
        fun fromString(value: String?): DisplayRoleOverride =
            entries.find { it.name == value } ?: AUTO

        fun matching(rolesSwapped: Boolean): DisplayRoleOverride =
            if (rolesSwapped) SWAPPED else STANDARD
    }
}

enum class DualScreenInputFocus(val displayName: String) {
    AUTO("Auto"),
    TOP("Top Screen"),
    BOTTOM("Bottom Screen");

    companion object {
        fun fromString(value: String?): DualScreenInputFocus =
            entries.find { it.name == value } ?: AUTO
    }
}

enum class EmulatorDisplayTarget {
    DEFAULT,
    PRESENTATION,
    PRIMARY,
    APP_SCREEN;

    companion object {
        fun fromString(value: String?): EmulatorDisplayTarget = when (value) {
            LEGACY_TOP -> DEFAULT
            LEGACY_HERO -> PRESENTATION
            LEGACY_BOTTOM, LEGACY_LIBRARY -> PRIMARY
            else -> entries.find { it.name == value } ?: DEFAULT
        }

        /**
         * The global Games target. Never [DEFAULT]: a missing or unknown token reads as
         * [PRESENTATION].
         */
        fun gamesDefaultFrom(value: String?): EmulatorDisplayTarget =
            fromString(value).takeUnless { it == DEFAULT } ?: PRESENTATION

        /**
         * The global Apps target. [DEFAULT] means the App Screen while the layout has one, else
         * the Presentation screen.
         */
        fun appsDefaultFrom(value: String?): EmulatorDisplayTarget = fromString(value)

        private const val LEGACY_TOP = "TOP"
        private const val LEGACY_BOTTOM = "BOTTOM"
        private const val LEGACY_HERO = "HERO"
        private const val LEGACY_LIBRARY = "LIBRARY"
    }
}
