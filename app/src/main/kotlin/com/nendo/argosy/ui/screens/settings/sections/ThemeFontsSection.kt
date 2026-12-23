package com.nendo.argosy.ui.screens.settings.sections

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.RestartAlt
import androidx.compose.material.icons.outlined.TextFields
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.viewModelScope
import com.nendo.argosy.R
import com.nendo.argosy.core.input.SoundType
import com.nendo.argosy.data.preferences.FontSlot
import com.nendo.argosy.ui.input.InputResult
import com.nendo.argosy.ui.primitives.FocusIndicators
import com.nendo.argosy.ui.primitives.argosyFocusIndicators
import com.nendo.argosy.ui.primitives.rowRestFill
import com.nendo.argosy.ui.screens.settings.SettingsInputHandler
import com.nendo.argosy.ui.screens.settings.SettingsUiState
import com.nendo.argosy.ui.screens.settings.SettingsViewModel
import com.nendo.argosy.ui.screens.settings.components.SettingsSectionPane
import com.nendo.argosy.ui.screens.settings.menu.SettingsGroup
import com.nendo.argosy.ui.screens.settings.menu.SettingsItem
import com.nendo.argosy.ui.screens.settings.menu.SettingsRow
import com.nendo.argosy.ui.screens.settings.menu.SettingsSectionList
import com.nendo.argosy.ui.screens.settings.routeRevertFont
import com.nendo.argosy.ui.theme.Dimens
import com.nendo.argosy.ui.theme.LocalArgosyTheme
import com.nendo.argosy.ui.theme.LocalArgosyType

internal val themeFontsSettings = SettingsSectionList(
    spacedGroups = true,
    groups = listOf(
        SettingsGroup(
            key = "display",
            titleRes = R.string.settings_fonts_section_display,
            items = listOf(
                fontSlotRow(
                    key = "displayFont",
                    labelRes = R.string.settings_fonts_display_slot_title,
                    subtitleRes = R.string.settings_fonts_display_slot_subtitle,
                    slot = FontSlot.DISPLAY,
                    fontName = { it.display.displayFontName }
                ),
                fontScaleRow(
                    key = "displayScale",
                    labelRes = R.string.settings_fonts_display_scale_title,
                    slot = FontSlot.DISPLAY,
                    scale = { it.display.displayFontScale }
                ),
                fontRevertRow(
                    key = "displayRevert",
                    labelRes = R.string.settings_fonts_display_revert_title,
                    slot = FontSlot.DISPLAY,
                    fontName = { it.display.displayFontName }
                )
            )
        ),
        SettingsGroup(
            key = "body",
            titleRes = R.string.settings_fonts_section_body,
            items = listOf(
                fontSlotRow(
                    key = "bodyFont",
                    labelRes = R.string.settings_fonts_body_slot_title,
                    subtitleRes = R.string.settings_fonts_body_slot_subtitle,
                    slot = FontSlot.BODY,
                    fontName = { it.display.bodyFontName }
                ),
                fontScaleRow(
                    key = "bodyScale",
                    labelRes = R.string.settings_fonts_body_scale_title,
                    slot = FontSlot.BODY,
                    scale = { it.display.bodyFontScale }
                ),
                fontRevertRow(
                    key = "bodyRevert",
                    labelRes = R.string.settings_fonts_body_revert_title,
                    slot = FontSlot.BODY,
                    fontName = { it.display.bodyFontName }
                )
            )
        ),
        SettingsGroup(
            key = "preview",
            titleRes = R.string.settings_fonts_section_preview,
            items = listOf(
                SettingsItem.Display(key = "fontGuidelines") { FontGuidelines() },
                SettingsItem.Display(key = "fontPreview") { FontPreviewPanel() }
            )
        )
    )
)

@Composable
fun ThemeFontsSection(uiState: SettingsUiState, viewModel: SettingsViewModel) {
    SettingsSectionPane(themeFontsSettings, uiState, viewModel)
}

private fun fontSlotRow(
    key: String,
    @StringRes labelRes: Int,
    @StringRes subtitleRes: Int,
    slot: FontSlot,
    fontName: (SettingsUiState) -> String?
) = SettingsRow.Action(
    key = key,
    labelRes = labelRes,
    icon = Icons.Outlined.TextFields,
    perform = { it.openFontPicker(slot) },
    subtitle = { stringResource(subtitleRes) },
    trailingText = { fontName(it) ?: stringResource(R.string.settings_fonts_slot_default) },
    confirmResult = InputResult.handled(SoundType.OPEN_MODAL)
)

private fun fontScaleRow(
    key: String,
    @StringRes labelRes: Int,
    slot: FontSlot,
    scale: (SettingsUiState) -> Int
) = SettingsRow.Slider(
    key = key,
    labelRes = labelRes,
    value = scale,
    range = 50..150,
    stepSize = SettingsInputHandler.FONT_SCALE_STEP,
    change = { vm, delta -> vm.displayDelegate.adjustFontScale(vm.viewModelScope, slot, delta) },
    suffix = "%"
)

private fun fontRevertRow(
    key: String,
    @StringRes labelRes: Int,
    slot: FontSlot,
    fontName: (SettingsUiState) -> String?
) = SettingsRow.Action(
    key = key,
    labelRes = labelRes,
    icon = Icons.Outlined.RestartAlt,
    perform = { routeRevertFont(it, slot) },
    visibleWhen = { fontName(it) != null }
)

@Composable
private fun FontGuidelines() {
    val theme = LocalArgosyTheme.current
    val type = LocalArgosyType.current
    Column(verticalArrangement = Arrangement.spacedBy(Dimens.spacingXs)) {
        listOf(
            stringResource(R.string.settings_fonts_guideline_formats),
            stringResource(R.string.settings_fonts_guideline_legibility),
            stringResource(R.string.settings_fonts_guideline_weights),
            stringResource(R.string.settings_fonts_guideline_fallback)
        ).forEach { line ->
            Text(
                text = line,
                style = type.caption,
                color = theme.textSecondary
            )
        }
    }
}

@Composable
private fun FontPreviewPanel() {
    val theme = LocalArgosyTheme.current
    val type = LocalArgosyType.current
    val shape = RoundedCornerShape(Dimens.radiusControl)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(rowRestFill())
            .padding(Dimens.spacingMd),
        verticalArrangement = Arrangement.spacedBy(Dimens.spacingSm)
    ) {
        Text(
            text = stringResource(R.string.settings_fonts_preview_heading),
            style = type.sectionTitle,
            color = theme.textPrimary
        )
        Text(
            text = stringResource(R.string.settings_fonts_preview_body),
            style = type.body,
            color = theme.textSecondary
        )
        FontPreviewFocusedRow()
    }
}

@Composable
private fun FontPreviewFocusedRow() {
    val theme = LocalArgosyTheme.current
    val type = LocalArgosyType.current
    val shape = RoundedCornerShape(Dimens.radiusControl)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(Dimens.menuRowHeight)
            .argosyFocusIndicators(focused = true, indicators = FocusIndicators.ListRow, shape = shape)
            .padding(horizontal = Dimens.spacingMd),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = stringResource(R.string.settings_fonts_preview_row),
            style = type.row,
            color = theme.focusLabel
        )
        Text(
            text = stringResource(R.string.settings_fonts_preview_specimen),
            style = type.body,
            color = theme.textSecondary
        )
    }
}
