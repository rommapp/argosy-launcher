package com.nendo.argosy.ui.screens.settings.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.nendo.argosy.ui.components.ActionPreference
import com.nendo.argosy.ui.components.CyclePreference
import com.nendo.argosy.ui.components.HueSliderPreference
import com.nendo.argosy.ui.components.MultiSelectPreference
import com.nendo.argosy.ui.components.NavigationPreference
import com.nendo.argosy.ui.components.SegmentedPreference
import com.nendo.argosy.ui.components.SliderPreference
import com.nendo.argosy.ui.components.SwitchPreference
import com.nendo.argosy.ui.primitives.EnumForm
import com.nendo.argosy.ui.primitives.GroupHeader
import com.nendo.argosy.ui.screens.settings.SettingsUiState
import com.nendo.argosy.ui.screens.settings.SettingsViewModel
import com.nendo.argosy.ui.screens.settings.menu.SettingsItem
import com.nendo.argosy.ui.screens.settings.menu.SettingsRow
import com.nendo.argosy.ui.screens.settings.menu.SettingsSectionList
import com.nendo.argosy.ui.screens.settings.menu.pickerTokenFor
import com.nendo.argosy.ui.theme.Dimens
import com.nendo.argosy.ui.theme.LocalArgosyTheme
import com.nendo.argosy.ui.theme.colorIntToHue
import com.nendo.argosy.ui.theme.hueToColorInt

@Composable
internal fun SettingsSectionPane(
    section: SettingsSectionList,
    uiState: SettingsUiState,
    viewModel: SettingsViewModel,
    modifier: Modifier = Modifier.fillMaxSize().padding(Dimens.spacingMd)
) {
    val context = LocalContext.current
    val layout = section.layout
    val items = remember(section, uiState) { layout.visibleItems(uiState) }
    val focusIndices = remember(layout, items) { layout.focusIndices(items) }
    val groups = remember(section, items, context) { layout.buildSections(uiState, context) }
    val valueState = remember(uiState) { uiState.copy(focusedIndex = 0) }

    SectionPaneLayout(
        items = items,
        sections = groups,
        focusedIndex = uiState.focusedIndex,
        focusToListIndex = { layout.focusToListIndex(it, uiState) },
        itemKey = { it.key },
        isNavItem = { it is SettingsItem.GroupSpacer },
        isHeader = { it is SettingsItem.Header },
        onSectionTap = { viewModel.setFocusIndex(it.focusStartIndex) },
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(
            if (section.wideRowGaps) Dimens.spacingMd else Dimens.spacingSm
        )
    ) { item ->
        when (item) {
            is SettingsItem.Header -> if (section.compactHeadings) {
                GroupHeader(title = stringResource(item.titleRes))
            } else {
                GroupHeader(
                    title = stringResource(item.titleRes),
                    modifier = Modifier.padding(vertical = Dimens.spacingXs),
                    inset = false
                )
            }
            is SettingsItem.GroupSpacer -> Spacer(modifier = Modifier.height(Dimens.spacingMd))
            is SettingsItem.Display -> item.content(uiState)
            is SettingsRow -> SettingsRowPreference(
                row = item,
                uiState = uiState,
                valueState = valueState,
                viewModel = viewModel,
                focusIndex = focusIndices.getValue(item),
                section = section
            )
        }
    }
}

@Composable
private fun SettingsRowPreference(
    row: SettingsRow,
    uiState: SettingsUiState,
    valueState: SettingsUiState,
    viewModel: SettingsViewModel,
    focusIndex: Int,
    section: SettingsSectionList
) {
    val isFocused = uiState.focusedIndex == focusIndex
    val title = stringResource(row.labelRes)
    val onTouchChange = { if (section.focusesOnTouch) viewModel.setFocusIndex(focusIndex) }
    when (row) {
        is SettingsRow.Toggle -> SwitchPreference(
            title = title,
            subtitle = row.subtitle?.invoke(uiState),
            isEnabled = row.isOn(uiState),
            isFocused = isFocused,
            onToggle = {
                onTouchChange()
                row.change(viewModel, it)
            }
        )
        is SettingsRow.Choice<*> ->
            ChoiceRow(row, title, uiState, viewModel, isFocused, section.stackedChoices, onTouchChange)
        is SettingsRow.ListChoice<*> ->
            ListChoiceRow(row, title, uiState, valueState, viewModel, isFocused, focusIndex)
        is SettingsRow.CheckList<*> -> CheckListRow(row, title, uiState, valueState, viewModel, isFocused)
        is SettingsRow.Slider -> SliderPreference(
            title = title,
            subtitle = row.subtitle?.invoke(uiState),
            value = row.value(uiState),
            minValue = row.range.first,
            maxValue = row.range.last,
            valueLabel = row.valueText(LocalContext.current, uiState),
            isFocused = isFocused,
            onAdjust = { direction ->
                onTouchChange()
                row.step(viewModel, direction)
            }
        )
        is SettingsRow.Hue -> HueSliderPreference(
            title = title,
            currentHue = row.color(uiState)?.let { colorIntToHue(it) },
            isFocused = isFocused,
            readableOnTheme = row.readableOnTheme,
            onHueChange = { hue ->
                if (hue != null) row.change(viewModel, hueToColorInt(hue)) else row.reset(viewModel)
            }
        )
        is SettingsRow.Link -> NavigationPreference(
            icon = row.icon,
            title = title,
            subtitle = row.subtitle?.invoke(uiState),
            isFocused = isFocused,
            onClick = {
                if (row.focusesOnTap) viewModel.setFocusIndex(focusIndex)
                row.open(viewModel)
            }
        )
        is SettingsRow.Action -> ActionPreference(
            icon = row.icon,
            title = title,
            subtitle = row.subtitle?.invoke(uiState),
            trailingText = row.trailingText?.invoke(uiState),
            isFocused = isFocused,
            onClick = {
                if (row.focusesOnTap) viewModel.setFocusIndex(focusIndex)
                row.perform(viewModel)
            }
        )
        is SettingsRow.StatusAction -> StatusActionRow(row, title, uiState, viewModel, isFocused, focusIndex)
        is SettingsRow.Custom -> row.content(uiState, viewModel, isFocused, focusIndex)
    }
}

@Composable
private fun StatusActionRow(
    row: SettingsRow.StatusAction,
    title: String,
    uiState: SettingsUiState,
    viewModel: SettingsViewModel,
    isFocused: Boolean,
    focusIndex: Int
) {
    val status = row.status(uiState)
    ActionPreference(
        icon = status.icon,
        iconTint = if (status.hasFailed) LocalArgosyTheme.current.statusCritical else null,
        title = status.titleRes?.let { stringResource(it) } ?: title,
        subtitle = row.subtitle?.invoke(uiState),
        trailingText = row.trailingText?.invoke(uiState),
        isFocused = isFocused,
        isDangerous = status.isDangerous,
        isEnabled = status.isEnabled,
        spinIcon = status.isBusy,
        onClick = {
            viewModel.setFocusIndex(focusIndex)
            row.perform(viewModel, uiState)
        }
    )
}

@Composable
private fun <T> ChoiceRow(
    row: SettingsRow.Choice<T>,
    title: String,
    uiState: SettingsUiState,
    viewModel: SettingsViewModel,
    isFocused: Boolean,
    alwaysStacked: Boolean,
    onTouchChange: () -> Unit
) {
    val context = LocalContext.current
    SegmentedPreference(
        title = title,
        subtitle = row.subtitle?.invoke(uiState),
        options = remember(row, context) { row.options.map { context.getString(row.optionLabelRes(it)) } },
        selectedIndex = row.options.indexOf(row.current(uiState)),
        isFocused = isFocused,
        alwaysStacked = alwaysStacked,
        onSelect = { index ->
            onTouchChange()
            row.change(viewModel, row.options[index])
        }
    )
}

@Composable
private fun <T> CheckListRow(
    row: SettingsRow.CheckList<T>,
    title: String,
    uiState: SettingsUiState,
    valueState: SettingsUiState,
    viewModel: SettingsViewModel,
    isFocused: Boolean
) {
    val context = LocalContext.current
    val options = remember(row, valueState) { row.options(valueState) }
    MultiSelectPreference(
        title = title,
        value = remember(row, valueState, context) { row.valueText(context, valueState) },
        isFocused = isFocused,
        options = remember(row, options, context) { options.map { row.optionLabel(context, it) } },
        selected = remember(row, valueState) { row.checkedIndices(valueState) },
        onToggle = { index -> row.toggleAt(viewModel, uiState, index) },
        emptyText = row.emptyTextRes?.let { stringResource(it) }.orEmpty(),
        pickerRequestToken = uiState.pickerTokenFor(row.key)
    )
}

@Composable
private fun <T> ListChoiceRow(
    row: SettingsRow.ListChoice<T>,
    title: String,
    uiState: SettingsUiState,
    valueState: SettingsUiState,
    viewModel: SettingsViewModel,
    isFocused: Boolean,
    focusIndex: Int
) {
    val context = LocalContext.current
    val options = remember(row, valueState) { row.options(valueState) }
    val current = remember(row, valueState) { row.current(valueState) }
    val offersList = remember(row, valueState) { row.offersList(valueState) }
    val labels = remember(row, options, context) { options.map { row.optionLabel(context, it) } }
    val tapWithoutOptions = row.tapWithoutOptions
    val onClick: (() -> Unit)? = if (tapWithoutOptions == null) {
        null
    } else {
        {
            viewModel.setFocusIndex(focusIndex)
            tapWithoutOptions(viewModel)
        }
    }
    val leading = row.optionLeading
    val optionLeading: (@Composable (Int) -> Unit)? = if (leading == null) {
        null
    } else {
        { index -> leading(options[index]) }
    }
    CyclePreference(
        title = title,
        subtitle = row.subtitle?.invoke(uiState),
        value = row.optionLabel(context, current),
        isFocused = isFocused,
        onClick = onClick,
        options = labels.takeIf { offersList },
        selectedIndex = options.indexOf(current).takeIf { it >= 0 },
        onSelect = { index -> row.selectAt(viewModel, uiState, index) },
        pickerRequestToken = uiState.pickerTokenFor(row.key),
        onPickerVisibilityChange = row.onListVisible,
        formOverride = if (row.alwaysList) EnumForm.List else null,
        optionLeading = optionLeading
    )
}
