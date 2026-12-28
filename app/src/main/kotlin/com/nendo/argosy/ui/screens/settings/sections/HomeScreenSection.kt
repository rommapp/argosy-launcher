package com.nendo.argosy.ui.screens.settings.sections

import android.content.Context
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewModelScope
import com.nendo.argosy.DualScreenManagerHolder
import com.nendo.argosy.R
import com.nendo.argosy.core.input.SoundType
import com.nendo.argosy.data.preferences.HomeBackground
import com.nendo.argosy.data.preferences.NewBadgePlacement
import com.nendo.argosy.data.preferences.RecentNewGamesLimit
import com.nendo.argosy.data.preferences.VideoWallpaperDim
import com.nendo.argosy.data.preferences.VideoWallpaperStyle
import com.nendo.argosy.domain.model.HomeColumnTheme
import com.nendo.argosy.domain.model.HomeLayoutKind
import com.nendo.argosy.ui.common.labelRes
import com.nendo.argosy.ui.common.settingTitleRes
import com.nendo.argosy.ui.components.HomeLayoutPreview
import com.nendo.argosy.ui.components.HomeLayoutSelectorRow
import com.nendo.argosy.ui.components.HomeLayoutSettingField
import com.nendo.argosy.ui.components.HomeLayoutSettingRow
import com.nendo.argosy.ui.components.homeLayoutFieldsFor
import com.nendo.argosy.ui.components.homeRailFields
import com.nendo.argosy.ui.components.isHomeLayoutFieldAtBound
import com.nendo.argosy.ui.components.isHomeLayoutFieldShown
import com.nendo.argosy.ui.components.isToggle
import com.nendo.argosy.ui.components.titleRes
import com.nendo.argosy.ui.components.toggleHomeLayoutField
import com.nendo.argosy.ui.dualscreen.PresentOnCompanion
import com.nendo.argosy.ui.dualscreen.PresentationSlot
import com.nendo.argosy.ui.dualscreen.SlotOwner
import com.nendo.argosy.ui.input.InputResult
import com.nendo.argosy.ui.input.stepOption
import com.nendo.argosy.ui.screens.home.playsHomeVideo
import com.nendo.argosy.ui.screens.settings.DisplayState
import com.nendo.argosy.ui.screens.settings.SettingsInputHandler
import com.nendo.argosy.ui.screens.settings.SettingsUiState
import com.nendo.argosy.ui.screens.settings.SettingsViewModel
import com.nendo.argosy.ui.screens.settings.components.SettingsSectionPane
import com.nendo.argosy.ui.screens.settings.delegates.DisplaySettingsDelegate
import com.nendo.argosy.ui.screens.settings.menu.SettingsGroup
import com.nendo.argosy.ui.screens.settings.menu.SettingsItem
import com.nendo.argosy.ui.screens.settings.menu.SettingsRow
import com.nendo.argosy.ui.screens.settings.menu.SettingsRowText
import com.nendo.argosy.ui.screens.settings.menu.SettingsSectionList
import com.nendo.argosy.ui.screens.settings.menu.resourceLabel
import com.nendo.argosy.ui.screens.settings.routeAdjustBackgroundOpacity
import com.nendo.argosy.ui.screens.settings.routeAdjustBackgroundSaturation
import com.nendo.argosy.ui.screens.settings.routeAdjustHomeArtBlur
import com.nendo.argosy.ui.screens.settings.routeAdjustHomeLayoutField
import com.nendo.argosy.ui.theme.generated.ComponentDefaults
import com.nendo.argosy.ui.theme.isShortScreen

internal val homeScreenSettings = SettingsSectionList(
    groups = listOf(
        SettingsGroup(
            key = "layout",
            titleRes = R.string.settings_home_screen_section_layout,
            items = listOf(
                SettingsItem.Display(key = "layoutPreview") { uiState -> LayoutPreview(uiState.display) },
                layoutSelectorRow(),
                SettingsRow.Action(
                    key = "editHome",
                    labelRes = R.string.settings_home_screen_edit_home_title,
                    icon = Icons.Outlined.Edit,
                    perform = { it.openHomeEditor() },
                    subtitle = { stringResource(R.string.settings_home_screen_edit_home_subtitle) },
                    focusesOnTap = true,
                    confirmResult = InputResult.handled(SoundType.SELECT),
                    visibleWhen = { it.display.homeLayout.selected == HomeLayoutKind.CUSTOM_GRID }
                ),
                SettingsRow.Choice(
                    key = "homeBoxArt",
                    labelRes = R.string.settings_home_screen_box_art_title,
                    options = listOf(false, true),
                    optionLabelRes = ::boxArtLabelRes,
                    current = { it.display.homeLayout.boxArt3d },
                    change = { vm, enabled -> vm.setHomeBoxArt3d(enabled) },
                    subtitle = { stringResource(R.string.settings_home_screen_box_art_subtitle) },
                    visibleWhen = { it.display.box3dCapableGames > 0 || it.display.homeLayout.boxArt3d }
                )
            ) + layoutFieldRows()
        ),
        SettingsGroup(
            key = "content",
            titleRes = R.string.settings_home_screen_section_content,
            items = listOf(
                SettingsRow.Toggle(
                    key = "installedOnly",
                    labelRes = R.string.settings_home_screen_installed_only_title,
                    isOn = { it.display.installedOnlyHome },
                    change = { vm, on -> vm.displayDelegate.setInstalledOnlyHome(vm.viewModelScope, on) },
                    visibleWhen = { it.display.homeLayout.selected != HomeLayoutKind.CUSTOM_GRID }
                ),
                SettingsRow.ListChoice(
                    key = "recentNewGames",
                    labelRes = R.string.settings_home_screen_recent_new_games_title,
                    options = { RecentNewGamesLimit.STEPS },
                    optionLabel = ::recentNewGamesLabel,
                    current = { it.display.recentNewGamesLimit },
                    step = { vm, places -> vm.displayDelegate.cycleRecentNewGamesLimit(vm.viewModelScope, places) },
                    subtitle = { stringResource(R.string.settings_home_screen_recent_new_games_subtitle) },
                    visibleWhen = { offersRecentNewGames(it.display) }
                ),
                SettingsRow.Choice(
                    key = "newBadge",
                    labelRes = R.string.settings_home_screen_new_badge_title,
                    options = NewBadgePlacement.entries,
                    optionLabelRes = ::newBadgePlacementLabelRes,
                    current = { it.display.newBadgePlacement },
                    change = { vm, placement ->
                        vm.displayDelegate.setNewBadgePlacement(vm.viewModelScope, placement)
                    },
                    visibleWhen = { it.display.homeLayout.selected == HomeLayoutKind.CAROUSEL }
                )
            ) + homeRailFields().map { field ->
                layoutFieldRow(field) { showsRail(it.display.homeLayout.selected, field) }
            }
        ),
        SettingsGroup(
            key = "background",
            titleRes = R.string.settings_home_screen_section_background,
            items = listOf(
                SettingsRow.Choice(
                    key = "homeBackground",
                    labelRes = R.string.settings_home_screen_background_title,
                    options = HomeBackground.entries,
                    optionLabelRes = ::homeBackgroundLabelRes,
                    current = { it.display.homeBackground },
                    change = { vm, background ->
                        vm.displayDelegate.setHomeBackground(vm.viewModelScope, background)
                    },
                    keywordsRes = R.string.settings_search_keywords_home_background,
                    visibleWhen = { drawsBackgroundArt(it.display) }
                ),
                SettingsRow.Action(
                    key = "customImage",
                    labelRes = R.string.settings_home_screen_custom_image_title,
                    icon = Icons.Outlined.PhotoLibrary,
                    perform = { vm -> vm.displayDelegate.openBackgroundPicker(vm.viewModelScope) },
                    subtitle = { uiState ->
                        stringResource(
                            if (uiState.display.customBackgroundPath != null) {
                                R.string.settings_home_screen_custom_image_subtitle_set
                            } else {
                                R.string.settings_home_screen_custom_image_subtitle_empty
                            }
                        )
                    },
                    visibleWhen = {
                        drawsBackgroundArt(it.display) && it.display.homeBackground == HomeBackground.CUSTOM_IMAGE
                    }
                ),
                artLayerSlider(
                    key = "blur",
                    labelRes = R.string.settings_home_screen_blur_title,
                    percent = { it.homeArtBlur },
                    change = ::routeAdjustHomeArtBlur
                ),
                artLayerSlider(
                    key = "saturation",
                    labelRes = R.string.settings_home_screen_saturation_title,
                    percent = { it.backgroundSaturation },
                    change = ::routeAdjustBackgroundSaturation
                ),
                artLayerSlider(
                    key = "opacity",
                    labelRes = R.string.settings_home_screen_opacity_title,
                    percent = { it.backgroundOpacity },
                    change = ::routeAdjustBackgroundOpacity,
                    subtitle = { stringResource(R.string.settings_home_screen_opacity_subtitle) }
                )
            )
        ),
        SettingsGroup(
            key = "video",
            titleRes = R.string.settings_home_screen_section_video,
            items = listOf(
                SettingsRow.Toggle(
                    key = "videoWallpaper",
                    labelRes = R.string.settings_home_screen_video_wallpaper_title,
                    isOn = { it.display.videoWallpaperEnabled },
                    change = { vm, on -> vm.displayDelegate.setVideoWallpaperEnabled(vm.viewModelScope, on) },
                    visibleWhen = { playsVideo(it.display) }
                ),
                SettingsRow.ListChoice(
                    key = "videoDelay",
                    labelRes = R.string.settings_home_screen_video_delay_title,
                    options = { DisplaySettingsDelegate.VIDEO_DELAY_SECONDS },
                    optionLabel = ::videoDelayLabel,
                    current = { it.display.videoWallpaperDelaySeconds },
                    step = { vm, places -> vm.displayDelegate.cycleVideoWallpaperDelay(vm.viewModelScope, places) },
                    visibleWhen = { it.display.videoWallpaperEnabled && playsVideo(it.display) }
                ),
                SettingsRow.Toggle(
                    key = "videoMuted",
                    labelRes = R.string.settings_home_screen_video_muted_title,
                    isOn = { it.display.videoWallpaperMuted },
                    change = { vm, on -> vm.displayDelegate.setVideoWallpaperMuted(vm.viewModelScope, on) },
                    visibleWhen = { it.display.videoWallpaperEnabled && playsVideo(it.display) }
                ),
                SettingsRow.Choice(
                    key = "videoStyle",
                    labelRes = R.string.settings_home_screen_video_style_title,
                    options = VideoWallpaperStyle.entries,
                    optionLabelRes = { it.labelRes },
                    current = { it.display.videoWallpaperStyle },
                    change = { vm, style -> vm.displayDelegate.setVideoWallpaperStyle(vm.viewModelScope, style) },
                    visibleWhen = { it.display.videoWallpaperEnabled && playsHomeScreenVideo(it.display) }
                ),
                SettingsRow.Choice(
                    key = "videoDim",
                    labelRes = R.string.settings_home_screen_video_dim_title,
                    options = VideoWallpaperDim.entries,
                    optionLabelRes = { it.labelRes },
                    current = { it.display.videoWallpaperDim },
                    change = { vm, dim -> vm.displayDelegate.setVideoWallpaperDim(vm.viewModelScope, dim) },
                    visibleWhen = {
                        it.display.videoWallpaperEnabled && playsHomeScreenVideo(it.display) &&
                            it.display.videoWallpaperStyle == VideoWallpaperStyle.BEHIND_MENU
                    }
                )
            )
        )
    )
)

@Composable
fun HomeScreenSection(uiState: SettingsUiState, viewModel: SettingsViewModel) {
    if (companionShowsPreview()) {
        PresentOnCompanion(
            owner = SlotOwner("settings.homeScreen"),
            slot = PresentationSlot.HomeLayoutPreview(uiState.display.homeLayout)
        )
    }
    SettingsSectionPane(homeScreenSettings, uiState, viewModel)
}

@Composable
private fun companionShowsPreview(): Boolean =
    DualScreenManagerHolder.instance?.isCompanionActive?.collectAsState()?.value == true

@Composable
private fun LayoutPreview(display: DisplayState) {
    if (companionShowsPreview()) return
    val preview = ComponentDefaults.HomeLayoutPreview
    val maxHeight = if (isShortScreen()) {
        LocalConfiguration.current.screenHeightDp.dp * preview.shortScreenHeightRatio
    } else {
        preview.maxHeightDp.dp
    }
    Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        HomeLayoutPreview(
            settings = display.homeLayout,
            gridDensity = display.gridDensity,
            modifier = Modifier.heightIn(max = maxHeight)
        )
    }
}

private fun layoutSelectorRow() = SettingsRow.Custom(
    key = "layoutSelector",
    labelRes = R.string.settings_search_label_home_layout_selector,
    onConfirm = { _, _ -> InputResult.handled(SoundType.SILENT) },
    onAdjust = { vm, state, direction ->
        val layout = state.display.homeLayout
        stepOption(layout.offeredKinds, layout.selected, direction) { vm.setHomeLayout(layout.choosing(it)) }
    },
    content = { uiState, viewModel, isFocused, focusIndex ->
        val layout = uiState.display.homeLayout
        HomeLayoutSelectorRow(
            settings = layout,
            isFocused = isFocused,
            onSelect = { kind ->
                viewModel.setFocusIndex(focusIndex)
                viewModel.setHomeLayout(layout.choosing(kind))
            }
        )
    }
)

private fun layoutFieldRows(): List<SettingsRow> = HomeLayoutKind.entries
    .flatMap { homeLayoutFieldsFor(it) }
    .distinct()
    .flatMap { field ->
        val row = layoutFieldRow(field) { isHomeLayoutFieldShown(it.display.homeLayout, field) }
        if (field == HomeLayoutSettingField.COLUMNS_PLATFORMS) listOf(columnsRow(), row) else listOf(row)
    }

private fun columnsRow() = SettingsRow.CheckList<HomeColumnTheme>(
    key = "homeColumns",
    labelRes = R.string.settings_home_screen_columns_title,
    options = { HomeColumnTheme.entries },
    optionLabel = resourceLabel { it.settingTitleRes },
    isOn = { state, theme -> state.display.homeLayout.columns.showsTheme(theme) },
    toggle = { vm, theme ->
        val layout = vm.uiState.value.display.homeLayout
        val columns = layout.columns
        vm.setHomeLayout(layout.copy(columns = columns.withTheme(theme, shown = !columns.showsTheme(theme))))
    },
    optionNamesRes = HomeColumnTheme.entries.map { it.settingTitleRes },
    visibleWhen = { it.display.homeLayout.selected == HomeLayoutKind.COLUMNS }
)

private fun layoutFieldRow(
    field: HomeLayoutSettingField,
    visibleWhen: (SettingsUiState) -> Boolean
) = SettingsRow.Custom(
    key = "layoutField_${field.name}",
    labelRes = field.titleRes,
    visibleWhen = visibleWhen,
    onConfirm = { vm, state ->
        val layout = state.display.homeLayout
        val toggled = toggleHomeLayoutField(layout, field)
        if (toggled == layout) {
            InputResult.handled(SoundType.SILENT)
        } else {
            vm.setHomeLayout(toggled)
            InputResult.handled(SoundType.TOGGLE)
        }
    },
    onAdjust = { vm, state, direction ->
        when {
            field.isToggle -> InputResult.UNHANDLED
            isHomeLayoutFieldAtBound(state.display.homeLayout, field, direction) ->
                InputResult.handled(SoundType.BOUNDARY)
            else -> {
                routeAdjustHomeLayoutField(vm, field, direction)
                InputResult.HANDLED
            }
        }
    },
    content = { uiState, viewModel, isFocused, focusIndex ->
        val layout = uiState.display.homeLayout
        HomeLayoutSettingRow(
            settings = layout,
            field = field,
            isFocused = isFocused,
            onAdjust = { direction ->
                viewModel.setFocusIndex(focusIndex)
                routeAdjustHomeLayoutField(viewModel, field, direction)
            },
            onToggle = {
                viewModel.setFocusIndex(focusIndex)
                viewModel.setHomeLayout(toggleHomeLayoutField(layout, field))
            }
        )
    }
)

private fun artLayerSlider(
    key: String,
    @StringRes labelRes: Int,
    percent: (DisplayState) -> Int,
    change: (SettingsViewModel, Int) -> Unit,
    subtitle: SettingsRowText? = null
) = SettingsRow.Slider(
    key = key,
    labelRes = labelRes,
    value = { percent(it.display) },
    range = 0..100,
    stepSize = SettingsInputHandler.SLIDER_STEP,
    change = change,
    suffix = "%",
    subtitle = subtitle,
    visibleWhen = { drawsBackgroundArt(it.display) && it.display.homeBackground != HomeBackground.BACKDROP }
)

private fun drawsBackgroundArt(display: DisplayState): Boolean = when (display.homeLayout.selected) {
    HomeLayoutKind.CAROUSEL, HomeLayoutKind.AUTO_GRID -> true
    HomeLayoutKind.CUSTOM_GRID, HomeLayoutKind.COLUMNS -> false
}

private fun offersRecentNewGames(display: DisplayState): Boolean = when (display.homeLayout.selected) {
    HomeLayoutKind.CAROUSEL, HomeLayoutKind.AUTO_GRID -> true
    HomeLayoutKind.CUSTOM_GRID, HomeLayoutKind.COLUMNS -> false
}

private fun showsRail(kind: HomeLayoutKind, field: HomeLayoutSettingField): Boolean = when (kind) {
    HomeLayoutKind.CAROUSEL, HomeLayoutKind.AUTO_GRID -> true
    HomeLayoutKind.CUSTOM_GRID -> false
    HomeLayoutKind.COLUMNS -> field != HomeLayoutSettingField.RAIL_MEDIA_LIBRARIES &&
        field != HomeLayoutSettingField.RAIL_RECOMMENDATIONS
}

private fun playsHomeScreenVideo(display: DisplayState): Boolean = playsHomeVideo(display.homeLayout.selected)

private fun playsVideo(display: DisplayState): Boolean =
    playsHomeScreenVideo(display) ||
        (display.dualScreenEnabled && display.hasSecondaryDisplay && !display.secondaryDisplayUnsupported)

@StringRes
private fun boxArtLabelRes(is3d: Boolean): Int =
    if (is3d) R.string.settings_home_screen_box_art_option_3d else R.string.settings_home_screen_box_art_option_2d

@StringRes
private fun homeBackgroundLabelRes(background: HomeBackground): Int = when (background) {
    HomeBackground.BACKDROP -> R.string.settings_home_screen_background_mode_backdrop
    HomeBackground.GAME_ART -> R.string.settings_home_screen_background_mode_game_art
    HomeBackground.CUSTOM_IMAGE -> R.string.settings_home_screen_background_mode_custom_image
}

@StringRes
private fun newBadgePlacementLabelRes(placement: NewBadgePlacement): Int = when (placement) {
    NewBadgePlacement.RIGHT -> R.string.settings_home_screen_new_badge_option_right
    NewBadgePlacement.LEFT -> R.string.settings_home_screen_new_badge_option_left
    NewBadgePlacement.HIDDEN -> R.string.settings_home_screen_new_badge_option_hidden
}

private fun videoDelayLabel(context: Context, seconds: Int): String =
    if (seconds == 0) {
        context.getString(R.string.settings_home_screen_video_delay_instant)
    } else {
        context.resources.getQuantityString(
            R.plurals.settings_home_screen_video_delay_seconds,
            seconds,
            seconds
        )
    }

private fun recentNewGamesLabel(context: Context, limit: Int): String = when (limit) {
    RecentNewGamesLimit.ALL -> context.getString(R.string.settings_home_screen_recent_new_games_all)
    0 -> context.getString(R.string.settings_home_screen_recent_new_games_none)
    else -> context.resources.getQuantityString(
        R.plurals.settings_home_screen_recent_new_games_up_to,
        limit,
        limit
    )
}
