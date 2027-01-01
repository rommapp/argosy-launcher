package com.nendo.argosy.ui.components

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.AutoMode
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.Insights
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.Lightbulb
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.ViewInAr
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.ScreenRotation
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.SettingsBrightness
import androidx.compose.material.icons.filled.StayCurrentLandscape
import androidx.compose.material.icons.filled.StayCurrentPortrait
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.SportsEsports
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.Toys
import androidx.compose.material.icons.filled.Vibration
import androidx.compose.material.icons.outlined.Monitor
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.Placeable
import androidx.compose.ui.layout.SubcomposeLayout
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.coerceIn
import androidx.compose.ui.unit.dp
import com.nendo.argosy.R
import com.nendo.argosy.data.preferences.ScreenOrientationMode
import com.nendo.argosy.data.preferences.ThemeMode
import com.nendo.argosy.domain.model.RetroAccentFrom
import com.nendo.argosy.hardware.FanController
import com.nendo.argosy.ui.common.OverlayEditingEffect
import com.nendo.argosy.ui.components.tuning.ClockLimitStrings
import com.nendo.argosy.ui.components.tuning.clockLimitLabel
import com.nendo.argosy.ui.components.tuning.clockLimitValue
import com.nendo.argosy.ui.components.tuning.gpuMhz
import com.nendo.argosy.ui.components.tuning.joinCpuGhz
import java.util.Locale
import androidx.compose.ui.platform.LocalContext
import com.nendo.argosy.ui.primitives.GroupHeader
import com.nendo.argosy.ui.primitives.LocalFocusedEnumPickerToken
import com.nendo.argosy.ui.primitives.LocalValueEdit
import com.nendo.argosy.ui.primitives.Overlay
import com.nendo.argosy.ui.primitives.OverlayEdge
import com.nendo.argosy.ui.primitives.OverlayTier
import com.nendo.argosy.ui.primitives.rowPaddingHorizontal
import androidx.compose.ui.graphics.toArgb
import com.nendo.argosy.ui.theme.AccentHue
import com.nendo.argosy.ui.theme.PixelLook
import com.nendo.argosy.ui.theme.Dimens
import com.nendo.argosy.ui.theme.LocalArgosyTheme
import com.nendo.argosy.ui.theme.LocalArgosyType
import com.nendo.argosy.ui.theme.Motion
import com.nendo.argosy.ui.theme.reducedMotion
import com.nendo.argosy.ui.theme.generated.ComponentDefaults
import com.nendo.argosy.ui.util.observeTouchDown
import com.nendo.argosy.ui.util.scrollEdgeFade
import kotlin.math.roundToInt

@Composable
fun QuickSettingsPanel(
    isVisible: Boolean,
    state: QuickSettingsState,
    page: QuickSettingsPage,
    focusedIndex: Int,
    controller: QuickSettingsController,
    onOpenDeviceAccess: (() -> Unit)?,
    onOpenRoute: ((String) -> Unit)?,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    friendsPage: @Composable () -> Unit = {},
    connectionsPage: @Composable () -> Unit = {},
    musicPage: @Composable () -> Unit = {},
    footerHints: List<Pair<InputButton, String>> = emptyList(),
    onHintClick: ((InputButton) -> Unit)? = null
) {
    val reduced = reducedMotion()
    val pages = remember(state) { quickSettingsVisiblePages(state) }
    val activePage = remember(page, state) { quickSettingsEffectivePage(page, state) }
    val railFocused by controller.railFocused.collectAsState()
    val enumPickerToken by controller.enumPickerToken.collectAsState()

    val overlayPageShown = activePage == QuickSettingsPage.PERFORMANCE && state.overlay.pageOpen
    val sheetOnStart by controller.overlaySheetOnStart.collectAsState()
    val railOnStart = overlayPageShown && sheetOnStart
    OverlayEditingEffect(open = isVisible && overlayPageShown)

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val widthShare = maxWidth * ComponentDefaults.QuickPanel.maxWidthRatio
        val panelWidth by animateDpAsState(
            targetValue = widthShare.coerceIn(
                ComponentDefaults.QuickPanel.minWidthDp.dp,
                quickPanelWidthFor(activePage)
            ),
            animationSpec = if (reduced) snap() else tween(Motion.durationSlide, easing = Motion.argosyEase),
            label = "quickSettingsPanelWidth"
        )
        Overlay(
            onDismiss = onDismiss,
            visible = isVisible,
            tier = OverlayTier.Drawer,
            maxWidth = panelWidth,
            dim = !overlayPageShown,
            edge = if (railOnStart) OverlayEdge.Start else OverlayEdge.End,
            marksModalPresence = false
        ) {
            val rail: @Composable () -> Unit = {
                QuickSettingsRail(
                    pages = pages,
                    activePage = activePage,
                    focused = railFocused,
                    onPageSelect = controller::openPage,
                    onStart = railOnStart
                )
            }
            Row(modifier = Modifier.fillMaxSize()) {
                if (railOnStart) rail()
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .observeTouchDown(controller::focusRows)
                ) {
                    QuickPanelHeader(
                        title = stringResource(if (overlayPageShown) R.string.overlay_page_title else activePage.titleRes)
                    )
                    Box(modifier = Modifier.weight(1f)) {
                        CompositionLocalProvider(
                            LocalQuickPanelRowsFocused provides !railFocused,
                            LocalQuickPanelNarrow provides (widthShare < Dimens.quickPanelWidthWide),
                            LocalFocusedEnumPickerToken provides enumPickerToken
                        ) {
                            when {
                                activePage == QuickSettingsPage.FRIENDS -> friendsPage()
                                activePage == QuickSettingsPage.CONNECTIONS -> connectionsPage()
                                activePage == QuickSettingsPage.MUSIC -> musicPage()
                                overlayPageShown -> QuickOverlayPage(
                                    overlay = state.overlay,
                                    hardware = state.hardwareStats,
                                    controller = controller
                                )
                                else -> CompositionLocalProvider(LocalValueEdit provides controller.valueEdit) {
                                    QuickSettingsList(
                                        page = activePage,
                                        state = state,
                                        focusedIndex = focusedIndex,
                                        controller = controller,
                                        onDismiss = onDismiss,
                                        onOpenDeviceAccess = onOpenDeviceAccess,
                                        onOpenRoute = onOpenRoute
                                    )
                                }
                            }
                        }
                    }
                    FooterHints(hints = footerHints, onHintClick = onHintClick)
                    NavBarClearanceSpacer()
                }
                if (!railOnStart) rail()
            }
        }
    }
}

private fun quickPanelWidthFor(page: QuickSettingsPage): Dp = when (page) {
    QuickSettingsPage.MUSIC -> Dimens.quickPanelWidthMedia
    QuickSettingsPage.FRIENDS, QuickSettingsPage.QUICK, QuickSettingsPage.ACTIVITY, QuickSettingsPage.PERFORMANCE,
    QuickSettingsPage.CONNECTIONS, QuickSettingsPage.CONTROLLERS, QuickSettingsPage.POWER -> Dimens.quickPanelWidthWide
}

internal fun quickHeaderStatusWidestFirst(items: StatusBarItems): List<StatusBarItems> {
    val withoutNetwork = items.copy(network = false)
    val withoutBatteryPercent = withoutNetwork.copy(compact = true)
    val clockAlone = withoutBatteryPercent.copy(battery = false)
    return listOf(items, withoutNetwork, withoutBatteryPercent, clockAlone).distinct()
}

private const val HEADER_TITLE_SLOT = "title"

@Composable
private fun QuickPanelHeader(title: String) {
    val theme = LocalArgosyTheme.current
    val configured = LocalStatusBarItems.current
    val clusters = remember(configured) { quickHeaderStatusWidestFirst(configured) }
    SubcomposeLayout(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = Dimens.quickPanelHeaderHeight)
            .padding(horizontal = Dimens.spacingSm + rowPaddingHorizontal)
    ) { constraints ->
        val loose = constraints.copy(minWidth = 0, minHeight = 0)
        val titlePlaceable = subcompose(HEADER_TITLE_SLOT) {
            Text(
                text = title,
                style = LocalArgosyType.current.sectionTitle,
                color = theme.textPrimary,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis
            )
        }.first().measure(loose)
        val room = constraints.maxWidth - titlePlaceable.width - Dimens.spacingSm.roundToPx()
        val unbounded = Constraints(maxHeight = loose.maxHeight)
        var cluster: Placeable? = null
        for ((step, items) in clusters.withIndex()) {
            val measured = subcompose(step) {
                CompositionLocalProvider(LocalStatusBarItems provides items) {
                    SystemStatusBar(
                        contentColor = theme.textSecondary,
                        scrim = false,
                        showsRunningSlots = false,
                        showsNowPlayingLabel = false
                    )
                }
            }.firstOrNull()?.measure(unbounded)
            if (measured == null || measured.width <= room) {
                cluster = measured
                break
            }
        }
        val height = maxOf(titlePlaceable.height, cluster?.height ?: 0)
            .coerceIn(constraints.minHeight, constraints.maxHeight)
        layout(constraints.maxWidth, height) {
            titlePlaceable.placeRelative(0, (height - titlePlaceable.height) / 2)
            cluster?.let { it.placeRelative(constraints.maxWidth - it.width, (height - it.height) / 2) }
        }
    }
}

@Composable
private fun QuickSettingsList(
    page: QuickSettingsPage,
    state: QuickSettingsState,
    focusedIndex: Int,
    controller: QuickSettingsController,
    onDismiss: () -> Unit,
    onOpenDeviceAccess: (() -> Unit)?,
    onOpenRoute: ((String) -> Unit)?
) {
    val visibleItems = remember(page, state) { quickSettingsVisibleItems(page, state) }
    val focusable = remember(page, state) { quickSettingsFocusableItems(page, state) }
    val sections = remember(page, state) { quickSettingsSections(page, state) }
    val listState = key(page) { rememberLazyListState() }
    val rowsFocused = LocalQuickPanelRowsFocused.current

    SectionFocusedScroll(
        listState = listState,
        focusedIndex = focusedIndex,
        focusToListIndex = { quickSettingsFocusToListIndex(page, it, state) },
        sections = sections
    )

    LazyColumn(
        state = listState,
        modifier = Modifier
            .fillMaxSize()
            .scrollEdgeFade(listState),
        verticalArrangement = Arrangement.spacedBy(Dimens.spacingXs)
    ) {
        items(visibleItems, key = { it.key }) { item ->
            QuickSettingsItemRow(
                item = item,
                state = state,
                isFocused = rowsFocused && focusable.indexOf(item) == focusedIndex,
                controller = controller,
                onDismiss = onDismiss,
                onOpenDeviceAccess = onOpenDeviceAccess,
                onOpenRoute = onOpenRoute
            )
        }
    }
}

@Composable
private fun QuickSettingsItemRow(
    item: QuickSettingsItem,
    state: QuickSettingsState,
    isFocused: Boolean,
    controller: QuickSettingsController,
    onDismiss: () -> Unit,
    onOpenDeviceAccess: (() -> Unit)?,
    onOpenRoute: ((String) -> Unit)?
) {
    val focus = { controller.focusItem(item) }
    val enabled = !item.isLocked(state)
    when (item) {
        QuickSettingsItem.PowerAccess, QuickSettingsItem.PowerSleep, QuickSettingsItem.PowerRestart,
        QuickSettingsItem.PowerOff, QuickSettingsItem.PowerMenu, QuickSettingsItem.OpenGames ->
            QuickPowerRow(item = item, state = state, isFocused = isFocused, power = controller.power, onFocus = focus, onDismiss = onDismiss)

        QuickSettingsItem.ActivityDownloads, QuickSettingsItem.ActivitySync, QuickSettingsItem.ActivityIdle,
        QuickSettingsItem.ActivityRecent ->
            QuickActivityRow(item = item, state = state.activity, isFocused = isFocused, onFocus = focus, onOpenRoute = onOpenRoute)

        is QuickSettingsItem.Header -> GroupHeader(
            title = stringResource(item.headerGroup.titleRes),
            modifier = Modifier.quickPanelHeaderPadding(),
            ruled = true,
            inset = false
        )

        QuickSettingsItem.Theme -> QuickSegmentedRow(
            icon = when (state.themeMode) {
                ThemeMode.LIGHT -> Icons.Default.LightMode
                ThemeMode.DARK -> Icons.Default.DarkMode
                ThemeMode.SYSTEM -> Icons.Default.SettingsBrightness
            },
            label = stringResource(R.string.ui_quick_settings_theme),
            options = QUICK_THEME_ORDER.map { stringResource(it.quickLabelRes()) },
            selectedIndex = QUICK_THEME_ORDER.indexOf(state.themeMode),
            isFocused = isFocused,
            onFocus = focus,
            onSelect = { controller.setThemeMode(QUICK_THEME_ORDER[it]) },
            inline = !LocalQuickPanelNarrow.current
        )

        QuickSettingsItem.Accent -> QuickSwitchedSliderRow(
            icon = Icons.Default.Palette,
            label = stringResource(R.string.ui_quick_settings_accent),
            on = state.hasAccent,
            fraction = AccentHue.hueOf(state.accentInUse(PixelLook.gameAccent?.toArgb())) / 360f,
            valueText = when (state.accentFrom) {
                RetroAccentFrom.MINE -> ""
                RetroAccentFrom.CONSOLE -> stringResource(R.string.ui_quick_settings_accent_console)
                RetroAccentFrom.COVER -> stringResource(R.string.ui_quick_settings_accent_cover)
            },
            offText = stringResource(R.string.ui_quick_settings_accent_default),
            isFocused = isFocused,
            onFocus = focus,
            onToggle = controller::setAccentEnabled,
            onFractionChange = controller::setAccentHue,
            spectrum = AccentHue.SPECTRUM
        )

        QuickSettingsItem.ScreenBrightness -> QuickSliderRow(
            icon = Icons.Default.SettingsBrightness,
            label = quickBrightnessLabel(LocalContext.current, state, item),
            valueText = quickPercentLabel(state.screenBrightness),
            fraction = state.screenBrightness,
            isFocused = isFocused,
            onFocus = focus,
            onFractionChange = controller::setScreenBrightness
        )

        QuickSettingsItem.SecondScreenBrightness -> QuickSliderRow(
            icon = Icons.Default.SettingsBrightness,
            label = quickBrightnessLabel(LocalContext.current, state, item),
            valueText = quickPercentLabel(state.secondaryBrightness ?: 0f),
            fraction = state.secondaryBrightness ?: 0f,
            isFocused = isFocused,
            onFocus = focus,
            onFractionChange = controller::setSecondaryBrightness
        )

        QuickSettingsItem.SwapDisplays -> QuickToggleRow(
            icon = Icons.Default.SwapHoriz,
            label = stringResource(R.string.ui_quick_settings_swap_displays),
            checked = state.isRolesSwapped,
            isFocused = isFocused,
            onFocus = focus,
            onToggle = { controller.swapDisplays() }
        )

        QuickSettingsItem.ScreenOrientation -> QuickSegmentedRow(
            icon = when (state.screenOrientation) {
                ScreenOrientationMode.AUTO -> Icons.Default.ScreenRotation
                ScreenOrientationMode.LANDSCAPE -> Icons.Default.StayCurrentLandscape
                ScreenOrientationMode.PORTRAIT -> Icons.Default.StayCurrentPortrait
            },
            label = stringResource(R.string.ui_quick_settings_orientation),
            options = ScreenOrientationMode.entries.map { stringResource(it.quickLabelRes()) },
            selectedIndex = ScreenOrientationMode.entries.indexOf(state.screenOrientation),
            isFocused = isFocused,
            onFocus = focus,
            onSelect = { controller.setScreenOrientation(ScreenOrientationMode.entries[it]) },
            inline = false
        )

        QuickSettingsItem.SystemVolume -> QuickSliderRow(
            icon = if (state.systemVolume > 0f) Icons.AutoMirrored.Filled.VolumeUp else Icons.AutoMirrored.Filled.VolumeOff,
            label = stringResource(R.string.ui_quick_settings_volume),
            valueText = quickPercentLabel(state.systemVolume),
            fraction = state.systemVolume,
            isFocused = isFocused,
            onFocus = focus,
            onFractionChange = controller::setSystemVolume
        )

        QuickSettingsItem.UISounds -> QuickToggleRow(
            icon = if (state.soundEnabled) Icons.AutoMirrored.Filled.VolumeUp else Icons.AutoMirrored.Filled.VolumeOff,
            label = stringResource(R.string.ui_quick_settings_ui_sounds),
            checked = state.soundEnabled,
            isFocused = isFocused,
            onFocus = focus,
            onToggle = controller::setSoundEnabled
        )

        QuickSettingsItem.Led -> QuickSwitchedSliderRow(
            icon = Icons.Default.Lightbulb,
            label = stringResource(R.string.ui_quick_settings_led),
            on = state.ledEnabled,
            fraction = state.ledBrightness,
            valueText = quickPercentLabel(state.ledBrightness),
            isFocused = isFocused,
            onFocus = focus,
            onToggle = controller::setLedEnabled,
            onFractionChange = controller::setLedBrightness
        )

        QuickSettingsItem.Haptic -> QuickSwitchedSliderRow(
            icon = Icons.Default.Vibration,
            label = stringResource(R.string.ui_quick_settings_haptics),
            on = state.hapticEnabled,
            fraction = state.vibrationStrength,
            valueText = quickPercentLabel(state.vibrationStrength),
            isFocused = isFocused,
            onFocus = focus,
            onToggle = controller::setHapticEnabled,
            onFractionChange = controller::setVibrationStrength
        )

        QuickSettingsItem.SwapAB -> QuickToggleRow(
            icon = Icons.Default.SportsEsports,
            label = stringResource(R.string.ui_quick_settings_swap_ab),
            checked = state.swapAB,
            isFocused = isFocused,
            onFocus = focus,
            onToggle = controller::setSwapAB
        )

        QuickSettingsItem.SwapXY -> QuickToggleRow(
            icon = Icons.Default.SportsEsports,
            label = stringResource(R.string.ui_quick_settings_swap_xy),
            checked = state.swapXY,
            isFocused = isFocused,
            onFocus = focus,
            onToggle = controller::setSwapXY
        )

        QuickSettingsItem.SwapStartSelect -> QuickToggleRow(
            icon = Icons.Default.SportsEsports,
            label = stringResource(R.string.ui_quick_settings_swap_start_select),
            checked = state.swapStartSelect,
            isFocused = isFocused,
            onFocus = focus,
            onToggle = controller::setSwapStartSelect
        )

        QuickSettingsItem.HardwareStats -> state.hardwareStats?.let { HardwareStatsBlock(it) }

        QuickSettingsItem.DeviceAccess -> QuickNoticeRow(
            message = stringResource(R.string.ui_quick_settings_device_access_notice),
            actionLabel = stringResource(R.string.ui_quick_settings_device_access_allow),
            actionIcon = Icons.Default.Security,
            isFocused = isFocused,
            onAction = {
                focus()
                onOpenDeviceAccess?.invoke()
            },
            enabled = onOpenDeviceAccess != null
        )

        QuickSettingsItem.RootAccess -> QuickNoticeRow(
            message = stringResource(R.string.ui_quick_settings_root_access_notice),
            actionLabel = stringResource(R.string.ui_quick_settings_root_access_request),
            actionIcon = Icons.Default.Security,
            isFocused = isFocused,
            onAction = {
                focus()
                controller.requestRootAccess()
            }
        )

        QuickSettingsItem.TuningAppliesTo -> state.tuning?.scope?.let { scope ->
            QuickSegmentedRow(
                icon = Icons.Default.SportsEsports,
                label = stringResource(R.string.ui_quick_settings_tuning_scope),
                options = listOf(
                    scope.sharedName ?: stringResource(R.string.ui_quick_settings_tuning_scope_all),
                    stringResource(R.string.ui_quick_settings_tuning_scope_game)
                ),
                selectedIndex = if (scope.thisGame) 1 else 0,
                isFocused = isFocused,
                onFocus = focus,
                onSelect = { controller.setTuningThisGame(it == 1) },
                inline = false,
                enabled = enabled
            )
        }

        QuickSettingsItem.Profile -> state.tuning?.let { tuning ->
            QuickProfileRow(
                icon = Icons.Default.Tune,
                label = stringResource(R.string.ui_quick_settings_profile),
                valueText = tuning.profileName ?: stringResource(
                    if (tuning.isCustom) R.string.ui_quick_settings_profile_custom else R.string.ui_quick_settings_profile_stock
                ),
                detail = stringResource(R.string.ui_quick_settings_profile_autosave),
                isFocused = isFocused,
                onClick = {
                    focus()
                    controller.openProfileChooser()
                },
                enabled = enabled,
                saveLabel = if (tuning.isCustom) stringResource(R.string.ui_quick_settings_tuning_save_new) else null,
                onSave = controller::openProfileSave
            )
        }

        is QuickSettingsItem.CpuLimit -> state.tuning?.limitAt(item)?.let { limit ->
            QuickLimitRow(Icons.Default.Memory, limit, isFocused, enabled, focus) {
                controller.setLimitFraction(item, it)
            }
        }

        QuickSettingsItem.AutoTuning -> QuickToggleRow(
            icon = Icons.Default.AutoMode,
            label = stringResource(R.string.ui_quick_settings_auto),
            checked = state.tuning?.autoOn == true,
            isFocused = isFocused,
            onFocus = focus,
            onToggle = controller::setAuto,
            description = stringResource(R.string.ui_quick_settings_auto_description)
        )

        QuickSettingsItem.AutoTarget -> state.tuning?.auto?.let { auto ->
            QuickSegmentedRow(
                icon = Icons.Default.Speed,
                label = stringResource(R.string.ui_quick_settings_auto_target),
                options = auto.targets.map { stringResource(R.string.ui_quick_settings_auto_target_fps, it) },
                selectedIndex = auto.targets.indexOf(auto.targetFps),
                isFocused = isFocused,
                onFocus = focus,
                onSelect = { controller.setAutoTarget(auto.targets[it]) },
                inline = false,
                enabled = enabled,
                valueText = auto.fps?.let { stringResource(R.string.ui_quick_settings_auto_current_fps, it.roundToInt()) }
            )
        }

        QuickSettingsItem.AutoStatus -> state.tuning?.auto?.let { auto ->
            val fps = auto.fps?.roundToInt()
            QuickReadoutRow(
                icon = Icons.Default.Insights,
                label = stringResource(R.string.ui_quick_settings_auto_status),
                valueText = autoClocks(auto).orEmpty(),
                readout = when {
                    fps == null -> stringResource(R.string.ui_quick_settings_auto_waiting)
                    auto.holding -> stringResource(R.string.ui_quick_settings_auto_holding, auto.targetFps)
                    else -> stringResource(R.string.ui_quick_settings_auto_adjusting, fps)
                }
            )
        }

        QuickSettingsItem.GpuLimit -> state.tuning?.limitAt(item)?.let { limit ->
            QuickLimitRow(Icons.Default.ViewInAr, limit, isFocused, enabled, focus) {
                controller.setLimitFraction(item, it)
            }
        }

        QuickSettingsItem.Performance -> QuickSegmentedRow(
            icon = Icons.Default.Speed,
            label = stringResource(R.string.ui_quick_settings_performance_mode),
            options = state.performanceModes.map { stringResource(it.labelRes) },
            selectedIndex = state.performanceModes.indexOf(state.performanceMode),
            isFocused = isFocused,
            onFocus = focus,
            onSelect = { controller.setPerformanceMode(state.performanceModes[it]) },
            inline = false,
            enabled = enabled
        )

        QuickSettingsItem.Refresh -> QuickSegmentedRow(
            icon = Icons.Outlined.Monitor,
            label = stringResource(R.string.ui_quick_settings_refresh_rate),
            options = state.refreshRates.map { hz ->
                if (hz == null) {
                    stringResource(R.string.ui_quick_settings_refresh_auto)
                } else {
                    stringResource(R.string.ui_quick_settings_refresh_hz, hz)
                }
            },
            selectedIndex = state.refreshRates.indexOf(state.refreshRateHz),
            isFocused = isFocused,
            onFocus = focus,
            onSelect = { controller.setRefreshRate(state.refreshRates[it]) },
            inline = false,
            enabled = enabled
        )

        QuickSettingsItem.Fan -> QuickSegmentedRow(
            icon = Icons.Default.Toys,
            label = stringResource(R.string.ui_quick_settings_fan),
            options = FanMode.entries.map { stringResource(it.labelRes) },
            selectedIndex = FanMode.entries.indexOf(state.fanMode),
            isFocused = isFocused,
            onFocus = focus,
            onSelect = { controller.setFanMode(FanMode.entries[it]) },
            inline = false,
            enabled = enabled
        )

        QuickSettingsItem.FanSpeed -> QuickSliderRow(
            icon = Icons.Default.Toys,
            label = stringResource(R.string.ui_quick_settings_fan_speed),
            valueText = stringResource(
                R.string.ui_quick_settings_percent,
                (state.fanSpeed * 100f / FanController.SPORT_DUTY).roundToInt()
            ),
            fraction = fanDutyFraction(state.fanSpeed),
            isFocused = isFocused,
            onFocus = focus,
            onFractionChange = { controller.setFanSpeed(fanDutyFor(it)) },
            enabled = enabled
        )

        QuickSettingsItem.OverlayEnabled -> QuickToggleRow(
            icon = Icons.Default.Layers,
            label = stringResource(R.string.overlay_setting_enabled),
            checked = state.overlay.layout.enabled,
            isFocused = isFocused,
            onFocus = focus,
            onToggle = controller::setOverlayEnabled
        )

        QuickSettingsItem.OverlayCustomize -> QuickDetailRow(
            icon = Icons.Default.Tune,
            label = stringResource(R.string.overlay_page_customize),
            isFocused = isFocused,
            onClick = {
                focus()
                controller.openOverlayPage()
            }
        )

        is QuickSettingsItem.ControllerSeat -> state.controllers?.seats?.getOrNull(item.player - 1)?.let { seat ->
            QuickControllerSeatRow(seat)
        }

        QuickSettingsItem.ControllersReseat -> QuickDetailRow(
            icon = Icons.Default.SportsEsports,
            label = stringResource(R.string.ui_quick_settings_controllers_reseat),
            isFocused = isFocused,
            onClick = controller::requestReseat
        )

        QuickSettingsItem.FriendsPage, QuickSettingsItem.ConnectionsPage, QuickSettingsItem.MusicPlayer -> Unit
    }
}

private val QUICK_LIMIT_STRINGS = ClockLimitStrings(
    gpu = R.string.ui_quick_settings_limit_gpu,
    core = R.string.ui_quick_settings_limit_core,
    cores = R.string.ui_quick_settings_limit_cores,
    stock = R.string.ui_quick_settings_limit_stock,
    mhz = R.string.ui_quick_settings_limit_mhz,
    ghz = R.string.ui_quick_settings_limit_ghz
)

@Composable
private fun QuickLimitRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    limit: com.nendo.argosy.ui.components.tuning.ClockLimitRow,
    isFocused: Boolean,
    enabled: Boolean,
    onFocus: () -> Unit,
    onFractionChange: (Float) -> Unit
) {
    QuickSliderRow(
        icon = icon,
        label = clockLimitLabel(limit, QUICK_LIMIT_STRINGS),
        valueText = clockLimitValue(limit, QUICK_LIMIT_STRINGS),
        fraction = limit.fraction,
        isFocused = isFocused,
        onFocus = onFocus,
        onFractionChange = onFractionChange,
        enabled = enabled,
        locked = limit.steps.size <= 1
    )
}

private fun fanDutyFraction(duty: Int): Float =
    (duty - FanController.CUSTOM_DUTY_MIN).toFloat() /
        (FanController.CUSTOM_DUTY_MAX - FanController.CUSTOM_DUTY_MIN)

@Composable
private fun autoClocks(auto: QuickAutoUi): String? {
    val gpu = auto.gpuHz ?: return null
    val cpu = auto.cpuKhz.filterNotNull().takeIf { it.isNotEmpty() } ?: return null
    return stringResource(
        R.string.ui_quick_settings_tuning_summary,
        joinCpuGhz(LocalContext.current.resources, cpu, Locale.getDefault()),
        gpuMhz(gpu.toInt())
    )
}

private fun fanDutyFor(fraction: Float): Int {
    val span = FanController.CUSTOM_DUTY_MAX - FanController.CUSTOM_DUTY_MIN
    val steps = (fraction.coerceIn(0f, 1f) * span / FanController.CUSTOM_DUTY_STEP).roundToInt()
    return FanController.CUSTOM_DUTY_MIN + steps * FanController.CUSTOM_DUTY_STEP
}
