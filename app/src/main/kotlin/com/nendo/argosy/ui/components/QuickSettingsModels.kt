package com.nendo.argosy.ui.components

import androidx.annotation.StringRes
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.PowerSettingsNew
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.SportsEsports
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material.icons.outlined.Group
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.material.icons.outlined.PowerSettingsNew
import androidx.compose.material.icons.outlined.Speed
import androidx.compose.material.icons.outlined.SportsEsports
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.Wifi
import androidx.compose.ui.graphics.vector.ImageVector
import com.nendo.argosy.R
import com.nendo.argosy.core.input.VirtualPadStatus
import com.nendo.argosy.data.model.GameOverlayLayout
import com.nendo.argosy.data.model.ResolvedOverlayLayout
import com.nendo.argosy.data.preferences.ControlsPreferences
import com.nendo.argosy.data.preferences.ScreenOrientationMode
import com.nendo.argosy.data.preferences.ThemeMode
import com.nendo.argosy.domain.model.RetroAccentFrom
import com.nendo.argosy.hardware.DeviceScreens
import com.nendo.argosy.hardware.FanController
import com.nendo.argosy.data.model.TuningScope
import com.nendo.argosy.hardware.PerformanceMode
import com.nendo.argosy.hardware.PowerRoute
import com.nendo.argosy.hardware.vpad.VirtualPadLayout
import com.nendo.argosy.ui.common.OverlayPageUi
import com.nendo.argosy.ui.components.activity.QuickActivityState
import com.nendo.argosy.ui.components.power.QuickOpenGame
import com.nendo.argosy.ui.components.tuning.ClockLimitRow

enum class FanMode(val value: Int, @StringRes val labelRes: Int) {
    QUIET(1, R.string.ui_quick_settings_fan_quiet),
    SMART(4, R.string.ui_quick_settings_fan_smart),
    SPORT(5, R.string.ui_quick_settings_fan_sport),
    CUSTOM(6, R.string.ui_quick_settings_fan_custom);

    companion object {
        fun fromValue(value: Int) = entries.find { it.value == value } ?: SMART
    }
}

@get:StringRes
val PerformanceMode.labelRes: Int
    get() = when (this) {
        PerformanceMode.ECO -> R.string.ui_quick_settings_performance_eco
        PerformanceMode.BALANCED -> R.string.ui_quick_settings_performance_balanced
        PerformanceMode.STREAMING -> R.string.ui_quick_settings_performance_streaming
        PerformanceMode.GAMING -> R.string.ui_quick_settings_performance_gaming
        PerformanceMode.STANDARD -> R.string.ui_quick_settings_performance_standard
        PerformanceMode.HIGH -> R.string.ui_quick_settings_performance_high
        PerformanceMode.MAX -> R.string.ui_quick_settings_performance_max
    }

val QUICK_THEME_ORDER: List<ThemeMode> = listOf(ThemeMode.LIGHT, ThemeMode.DARK, ThemeMode.SYSTEM)

@StringRes
fun ScreenOrientationMode.quickLabelRes(): Int = when (this) {
    ScreenOrientationMode.AUTO -> R.string.ui_quick_settings_orientation_auto
    ScreenOrientationMode.LANDSCAPE -> R.string.ui_quick_settings_orientation_landscape
    ScreenOrientationMode.PORTRAIT -> R.string.ui_quick_settings_orientation_portrait
}

@StringRes
fun ThemeMode.quickLabelRes(): Int = when (this) {
    ThemeMode.LIGHT -> R.string.ui_quick_settings_theme_light
    ThemeMode.DARK -> R.string.ui_quick_settings_theme_dark
    ThemeMode.SYSTEM -> R.string.ui_quick_settings_theme_system
}

data class QuickSettingsState(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val screenOrientation: ScreenOrientationMode = ScreenOrientationMode.AUTO,
    val soundEnabled: Boolean = false,
    val hapticEnabled: Boolean = true,
    val vibrationStrength: Float = ControlsPreferences.DEFAULT_HAPTIC_STRENGTH,
    val primaryColor: Int? = null,
    val accentFrom: RetroAccentFrom = RetroAccentFrom.MINE,
    val swapAB: Boolean = false,
    val swapXY: Boolean = false,
    val swapStartSelect: Boolean = false,
    val fanMode: FanMode = FanMode.SMART,
    val fanSpeed: Int = FanController.SPORT_DUTY,
    val fanSupported: Boolean = false,
    val performanceModes: List<PerformanceMode> = emptyList(),
    val performanceMode: PerformanceMode? = null,
    val refreshRates: List<Int?> = emptyList(),
    val refreshRateHz: Int? = null,
    val deviceSettingsSupported: Boolean = false,
    val deviceSettingsEnabled: Boolean = false,
    val deviceAccessNeedsRoot: Boolean = false,
    val systemVolume: Float = 1f,
    val screenBrightness: Float = 0.5f,
    val secondaryBrightness: Float? = null,
    val deviceScreens: DeviceScreens = DeviceScreens(),
    val ledAvailable: Boolean = false,
    val ledEnabled: Boolean = false,
    val ledBrightness: Float = 1f,
    val isDualScreenActive: Boolean = false,
    val isRolesSwapped: Boolean = false,
    val canSwapScreens: Boolean = true,
    val overlay: QuickOverlayUi = QuickOverlayUi(),
    val isSocialLinked: Boolean = false,
    val isSocialConnected: Boolean = false,
    val quayPassEnabled: Boolean = false,
    val hardwareStats: HardwareStatsUi? = null,
    val powerRoute: PowerRoute = PowerRoute.NONE,
    val powerSleepAvailable: Boolean = false,
    val openGames: List<QuickOpenGame> = emptyList(),
    val activity: QuickActivityState = QuickActivityState(),
    val tuning: QuickTuningUi? = null,
    val controllers: QuickControllersUi? = null
) {
    val accentFollowsGame: Boolean get() = accentFrom != RetroAccentFrom.MINE
    val hasAccent: Boolean get() = primaryColor != null || accentFollowsGame
    val deviceControlsLocked: Boolean get() = deviceSettingsSupported && !deviceSettingsEnabled
    val activityIdle: Boolean get() = activity.downloads.isEmpty() && activity.sync == null

    /**
     * The accent on screen, where [gameAccent] is the selected game's. Null is the default one.
     */
    fun accentInUse(gameAccent: Int?): Int? = gameAccent.takeIf { accentFollowsGame } ?: primaryColor
}

/**
 * The game overlay switch on the Performance page and the overlay page it opens. [gameId] is the
 * game being played, or null outside a session. [resolved] is the layout that game runs with.
 * [pageOpen] is true while the overlay page replaces the Performance rows.
 */
data class QuickOverlayUi(
    val gameId: Long? = null,
    val resolved: ResolvedOverlayLayout = ResolvedOverlayLayout(GameOverlayLayout()),
    val page: OverlayPageUi = OverlayPageUi(GameOverlayLayout()),
    val pageOpen: Boolean = false
) {
    val layout: GameOverlayLayout get() = resolved.layout
}

/**
 * One Argosy Pn seat on the Controllers page. [controllerId] is null while the seat is open;
 * [descriptor] finds the physical pad's input device for its art and battery.
 */
data class QuickSeatUi(
    val player: Int,
    val controllerId: String? = null,
    val name: String? = null,
    val descriptor: String? = null,
    val builtIn: Boolean = false
)

/**
 * The Controllers page while the gatekeeper runs: one entry per Argosy Pn, P1 first.
 */
data class QuickControllersUi(val seats: List<QuickSeatUi>)

/**
 * The Controllers page for [status]: null unless the gatekeeper runs.
 */
fun quickControllersOf(status: VirtualPadStatus): QuickControllersUi? {
    if (!status.running) return null
    return QuickControllersUi(
        (1..VirtualPadLayout.PAD_COUNT).map { player ->
            status.padOf(player)
                ?.let { QuickSeatUi(player, it.controllerId, it.name, it.descriptor, it.isBuiltIn) }
                ?: QuickSeatUi(player)
        }
    )
}

/**
 * A profile the chooser offers; [name] is null for Stock.
 */
data class QuickProfileChoice(
    val id: String,
    val name: String?,
    val cpuMaxKhz: List<Int>,
    val gpuMaxHz: Int,
    val autoTargetFps: Int? = null
)

/**
 * The running game's Auto in the panel. [targets] are the frame rates Target offers; [fps],
 * [cpuKhz] and [gpuHz] are what the loop last measured, null until it has.
 */
data class QuickAutoUi(
    val enabled: Boolean,
    val targetFps: Int,
    val targets: List<Int>,
    val holding: Boolean,
    val fps: Double?,
    val cpuKhz: List<Int?>,
    val gpuHz: Long?
)

/**
 * [profileName] is null for Stock and for settings changed by hand, which [isCustom] marks.
 * [profileId] is null when nothing is set. [choices] lists what Left, Right and the chooser offer,
 * Stock first. [scope] is null outside a game.
 */
data class QuickTuningUi(
    val profileId: String?,
    val profileName: String?,
    val isCustom: Boolean,
    val cpuLimits: List<ClockLimitRow>,
    val gpuLimit: ClockLimitRow,
    val choices: List<QuickProfileChoice>,
    val auto: QuickAutoUi? = null,
    val scope: TuningScope? = null
) {
    val autoOn: Boolean get() = auto?.enabled == true

    val pickOrder: List<String> get() = choices.map { it.id }

    val limits: List<ClockLimitRow> get() = cpuLimits + gpuLimit

    fun hasCpuGroup(groupIndex: Int): Boolean = groupIndex in cpuLimits.indices

    /**
     * The index in [limits] of the row [item] controls, or null when [item] is not a limit row this
     * device has.
     */
    fun limitRowOf(item: QuickSettingsItem): Int? = when (item) {
        is QuickSettingsItem.CpuLimit -> item.groupIndex.takeIf(::hasCpuGroup)
        QuickSettingsItem.GpuLimit -> cpuLimits.size
        else -> null
    }

    fun limitAt(item: QuickSettingsItem): ClockLimitRow? = limitRowOf(item)?.let { limits[it] }
}

/**
 * [icon] is the filled mark the rail draws for the page on show and [outlineIcon] its twin at rest.
 */
enum class QuickSettingsPage(val icon: ImageVector, val outlineIcon: ImageVector, @StringRes val titleRes: Int) {
    FRIENDS(Icons.Filled.Group, Icons.Outlined.Group, R.string.ui_quick_settings_page_friends),
    QUICK(Icons.Filled.Tune, Icons.Outlined.Tune, R.string.ui_quick_settings_title),
    ACTIVITY(Icons.Filled.History, Icons.Outlined.History, R.string.ui_quick_settings_page_activity),
    PERFORMANCE(Icons.Filled.Speed, Icons.Outlined.Speed, R.string.ui_quick_settings_page_performance),
    CONNECTIONS(Icons.Filled.Wifi, Icons.Outlined.Wifi, R.string.ui_quick_settings_page_connections),
    CONTROLLERS(Icons.Filled.SportsEsports, Icons.Outlined.SportsEsports, R.string.ui_quick_settings_page_controllers),
    MUSIC(Icons.Filled.MusicNote, Icons.Outlined.MusicNote, R.string.ui_quick_settings_page_music),
    POWER(Icons.Filled.PowerSettingsNew, Icons.Outlined.PowerSettingsNew, R.string.ui_quick_settings_page_power)
}

enum class QuickSettingsGroup(val page: QuickSettingsPage, @StringRes val titleRes: Int) {
    DISPLAY(QuickSettingsPage.QUICK, R.string.ui_quick_settings_group_display),
    SOUND(QuickSettingsPage.QUICK, R.string.ui_quick_settings_group_audio),
    CONTROLS(QuickSettingsPage.QUICK, R.string.ui_quick_settings_group_controls),
    ACTIVITY_NOW(QuickSettingsPage.ACTIVITY, R.string.ui_quick_settings_group_activity_now),
    ACTIVITY_RECENT(QuickSettingsPage.ACTIVITY, R.string.ui_quick_settings_group_activity_recent),
    PERFORMANCE(QuickSettingsPage.PERFORMANCE, R.string.ui_quick_settings_group_performance),
    LIMITS(QuickSettingsPage.PERFORMANCE, R.string.ui_quick_settings_group_limits),
    FAN(QuickSettingsPage.PERFORMANCE, R.string.ui_quick_settings_group_fan),
    OVERLAY(QuickSettingsPage.PERFORMANCE, R.string.ui_quick_settings_group_overlay),
    CONTROLLER_SEATS(QuickSettingsPage.CONTROLLERS, R.string.ui_quick_settings_group_controller_seats),
    POWER_ACTIONS(QuickSettingsPage.POWER, R.string.ui_quick_settings_group_power_actions),
    OPEN_GAMES(QuickSettingsPage.POWER, R.string.ui_quick_settings_group_open_games)
}

sealed class QuickSettingsItem(
    val key: String,
    val page: QuickSettingsPage,
    val group: QuickSettingsGroup? = null,
    val visibleWhen: (QuickSettingsState) -> Boolean = { true },
    private val needsDeviceAccess: Boolean = false
) {
    open fun isFocusable(state: QuickSettingsState): Boolean =
        !(needsDeviceAccess && state.deviceControlsLocked)

    fun isLocked(state: QuickSettingsState): Boolean = needsDeviceAccess && state.deviceControlsLocked

    class Header(val headerGroup: QuickSettingsGroup) :
        QuickSettingsItem("header_${headerGroup.name}", headerGroup.page, headerGroup) {
        override fun isFocusable(state: QuickSettingsState): Boolean = false
    }

    data object Theme : QuickSettingsItem("theme", QuickSettingsPage.QUICK, QuickSettingsGroup.DISPLAY)
    data object Accent : QuickSettingsItem("accent", QuickSettingsPage.QUICK, QuickSettingsGroup.DISPLAY)
    data object ScreenBrightness : QuickSettingsItem(
        "screenBrightness", QuickSettingsPage.QUICK, QuickSettingsGroup.DISPLAY
    )
    data object SecondScreenBrightness : QuickSettingsItem(
        "secondScreenBrightness", QuickSettingsPage.QUICK, QuickSettingsGroup.DISPLAY,
        visibleWhen = { it.isDualScreenActive && it.secondaryBrightness != null }
    )
    data object SwapDisplays : QuickSettingsItem(
        "swapDisplays", QuickSettingsPage.QUICK, QuickSettingsGroup.DISPLAY,
        visibleWhen = { it.isDualScreenActive && it.canSwapScreens }
    )
    data object ScreenOrientation : QuickSettingsItem(
        "screenOrientation", QuickSettingsPage.QUICK, QuickSettingsGroup.DISPLAY
    )
    data object Led : QuickSettingsItem(
        "led", QuickSettingsPage.QUICK, QuickSettingsGroup.DISPLAY,
        visibleWhen = { it.ledAvailable }
    )
    data object SystemVolume : QuickSettingsItem("systemVolume", QuickSettingsPage.QUICK, QuickSettingsGroup.SOUND)
    data object UISounds : QuickSettingsItem("uiSounds", QuickSettingsPage.QUICK, QuickSettingsGroup.SOUND)
    data object Haptic : QuickSettingsItem("haptic", QuickSettingsPage.QUICK, QuickSettingsGroup.CONTROLS)
    data object SwapAB : QuickSettingsItem("swapAB", QuickSettingsPage.QUICK, QuickSettingsGroup.CONTROLS)
    data object SwapXY : QuickSettingsItem("swapXY", QuickSettingsPage.QUICK, QuickSettingsGroup.CONTROLS)
    data object SwapStartSelect : QuickSettingsItem("swapStartSelect", QuickSettingsPage.QUICK, QuickSettingsGroup.CONTROLS)

    data object HardwareStats : QuickSettingsItem(
        "hardwareStats", QuickSettingsPage.PERFORMANCE,
        visibleWhen = { it.hardwareStats != null }
    ) {
        override fun isFocusable(state: QuickSettingsState): Boolean = false
    }

    data object DeviceAccess : QuickSettingsItem(
        "deviceAccess", QuickSettingsPage.PERFORMANCE,
        visibleWhen = { it.deviceControlsLocked && !it.deviceAccessNeedsRoot }
    )
    data object RootAccess : QuickSettingsItem(
        "rootAccess", QuickSettingsPage.PERFORMANCE,
        visibleWhen = { it.deviceControlsLocked && it.deviceAccessNeedsRoot }
    )
    data object TuningAppliesTo : QuickSettingsItem(
        "tuningAppliesTo", QuickSettingsPage.PERFORMANCE, QuickSettingsGroup.PERFORMANCE,
        visibleWhen = { it.deviceSettingsSupported && it.tuning?.scope != null },
        needsDeviceAccess = true
    )

    data object Profile : QuickSettingsItem(
        "profile", QuickSettingsPage.PERFORMANCE, QuickSettingsGroup.PERFORMANCE,
        visibleWhen = { it.deviceSettingsSupported && it.tuning != null },
        needsDeviceAccess = true
    )

    data object AutoTuning : QuickSettingsItem(
        "autoTuning", QuickSettingsPage.PERFORMANCE, QuickSettingsGroup.PERFORMANCE,
        visibleWhen = { it.deviceSettingsSupported && it.tuning?.auto != null },
        needsDeviceAccess = true
    )

    data object AutoTarget : QuickSettingsItem(
        "autoTarget", QuickSettingsPage.PERFORMANCE, QuickSettingsGroup.LIMITS,
        visibleWhen = { it.deviceSettingsSupported && it.tuning?.autoOn == true },
        needsDeviceAccess = true
    )

    data object AutoStatus : QuickSettingsItem(
        "autoStatus", QuickSettingsPage.PERFORMANCE, QuickSettingsGroup.LIMITS,
        visibleWhen = { it.deviceSettingsSupported && it.tuning?.autoOn == true }
    ) {
        override fun isFocusable(state: QuickSettingsState): Boolean = false
    }

    class CpuLimit(val groupIndex: Int) : QuickSettingsItem(
        "cpuLimit$groupIndex", QuickSettingsPage.PERFORMANCE, QuickSettingsGroup.LIMITS,
        visibleWhen = {
            it.tuning?.hasCpuGroup(groupIndex) == true && it.tuning.autoOn.not() && it.deviceSettingsSupported
        },
        needsDeviceAccess = true
    )

    data object GpuLimit : QuickSettingsItem(
        "gpuLimit", QuickSettingsPage.PERFORMANCE, QuickSettingsGroup.LIMITS,
        visibleWhen = { it.deviceSettingsSupported && it.tuning != null && !it.tuning.autoOn },
        needsDeviceAccess = true
    )

    data object Performance : QuickSettingsItem(
        "performance", QuickSettingsPage.PERFORMANCE, QuickSettingsGroup.PERFORMANCE,
        visibleWhen = { it.deviceSettingsSupported && it.tuning == null },
        needsDeviceAccess = true
    )
    data object Refresh : QuickSettingsItem(
        "refreshRate", QuickSettingsPage.PERFORMANCE, QuickSettingsGroup.PERFORMANCE,
        visibleWhen = { it.deviceSettingsSupported && it.refreshRates.isNotEmpty() },
        needsDeviceAccess = true
    )
    data object Fan : QuickSettingsItem(
        "fan", QuickSettingsPage.PERFORMANCE, QuickSettingsGroup.FAN,
        visibleWhen = { it.deviceSettingsSupported && it.fanSupported },
        needsDeviceAccess = true
    )
    data object FanSpeed : QuickSettingsItem(
        "fanSpeed", QuickSettingsPage.PERFORMANCE, QuickSettingsGroup.FAN,
        visibleWhen = { it.deviceSettingsSupported && it.fanSupported && it.fanMode == FanMode.CUSTOM },
        needsDeviceAccess = true
    )
    data object OverlayEnabled : QuickSettingsItem(
        "overlayEnabled", QuickSettingsPage.PERFORMANCE, QuickSettingsGroup.OVERLAY
    )

    data object OverlayCustomize : QuickSettingsItem(
        "overlayCustomize", QuickSettingsPage.PERFORMANCE, QuickSettingsGroup.OVERLAY
    )

    data object FriendsPage : QuickSettingsItem(
        "friendsPage", QuickSettingsPage.FRIENDS,
        visibleWhen = { it.isSocialLinked || it.isSocialConnected }
    )

    data object ConnectionsPage : QuickSettingsItem("connectionsPage", QuickSettingsPage.CONNECTIONS)

    class ControllerSeat(val player: Int) : QuickSettingsItem(
        "controllerSeat$player", QuickSettingsPage.CONTROLLERS, QuickSettingsGroup.CONTROLLER_SEATS,
        visibleWhen = { it.controllers != null }
    ) {
        override fun isFocusable(state: QuickSettingsState): Boolean = false
    }

    data object ControllersReseat : QuickSettingsItem(
        "controllersReseat", QuickSettingsPage.CONTROLLERS,
        visibleWhen = { it.controllers != null }
    )

    data object MusicPlayer : QuickSettingsItem("musicPlayer", QuickSettingsPage.MUSIC)

    data object ActivityDownloads : QuickSettingsItem(
        "activityDownloads", QuickSettingsPage.ACTIVITY, QuickSettingsGroup.ACTIVITY_NOW,
        visibleWhen = { it.activity.downloads.isNotEmpty() }
    )
    data object ActivitySync : QuickSettingsItem(
        "activitySync", QuickSettingsPage.ACTIVITY, QuickSettingsGroup.ACTIVITY_NOW,
        visibleWhen = { it.activity.sync != null }
    )
    data object ActivityIdle : QuickSettingsItem(
        "activityIdle", QuickSettingsPage.ACTIVITY, QuickSettingsGroup.ACTIVITY_NOW,
        visibleWhen = { it.activityIdle }
    ) {
        override fun isFocusable(state: QuickSettingsState): Boolean = false
    }
    data object ActivityRecent : QuickSettingsItem(
        "activityRecent", QuickSettingsPage.ACTIVITY, QuickSettingsGroup.ACTIVITY_RECENT
    ) {
        override fun isFocusable(state: QuickSettingsState): Boolean = false
    }

    data object PowerAccess : QuickSettingsItem(
        "powerAccess", QuickSettingsPage.POWER,
        visibleWhen = { it.powerRoute == PowerRoute.NONE }
    )
    data object PowerSleep : QuickSettingsItem(
        "powerSleep", QuickSettingsPage.POWER, QuickSettingsGroup.POWER_ACTIONS,
        visibleWhen = { it.powerSleepAvailable }
    )
    data object PowerRestart : QuickSettingsItem(
        "powerRestart", QuickSettingsPage.POWER, QuickSettingsGroup.POWER_ACTIONS,
        visibleWhen = { it.powerRoute == PowerRoute.ROOT }
    )
    data object PowerOff : QuickSettingsItem(
        "powerOff", QuickSettingsPage.POWER, QuickSettingsGroup.POWER_ACTIONS,
        visibleWhen = { it.powerRoute == PowerRoute.ROOT }
    )
    data object PowerMenu : QuickSettingsItem(
        "powerMenu", QuickSettingsPage.POWER, QuickSettingsGroup.POWER_ACTIONS,
        visibleWhen = { it.powerRoute == PowerRoute.ACCESSIBILITY }
    )
    data object OpenGames : QuickSettingsItem("openGames", QuickSettingsPage.POWER, QuickSettingsGroup.OPEN_GAMES) {
        override fun isFocusable(state: QuickSettingsState): Boolean = false
    }

    companion object {
        private val DisplayHeader = Header(QuickSettingsGroup.DISPLAY)
        private val SoundHeader = Header(QuickSettingsGroup.SOUND)
        private val ControlsHeader = Header(QuickSettingsGroup.CONTROLS)
        private val ActivityNowHeader = Header(QuickSettingsGroup.ACTIVITY_NOW)
        private val ActivityRecentHeader = Header(QuickSettingsGroup.ACTIVITY_RECENT)
        private val PerformanceHeader = Header(QuickSettingsGroup.PERFORMANCE)
        private val LimitsHeader = Header(QuickSettingsGroup.LIMITS)
        private const val MAX_CPU_GROUPS = 4
        val CpuLimits: List<CpuLimit> = List(MAX_CPU_GROUPS) { CpuLimit(it) }
        private val FanHeader = Header(QuickSettingsGroup.FAN)
        private val OverlayHeader = Header(QuickSettingsGroup.OVERLAY)
        private val ControllerSeatsHeader = Header(QuickSettingsGroup.CONTROLLER_SEATS)
        val ControllerSeats: List<ControllerSeat> = List(VirtualPadLayout.PAD_COUNT) { ControllerSeat(it + 1) }
        private val PowerActionsHeader = Header(QuickSettingsGroup.POWER_ACTIONS)
        private val OpenGamesHeader = Header(QuickSettingsGroup.OPEN_GAMES)

        val ALL: List<QuickSettingsItem>
            get() = listOf(
                FriendsPage,
                DisplayHeader, Theme, Accent, ScreenBrightness, SecondScreenBrightness, SwapDisplays, ScreenOrientation, Led,
                SoundHeader, SystemVolume, UISounds,
                ControlsHeader, Haptic, SwapAB, SwapXY, SwapStartSelect,
                ActivityNowHeader, ActivityDownloads, ActivitySync, ActivityIdle,
                ActivityRecentHeader, ActivityRecent,
                HardwareStats,
                DeviceAccess,
                RootAccess,
                PerformanceHeader, TuningAppliesTo, Profile, AutoTuning, Performance, Refresh,
                LimitsHeader, AutoTarget, AutoStatus, *CpuLimits.toTypedArray(), GpuLimit,
                FanHeader, Fan, FanSpeed,
                OverlayHeader, OverlayEnabled, OverlayCustomize,
                ConnectionsPage,
                ControllerSeatsHeader, *ControllerSeats.toTypedArray(), ControllersReseat,
                MusicPlayer,
                PowerAccess,
                PowerActionsHeader, PowerSleep, PowerRestart, PowerOff, PowerMenu,
                OpenGamesHeader, OpenGames
            )
    }
}

fun quickSettingsVisibleItems(page: QuickSettingsPage, state: QuickSettingsState): List<QuickSettingsItem> {
    val shown = QuickSettingsItem.ALL.filter { it.page == page && it.visibleWhen(state) }
    val groupsWithRows = shown.filterNot { it is QuickSettingsItem.Header }.mapNotNull { it.group }.toSet()
    return shown.filter { it !is QuickSettingsItem.Header || it.group in groupsWithRows }
}

fun quickSettingsFocusableItems(page: QuickSettingsPage, state: QuickSettingsState): List<QuickSettingsItem> =
    quickSettingsVisibleItems(page, state).filter { it.isFocusable(state) }

fun quickSettingsVisiblePages(state: QuickSettingsState): List<QuickSettingsPage> =
    QuickSettingsPage.entries.filter {
        it == QuickSettingsPage.ACTIVITY || quickSettingsFocusableItems(it, state).isNotEmpty()
    }

fun quickSettingsEffectivePage(page: QuickSettingsPage, state: QuickSettingsState): QuickSettingsPage {
    val pages = quickSettingsVisiblePages(state)
    return when {
        page in pages -> page
        QuickSettingsPage.QUICK in pages -> QuickSettingsPage.QUICK
        else -> pages.firstOrNull() ?: QuickSettingsPage.QUICK
    }
}

fun quickSettingsMaxFocusIndex(page: QuickSettingsPage, state: QuickSettingsState): Int =
    (quickSettingsFocusableItems(page, state).size - 1).coerceAtLeast(0)

fun quickSettingsItemAtFocusIndex(
    page: QuickSettingsPage,
    index: Int,
    state: QuickSettingsState
): QuickSettingsItem? = quickSettingsFocusableItems(page, state).getOrNull(index)

fun quickSettingsFocusIndexOf(item: QuickSettingsItem, state: QuickSettingsState): Int =
    quickSettingsFocusableItems(item.page, state).indexOf(item)

fun quickSettingsFocusToListIndex(page: QuickSettingsPage, focusIndex: Int, state: QuickSettingsState): Int {
    val item = quickSettingsItemAtFocusIndex(page, focusIndex, state) ?: return focusIndex
    return quickSettingsVisibleItems(page, state).indexOf(item)
}

fun quickSettingsSections(page: QuickSettingsPage, state: QuickSettingsState): List<ListSection> {
    val visible = quickSettingsVisibleItems(page, state)
    val focusable = visible.filter { it.isFocusable(state) }
    return visible.map { it.group?.name ?: it.key }.distinct().mapNotNull { section ->
        val members = visible.filter { (it.group?.name ?: it.key) == section }
        val focusableMembers = members.filter { it in focusable }
        if (focusableMembers.isEmpty()) return@mapNotNull null
        ListSection(
            listStartIndex = visible.indexOf(members.first()),
            listEndIndex = visible.indexOf(members.last()),
            focusStartIndex = focusable.indexOf(focusableMembers.first()),
            focusEndIndex = focusable.indexOf(focusableMembers.last())
        )
    }
}
