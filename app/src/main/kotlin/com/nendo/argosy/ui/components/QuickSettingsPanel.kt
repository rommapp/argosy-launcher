package com.nendo.argosy.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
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
import androidx.compose.material.icons.filled.SettingsBrightness
import androidx.compose.material.icons.filled.StayCurrentLandscape
import androidx.compose.material.icons.filled.StayCurrentPortrait
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.SportsEsports
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.Toys
import androidx.compose.material.icons.filled.Vibration
import androidx.compose.material.icons.outlined.Monitor
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import com.nendo.argosy.R
import com.nendo.argosy.data.preferences.ScreenOrientationMode
import com.nendo.argosy.data.preferences.ThemeMode
import com.nendo.argosy.hardware.FanController
import com.nendo.argosy.ui.components.tuning.ClockLimitStrings
import com.nendo.argosy.ui.components.tuning.clockLimitLabel
import com.nendo.argosy.ui.components.tuning.clockLimitValue
import com.nendo.argosy.ui.components.tuning.gpuMhz
import com.nendo.argosy.ui.components.tuning.joinCpuGhz
import java.util.Locale
import androidx.compose.ui.platform.LocalContext
import com.nendo.argosy.ui.primitives.FocusIndicators
import com.nendo.argosy.ui.primitives.InputGlyph
import com.nendo.argosy.ui.primitives.argosyFocusIndicators
import com.nendo.argosy.ui.theme.AccentHue
import com.nendo.argosy.ui.theme.Dimens
import com.nendo.argosy.ui.theme.LocalArgosyTheme
import com.nendo.argosy.ui.theme.Motion
import com.nendo.argosy.ui.theme.SurfaceRole
import com.nendo.argosy.ui.theme.reducedMotion
import com.nendo.argosy.ui.theme.generated.ComponentDefaults
import com.nendo.argosy.ui.util.clickableNoFocus
import kotlin.math.roundToInt

private const val WIDE_PAGE_MAX_SCREEN_FRACTION = 0.65f
private val RailActiveIndicator = FocusIndicators(stripe = true)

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
    val theme = LocalArgosyTheme.current
    val reduced = reducedMotion()
    val pages = remember(state) { quickSettingsVisiblePages(state) }
    val activePage = remember(page, state) { quickSettingsEffectivePage(page, state) }

    val phase = if (reduced) 0 else Motion.durationSlide
    val scrim = materialDim(
        if (theme.isDark) {
            Color.Black.copy(alpha = ComponentDefaults.Launcher.overlayDarkAlpha)
        } else {
            Color.White.copy(alpha = ComponentDefaults.Launcher.overlayLightAlpha)
        }
    )
    val scrimFade by animateFloatAsState(
        targetValue = if (isVisible) 1f else 0f,
        animationSpec = if (isVisible) tween(phase) else tween(phase, delayMillis = phase),
        label = "quickSettingsScrimFade"
    )
    Scrim(
        color = scrim.copy(alpha = scrim.alpha * scrimFade),
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.CenterEnd
    ) {
        AnimatedVisibility(
            visible = isVisible,
            enter = fadeIn(tween(phase)),
            exit = fadeOut(tween(phase, delayMillis = phase))
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clickableNoFocus(onClick = onDismiss)
            )
        }

        val panelWidth by animateDpAsState(
            targetValue = quickPanelWidthFor(activePage),
            animationSpec = if (reduced) snap() else tween(Motion.durationSlide, easing = Motion.argosyEase),
            label = "quickSettingsPanelWidth"
        )
        AnimatedVisibility(
            visible = isVisible,
            enter = slideInHorizontally(tween(phase, easing = Motion.argosyEase)) { it },
            exit = slideOutHorizontally(tween(phase, delayMillis = phase, easing = Motion.argosyEase)) { it }
        ) {
            Row(
                modifier = Modifier
                    .fillMaxHeight()
                    .surfaceMaterial(SurfaceRole.PANEL, base = theme.surfaceBase)
            ) {
                Column(
                    modifier = Modifier
                        .animateEnterExit(
                            enter = expandHorizontally(
                                animationSpec = tween(phase, delayMillis = phase, easing = Motion.argosyEase),
                                expandFrom = Alignment.End
                            ),
                            exit = shrinkHorizontally(
                                animationSpec = tween(phase, easing = Motion.argosyEase),
                                shrinkTowards = Alignment.End
                            )
                        )
                        .width(panelWidth - Dimens.quickPanelRailWidth)
                        .fillMaxHeight()
                ) {
                    QuickPanelHeader(title = stringResource(activePage.titleRes))
                    Box(modifier = Modifier.weight(1f)) {
                        when (activePage) {
                            QuickSettingsPage.FRIENDS -> friendsPage()
                            QuickSettingsPage.CONNECTIONS -> connectionsPage()
                            QuickSettingsPage.MUSIC -> musicPage()
                            else -> QuickSettingsList(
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
                    FooterHints(hints = footerHints, onHintClick = onHintClick)
                    FooterSpacer()
                }
                QuickSettingsRail(
                    pages = pages,
                    activePage = activePage,
                    onPageSelect = controller::selectPage
                )
            }
        }
    }
}

@Composable
private fun quickPanelWidthFor(page: QuickSettingsPage): Dp {
    val cap = LocalConfiguration.current.screenWidthDp.dp * WIDE_PAGE_MAX_SCREEN_FRACTION
    val width = when (page) {
        QuickSettingsPage.MUSIC -> Dimens.quickPanelWidthMedia
        QuickSettingsPage.FRIENDS, QuickSettingsPage.QUICK, QuickSettingsPage.ACTIVITY, QuickSettingsPage.PERFORMANCE,
        QuickSettingsPage.CONNECTIONS, QuickSettingsPage.POWER -> Dimens.quickPanelWidthWide
    }
    return min(width, cap)
}

@Composable
private fun QuickPanelHeader(title: String) {
    val theme = LocalArgosyTheme.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = Dimens.quickPanelHeaderHeight)
            .padding(horizontal = Dimens.spacingMd),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            color = theme.textPrimary,
            maxLines = 1,
            softWrap = false,
            modifier = Modifier.weight(1f)
        )
        SystemStatusBar(
            contentColor = theme.textDim,
            scrim = false,
            showsRunningSlots = false,
            showsNowPlayingLabel = false
        )
    }
}

@Composable
private fun QuickSettingsRail(
    pages: List<QuickSettingsPage>,
    activePage: QuickSettingsPage,
    onPageSelect: (QuickSettingsPage) -> Unit
) {
    val theme = LocalArgosyTheme.current
    Column(
        modifier = Modifier
            .width(Dimens.quickPanelRailWidth)
            .fillMaxHeight()
            .background(materialColor(SurfaceRole.PANEL, theme.surfaceRaised))
            .padding(vertical = Dimens.spacingSm),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        pages.forEach { page ->
            key(page) {
                QuickSettingsRailItem(
                    page = page,
                    isActive = page == activePage,
                    onClick = { onPageSelect(page) }
                )
            }
        }
        if (pages.size > 1) {
            Spacer(modifier = Modifier.weight(1f))
            PagingHint()
        }
    }
}

@Composable
private fun PagingHint() {
    val mute = LocalArgosyTheme.current.textMute
    val strokeWidth = Dimens.borderThin
    Box(
        modifier = Modifier
            .size(Dimens.quickPanelRailWidth - Dimens.spacingSm)
            .drawBehind {
                val inset = size.width * PAGING_SLASH_INSET
                drawLine(
                    color = mute,
                    start = Offset(size.width - inset, inset),
                    end = Offset(inset, size.height - inset),
                    strokeWidth = strokeWidth.toPx()
                )
            }
    ) {
        InputGlyph(button = InputButton.LB, tint = mute, size = Dimens.iconMd, modifier = Modifier.align(Alignment.TopStart))
        InputGlyph(button = InputButton.RB, tint = mute, size = Dimens.iconMd, modifier = Modifier.align(Alignment.BottomEnd))
    }
}

private const val PAGING_SLASH_INSET = 0.3f

@Composable
private fun QuickSettingsRailItem(
    page: QuickSettingsPage,
    isActive: Boolean,
    onClick: () -> Unit
) {
    val theme = LocalArgosyTheme.current
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(Dimens.quickPanelRailWidth)
            .argosyFocusIndicators(focused = false, selected = isActive, indicators = RailActiveIndicator)
            .clickableNoFocus(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = page.icon,
            contentDescription = stringResource(page.titleRes),
            tint = if (isActive) theme.accentInk else theme.textDim,
            modifier = Modifier.size(Dimens.iconMd)
        )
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

    SectionFocusedScroll(
        listState = listState,
        focusedIndex = focusedIndex,
        focusToListIndex = { quickSettingsFocusToListIndex(page, it, state) },
        sections = sections
    )

    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.Top
    ) {
        items(visibleItems, key = { it.key }) { item ->
            QuickSettingsItemRow(
                item = item,
                state = state,
                isFocused = focusable.indexOf(item) == focusedIndex,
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

        is QuickSettingsItem.Header -> QuickSectionHeader(title = stringResource(item.headerGroup.titleRes))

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
            inline = true
        )

        QuickSettingsItem.Accent -> QuickSwitchedSliderRow(
            icon = Icons.Default.Palette,
            label = stringResource(R.string.ui_quick_settings_accent),
            on = state.primaryColor != null,
            fraction = AccentHue.hueOf(state.primaryColor) / 360f,
            valueText = "",
            offText = stringResource(R.string.ui_quick_settings_accent_default),
            isFocused = isFocused,
            onFocus = focus,
            onToggle = controller::setAccentEnabled,
            onFractionChange = controller::setAccentHue
        )

        QuickSettingsItem.ScreenBrightness -> QuickSliderRow(
            icon = Icons.Default.SettingsBrightness,
            label = brightnessLabel(state, physicalPrimary = true),
            valueText = quickPercentLabel(state.screenBrightness),
            fraction = state.screenBrightness,
            isFocused = isFocused,
            onFocus = focus,
            onFractionChange = controller::setScreenBrightness
        )

        QuickSettingsItem.SecondScreenBrightness -> QuickSliderRow(
            icon = Icons.Default.SettingsBrightness,
            label = brightnessLabel(state, physicalPrimary = false),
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
            isFocused = isFocused,
            onAction = {
                focus()
                controller.requestRootAccess()
            }
        )

        QuickSettingsItem.Profile -> state.tuning?.let { tuning ->
            QuickProfileRow(
                icon = Icons.Default.Tune,
                label = stringResource(R.string.ui_quick_settings_profile),
                valueText = tuning.profileName ?: stringResource(R.string.ui_quick_settings_profile_stock),
                detail = stringResource(
                    if (tuning.edited) R.string.ui_quick_settings_profile_edited else tuning.source.labelRes
                ),
                detailAccent = tuning.edited,
                isFocused = isFocused,
                onClick = {
                    focus()
                    controller.openProfileChooser()
                },
                enabled = enabled,
                saveLabel = if (tuning.edited) stringResource(R.string.ui_quick_settings_tuning_save_chip) else null,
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

        QuickSettingsItem.HudOverlay -> QuickToggleRow(
            icon = Icons.Default.Layers,
            label = stringResource(R.string.ui_quick_settings_hud),
            checked = state.hudEnabled,
            isFocused = isFocused,
            onFocus = focus,
            onToggle = controller::setHudEnabled,
            description = stringResource(R.string.ui_quick_settings_hud_description)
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

@Composable
private fun brightnessLabel(state: QuickSettingsState, physicalPrimary: Boolean): String {
    if (!state.isDualScreenActive) return stringResource(R.string.ui_quick_settings_brightness)
    val isMain = physicalPrimary != state.isRolesSwapped
    return stringResource(
        if (isMain) R.string.ui_quick_settings_brightness_main else R.string.ui_quick_settings_brightness_second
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
