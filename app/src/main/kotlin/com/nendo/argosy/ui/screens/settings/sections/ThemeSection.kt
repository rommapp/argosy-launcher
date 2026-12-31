package com.nendo.argosy.ui.screens.settings.sections

import android.content.Context
import androidx.annotation.StringRes
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.TextFields
import androidx.compose.material.icons.outlined.Texture
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.viewModelScope
import com.nendo.argosy.R
import com.nendo.argosy.data.model.IconPack
import com.nendo.argosy.data.preferences.SurfaceMaterial
import com.nendo.argosy.data.preferences.ThemeMode
import com.nendo.argosy.domain.model.AppStyle
import com.nendo.argosy.domain.model.RetroBackdropKind
import com.nendo.argosy.ui.retro.StyleCurtain
import com.nendo.argosy.ui.screens.settings.SettingsInputHandler
import com.nendo.argosy.ui.screens.settings.SettingsUiState
import com.nendo.argosy.ui.screens.settings.SettingsViewModel
import com.nendo.argosy.ui.screens.settings.components.SettingsSectionPane
import com.nendo.argosy.ui.screens.settings.menu.SettingsGroup
import com.nendo.argosy.ui.screens.settings.menu.SettingsRow
import com.nendo.argosy.ui.screens.settings.menu.SettingsSectionList
import com.nendo.argosy.ui.screens.settings.menu.isInPixels
import com.nendo.argosy.ui.theme.generated.ComponentDefaults
import kotlinx.coroutines.launch

internal val themeBackdropRow = SettingsRow.Link(
    key = "backdrop",
    labelRes = R.string.settings_theme_backdrop_title,
    icon = Icons.Outlined.Texture,
    open = { it.navigateToThemeBackdrop() },
    subtitle = { uiState ->
        val backdrop = uiState.display.surfaceBackdrop
        stringResource(
            if (backdrop.enabled) {
                backdropPresetLabelRes(backdrop.preset)
            } else {
                R.string.settings_theme_backdrop_subtitle_off
            }
        )
    },
    visibleWhen = { !it.isInPixels || it.display.homeLayout.retro.backdrop == RetroBackdropKind.THEME }
)

internal val themeFontsRow = SettingsRow.Link(
    key = "fonts",
    labelRes = R.string.settings_theme_fonts_title,
    icon = Icons.Outlined.TextFields,
    open = { it.navigateToThemeFonts() },
    subtitle = { uiState ->
        fontsSubtitle(LocalContext.current, uiState.display.displayFontName, uiState.display.bodyFontName)
    }
)

internal val themeSettings = SettingsSectionList(
    spacedGroups = true,
    normalLookOnly = setOf("tintBleed", "surfaceMaterial", "surfaceMaterialStrength", "fonts"),
    groups = listOf(
        SettingsGroup(
            key = "appearance",
            titleRes = R.string.settings_theme_section_appearance,
            items = listOf(
                SettingsRow.Choice(
                    key = "style",
                    labelRes = R.string.settings_theme_style_title,
                    options = AppStyle.entries,
                    optionLabelRes = ::styleLabelRes,
                    current = { it.display.homeLayout.style },
                    change = { vm, style ->
                        vm.viewModelScope.launch {
                            StyleCurtain.changeTo(style) {
                                vm.setHomeLayout(vm.uiState.value.display.homeLayout.styled(style))
                            }
                        }
                    },
                    subtitle = { stringResource(R.string.settings_theme_style_subtitle) },
                    visibleWhen = { it.display.homeLayout.offeredStyles.size > 1 }
                ),
                SettingsRow.Choice(
                    key = "theme",
                    labelRes = R.string.settings_theme_mode_title,
                    options = ThemeMode.entries,
                    optionLabelRes = ::themeModeLabelRes,
                    current = { it.display.themeMode },
                    change = { vm, mode -> vm.displayDelegate.setThemeMode(vm.viewModelScope, mode) }
                ),
                SettingsRow.Hue(
                    key = "accentColor",
                    labelRes = R.string.settings_theme_accent_color_title,
                    color = { it.display.primaryColor },
                    change = { vm, color -> vm.displayDelegate.setPrimaryColor(vm.viewModelScope, color) },
                    reset = { vm -> vm.displayDelegate.resetToDefaultColor(vm.viewModelScope) },
                    step = { vm, direction ->
                        vm.displayDelegate.adjustHue(vm.viewModelScope, direction * SettingsInputHandler.HUE_STEP)
                    },
                    readableOnTheme = true
                ),
                SettingsRow.Slider(
                    key = "tintBleed",
                    labelRes = R.string.settings_theme_tint_bleed_title,
                    value = { it.display.surfaceTintBleed },
                    range = 0..100,
                    stepSize = SettingsInputHandler.SLIDER_STEP,
                    change = { vm, delta -> vm.displayDelegate.adjustSurfaceTintBleed(vm.viewModelScope, delta) },
                    suffix = "%"
                )
            )
        ),
        SettingsGroup(
            key = "classic",
            titleRes = R.string.settings_theme_section_classic,
            items = retroLayoutRows()
        ),
        SettingsGroup(
            key = "surfaces",
            titleRes = R.string.settings_theme_section_surfaces,
            items = listOf(
                SettingsRow.Choice(
                    key = "surfaceMaterial",
                    labelRes = R.string.settings_theme_material_title,
                    options = SurfaceMaterial.entries,
                    optionLabelRes = ::surfaceMaterialLabelRes,
                    current = { it.display.surfaceMaterial },
                    change = { vm, material -> vm.displayDelegate.setSurfaceMaterial(vm.viewModelScope, material) },
                    subtitle = { stringResource(R.string.settings_theme_material_subtitle) }
                ),
                SettingsRow.Slider(
                    key = "surfaceMaterialStrength",
                    labelRes = R.string.settings_theme_material_strength_title,
                    value = { it.display.surfaceMaterialStrength },
                    range = ComponentDefaults.SurfaceMaterial.run { strengthMin..strengthMax },
                    stepSize = ComponentDefaults.SurfaceMaterial.strengthStep,
                    change = { vm, delta ->
                        vm.displayDelegate.adjustSurfaceMaterialStrength(vm.viewModelScope, delta)
                    },
                    suffix = "%"
                )
            )
        ),
        SettingsGroup(
            key = "identity",
            titleRes = R.string.settings_theme_section_identity,
            items = listOf(
                themeBackdropRow,
                themeFontsRow,
                SettingsRow.ListChoice<IconPack?>(
                    key = "iconPack",
                    labelRes = R.string.settings_theme_icon_pack_title,
                    options = ::iconPackChoices,
                    optionLabel = { context, pack ->
                        pack?.label ?: context.getString(R.string.settings_theme_icon_pack_system)
                    },
                    current = { iconPackChoices(it)[it.display.selectedIconPackIndex] },
                    step = { vm, direction -> vm.displayDelegate.cycleIconPack(vm.viewModelScope, direction) },
                    select = { vm, pack -> vm.displayDelegate.setIconPack(vm.viewModelScope, pack?.packageName) },
                    tapWithoutOptions = { vm -> vm.displayDelegate.cycleIconPack(vm.viewModelScope, 1) },
                    subtitle = { uiState ->
                        if (uiState.display.iconPacks.isEmpty()) {
                            stringResource(R.string.settings_theme_icon_pack_subtitle_none)
                        } else {
                            null
                        }
                    }
                )
            )
        )
    )
)

@Composable
fun ThemeSection(uiState: SettingsUiState, viewModel: SettingsViewModel) {
    SettingsSectionPane(themeSettings, uiState, viewModel)
}

@StringRes
private fun styleLabelRes(style: AppStyle): Int = when (style) {
    AppStyle.MODERN -> R.string.settings_theme_style_modern
    AppStyle.CLASSIC -> R.string.settings_theme_style_classic
}

@StringRes
private fun themeModeLabelRes(mode: ThemeMode): Int = when (mode) {
    ThemeMode.LIGHT -> R.string.settings_theme_mode_light
    ThemeMode.DARK -> R.string.settings_theme_mode_dark
    ThemeMode.SYSTEM -> R.string.settings_theme_mode_system
}

@StringRes
private fun surfaceMaterialLabelRes(material: SurfaceMaterial): Int = when (material) {
    SurfaceMaterial.AUTO -> R.string.settings_theme_material_auto
    SurfaceMaterial.SOLID -> R.string.settings_theme_material_solid
    SurfaceMaterial.TRANSLUCENT -> R.string.settings_theme_material_translucent
    SurfaceMaterial.GLASS -> R.string.settings_theme_material_glass
}

private fun iconPackChoices(uiState: SettingsUiState): List<IconPack?> =
    listOf<IconPack?>(null) + uiState.display.iconPacks

private fun fontsSubtitle(context: Context, displayFont: String?, bodyFont: String?): String {
    val fallback = context.getString(R.string.settings_theme_fonts_subtitle_default)
    if (displayFont == null && bodyFont == null) return fallback
    return listOf(displayFont ?: fallback, bodyFont ?: fallback).distinct().joinToString(" / ")
}
