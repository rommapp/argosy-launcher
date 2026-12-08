package com.nendo.argosy.ui.screens.settings.sections

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.nendo.argosy.R
import com.nendo.argosy.data.model.PerformanceProfile
import com.nendo.argosy.ui.components.ActionPreference
import com.nendo.argosy.ui.components.CustomTileMenuModal
import com.nendo.argosy.ui.components.CyclePreference
import com.nendo.argosy.ui.components.SwitchPreference
import com.nendo.argosy.ui.components.TextEntryModal
import com.nendo.argosy.ui.components.preferenceContentColor
import com.nendo.argosy.ui.components.preferenceModifier
import com.nendo.argosy.ui.components.preferenceSecondaryColor
import com.nendo.argosy.ui.primitives.ArgosyConfirmModalHost
import com.nendo.argosy.ui.primitives.ArgosyTrackSlider
import com.nendo.argosy.ui.screens.settings.PerformanceLimitRow
import com.nendo.argosy.ui.screens.settings.PerformanceProfileAction
import com.nendo.argosy.ui.screens.settings.PerformanceProfileEditorState
import com.nendo.argosy.ui.screens.settings.PerformanceProfileRow
import com.nendo.argosy.ui.screens.settings.PerformanceProfilesState
import com.nendo.argosy.ui.screens.settings.SettingsUiState
import com.nendo.argosy.ui.screens.settings.SettingsViewModel
import com.nendo.argosy.ui.screens.settings.components.SectionHeader
import com.nendo.argosy.ui.screens.settings.components.SectionPaneLayout
import com.nendo.argosy.ui.screens.settings.delegates.formatGhz
import com.nendo.argosy.ui.screens.settings.delegates.gpuMhz
import com.nendo.argosy.ui.theme.Dimens
import com.nendo.argosy.ui.theme.LocalArgosyTheme
import com.nendo.argosy.ui.util.clickableNoFocus
import java.util.Locale
import kotlin.math.roundToInt

internal sealed class PerformanceProfilesItem(val key: String, val isFocusable: Boolean = true) {
    data object Tuning : PerformanceProfilesItem("tuning")
    data object DefaultProfile : PerformanceProfilesItem("defaultProfile")
    data object ProfilesHeader : PerformanceProfilesItem("profilesHeader", isFocusable = false)
    data class Profile(val row: PerformanceProfileRow) : PerformanceProfilesItem("profile-${row.id}")
    data object Empty : PerformanceProfilesItem("empty", isFocusable = false)
    data object NewProfile : PerformanceProfilesItem("newProfile")
}

internal fun performanceProfilesItems(state: PerformanceProfilesState): List<PerformanceProfilesItem> = buildList {
    add(PerformanceProfilesItem.Tuning)
    if (!state.tuningEnabled) return@buildList
    add(PerformanceProfilesItem.DefaultProfile)
    add(PerformanceProfilesItem.ProfilesHeader)
    if (state.profiles.isEmpty()) {
        add(PerformanceProfilesItem.Empty)
    } else {
        state.profiles.forEach { add(PerformanceProfilesItem.Profile(it)) }
    }
    add(PerformanceProfilesItem.NewProfile)
}

private fun performanceProfilesFocusable(state: PerformanceProfilesState): List<PerformanceProfilesItem> =
    performanceProfilesItems(state).filter { it.isFocusable }

internal fun performanceProfilesMaxFocusIndex(state: PerformanceProfilesState): Int =
    (performanceProfilesFocusable(state).size - 1).coerceAtLeast(0)

internal fun performanceProfilesItemAtFocusIndex(index: Int, state: PerformanceProfilesState): PerformanceProfilesItem? =
    performanceProfilesFocusable(state).getOrNull(index)

internal fun performanceProfilesFocusIndexOfProfile(profileId: String, state: PerformanceProfilesState): Int? =
    performanceProfilesFocusable(state)
        .indexOfFirst { it is PerformanceProfilesItem.Profile && it.row.id == profileId }
        .takeIf { it >= 0 }

internal sealed class PerformanceEditorItem(val key: String) {
    data class Limit(val row: Int, val limit: PerformanceLimitRow) : PerformanceEditorItem("limit-$row")
    data object Save : PerformanceEditorItem("save")
}

internal fun performanceEditorItems(editor: PerformanceProfileEditorState?): List<PerformanceEditorItem> {
    if (editor == null) return emptyList()
    return editor.limits.mapIndexed { i, limit -> PerformanceEditorItem.Limit(i, limit) } + PerformanceEditorItem.Save
}

internal fun performanceEditorMaxFocusIndex(editor: PerformanceProfileEditorState?): Int =
    (performanceEditorItems(editor).size - 1).coerceAtLeast(0)

internal fun performanceEditorItemAtFocusIndex(index: Int, editor: PerformanceProfileEditorState?): PerformanceEditorItem? =
    performanceEditorItems(editor).getOrNull(index)

@Composable
fun PerformanceProfilesSection(uiState: SettingsUiState, viewModel: SettingsViewModel) {
    val state = uiState.performanceProfiles
    val items = remember(state.tuningEnabled, state.profiles) { performanceProfilesItems(state) }
    val focusable = remember(items) { items.filter { it.isFocusable } }

    fun isFocused(item: PerformanceProfilesItem): Boolean = focusable.getOrNull(uiState.focusedIndex) == item

    SectionPaneLayout(
        items = items,
        sections = emptyList(),
        focusedIndex = uiState.focusedIndex,
        focusToListIndex = { index -> focusable.getOrNull(index)?.let { items.indexOf(it) } ?: 0 },
        itemKey = { it.key },
        isNavItem = { false },
        isHeader = { it == PerformanceProfilesItem.ProfilesHeader },
        onSectionTap = {},
        modifier = Modifier.fillMaxSize().padding(Dimens.spacingMd),
        verticalArrangement = Arrangement.spacedBy(Dimens.spacingSm)
    ) { item ->
        when (item) {
            PerformanceProfilesItem.Tuning -> SwitchPreference(
                title = stringResource(R.string.settings_perf_profiles_tuning_title),
                subtitle = stringResource(R.string.settings_perf_profiles_tuning_subtitle),
                isEnabled = state.tuningEnabled,
                isFocused = isFocused(item),
                onToggle = { viewModel.setPerformanceTuning(it) }
            )

            PerformanceProfilesItem.DefaultProfile -> {
                val choices = state.defaultChoices
                CyclePreference(
                    title = stringResource(R.string.settings_perf_profiles_default_title),
                    subtitle = stringResource(R.string.settings_perf_profiles_default_subtitle),
                    value = defaultChoiceLabel(state.defaultProfileId, state),
                    isFocused = isFocused(item),
                    onClick = { viewModel.cyclePerformanceDefault(1) },
                    onPrev = { viewModel.cyclePerformanceDefault(-1) },
                    options = choices.map { defaultChoiceLabel(it, state) },
                    onSelect = { viewModel.selectPerformanceDefault(it) },
                    selectedIndex = choices.indexOf(state.defaultProfileId),
                    pickerRequestToken = if (uiState.enumPickerKey == item.key) uiState.enumPickerToken else 0
                )
            }

            PerformanceProfilesItem.ProfilesHeader ->
                SectionHeader(stringResource(R.string.settings_perf_profiles_header))

            is PerformanceProfilesItem.Profile -> ProfileRow(
                row = item.row,
                isFocused = isFocused(item),
                onClick = {
                    if (item.row.usable) {
                        viewModel.openPerformanceProfileEditor(item.row.id)
                    } else {
                        viewModel.openPerformanceProfileOptions(item.row.id)
                    }
                },
                onLongClick = { viewModel.openPerformanceProfileOptions(item.row.id) }
            )

            PerformanceProfilesItem.Empty -> Text(
                text = stringResource(R.string.settings_perf_profiles_empty),
                style = MaterialTheme.typography.bodySmall,
                color = LocalArgosyTheme.current.textDim,
                modifier = Modifier.padding(horizontal = Dimens.spacingMd, vertical = Dimens.spacingSm)
            )

            PerformanceProfilesItem.NewProfile -> ActionPreference(
                title = stringResource(R.string.settings_perf_profiles_new_title),
                subtitle = stringResource(R.string.settings_perf_profiles_new_subtitle),
                icon = Icons.Default.Add,
                isFocused = isFocused(item),
                onClick = { viewModel.createPerformanceProfile() }
            )
        }
    }

    PerformanceProfilesModals(state, viewModel)
}

@Composable
private fun defaultChoiceLabel(profileId: String?, state: PerformanceProfilesState): String = when (profileId) {
    null -> stringResource(R.string.settings_perf_profiles_default_none)
    PerformanceProfile.STOCK_ID -> stringResource(R.string.settings_perf_profiles_default_stock)
    else -> state.profile(profileId)?.name ?: stringResource(R.string.settings_perf_profiles_default_none)
}

@Composable
private fun ProfileRow(
    row: PerformanceProfileRow,
    isFocused: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit
) {
    val subtitle = if (row.usable) {
        limitsSummary(row.cpuMaxKhz, row.gpuMaxHz)
    } else {
        stringResource(R.string.settings_perf_profiles_made_on, row.deviceModel)
    }
    val subtitleColor = if (!row.usable && !isFocused) {
        LocalArgosyTheme.current.textMute
    } else {
        preferenceSecondaryColor(isFocused)
    }
    Row(
        modifier = preferenceModifier(isFocused).then(
            Modifier.clickableNoFocus(onClick = onClick, onLongClick = onLongClick)
        ),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = Icons.Default.Speed,
            contentDescription = null,
            tint = if (isFocused) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(Dimens.iconMd)
        )
        Spacer(modifier = Modifier.width(Dimens.spacingMd))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = row.name,
                style = MaterialTheme.typography.titleMedium,
                color = preferenceContentColor(isFocused)
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = subtitleColor
            )
        }
    }
}

@Composable
private fun limitsSummary(cpuMaxKhz: List<Int>, gpuMaxHz: Int): String {
    val locale = Locale.getDefault()
    val separator = stringResource(R.string.settings_perf_profiles_summary_separator)
    return stringResource(
        R.string.settings_perf_profiles_summary,
        cpuMaxKhz.joinToString(separator) { formatGhz(it, locale) },
        gpuMhz(gpuMaxHz)
    )
}

@Composable
private fun PerformanceProfilesModals(state: PerformanceProfilesState, viewModel: SettingsViewModel) {
    state.profile(state.optionsFor)?.let { profile ->
        CustomTileMenuModal(
            header = stringResource(R.string.settings_perf_profiles_options_header),
            title = profile.name,
            entries = PerformanceProfileAction.entries.map { stringResource(it.labelRes) },
            focusIndex = state.optionsFocusIndex,
            onSelect = { viewModel.selectPerformanceProfileOptionAt(it) },
            onDismiss = { viewModel.closePerformanceProfileOptions() },
            dangerFromIndex = PerformanceProfileAction.DELETE.ordinal
        )
    }

    if (state.renameFor != null) {
        TextEntryModal(
            title = stringResource(R.string.settings_perf_profiles_rename_title),
            label = stringResource(R.string.settings_perf_profiles_rename_label),
            confirmLabel = stringResource(R.string.settings_perf_profiles_rename_confirm),
            cancelLabel = stringResource(R.string.settings_perf_profiles_rename_cancel),
            text = state.renameText,
            onTextChange = { viewModel.updatePerformanceProfileRenameText(it) },
            onDismiss = { viewModel.dismissPerformanceProfileRename() },
            onSubmit = { viewModel.submitPerformanceProfileRename() },
            focus = state.renameFocus,
            canSubmit = state.renameText.isNotBlank()
        )
    }

    ArgosyConfirmModalHost(
        visible = state.deleteFor != null,
        title = stringResource(R.string.settings_perf_profiles_delete_title),
        message = stringResource(
            R.string.settings_perf_profiles_delete_message,
            state.profile(state.deleteFor)?.name.orEmpty()
        ),
        confirmLabel = stringResource(R.string.settings_perf_profiles_delete_confirm),
        destructive = true,
        onConfirm = { viewModel.confirmPerformanceProfileDelete() },
        onDismiss = { viewModel.dismissPerformanceProfileDelete() }
    )
}

@Composable
fun PerformanceProfileEditorSection(uiState: SettingsUiState, viewModel: SettingsViewModel) {
    val editor = uiState.performanceProfiles.editor ?: return
    val items = remember(editor.limits) { performanceEditorItems(editor) }

    SectionPaneLayout(
        items = items,
        sections = emptyList(),
        focusedIndex = uiState.focusedIndex,
        focusToListIndex = { it },
        itemKey = { it.key },
        isNavItem = { false },
        onSectionTap = {},
        modifier = Modifier.fillMaxSize().padding(Dimens.spacingMd),
        verticalArrangement = Arrangement.spacedBy(Dimens.spacingSm)
    ) { item ->
        val isFocused = uiState.focusedIndex == items.indexOf(item)
        when (item) {
            is PerformanceEditorItem.Limit -> LimitSliderRow(
                label = limitLabel(item.limit),
                value = limitValue(item.limit),
                limit = item.limit,
                isFocused = isFocused,
                onIndexChange = { viewModel.setPerformanceLimitIndex(item.row, it) }
            )

            PerformanceEditorItem.Save -> ActionPreference(
                title = stringResource(R.string.settings_perf_editor_save_title),
                subtitle = stringResource(
                    if (editor.dirty) R.string.settings_perf_editor_save_subtitle_dirty
                    else R.string.settings_perf_editor_save_subtitle_clean
                ),
                icon = Icons.Default.Save,
                isFocused = isFocused,
                isEnabled = editor.dirty && !editor.saving,
                onClick = { viewModel.savePerformanceProfileEdits() }
            )
        }
    }

    ArgosyConfirmModalHost(
        visible = editor.showDiscardPrompt,
        title = stringResource(R.string.settings_perf_editor_discard_title),
        message = stringResource(R.string.settings_perf_editor_discard_message, editor.name),
        confirmLabel = stringResource(R.string.settings_perf_editor_discard_confirm),
        cancelLabel = stringResource(R.string.settings_perf_editor_discard_keep),
        destructive = true,
        onConfirm = { viewModel.discardPerformanceProfileEdits() },
        onDismiss = { viewModel.keepEditingPerformanceProfile() }
    )
}

@Composable
private fun LimitSliderRow(
    label: String,
    value: String,
    limit: PerformanceLimitRow,
    isFocused: Boolean,
    onIndexChange: (Int) -> Unit
) {
    Column(modifier = preferenceModifier(isFocused)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.titleMedium,
                color = preferenceContentColor(isFocused)
            )
            Text(
                text = value,
                style = MaterialTheme.typography.bodyMedium,
                color = preferenceContentColor(isFocused)
            )
        }
        if (limit.steps.size > 1) {
            Spacer(modifier = Modifier.height(Dimens.spacingXs))
            ArgosyTrackSlider(
                value = limit.index.toFloat(),
                onValueChange = { onIndexChange(it.roundToInt()) },
                minValue = 0f,
                maxValue = limit.steps.lastIndex.toFloat(),
                focused = isFocused
            )
        }
    }
}

@Composable
private fun limitLabel(limit: PerformanceLimitRow): String = when {
    limit.isGpu -> stringResource(R.string.settings_perf_editor_limit_gpu)
    limit.cpus.size == 1 -> stringResource(R.string.settings_perf_editor_limit_core, limit.cpus.first())
    else -> stringResource(R.string.settings_perf_editor_limit_cores, limit.cpus.first(), limit.cpus.last())
}

@Composable
private fun limitValue(limit: PerformanceLimitRow): String = when {
    limit.isStock -> stringResource(R.string.settings_perf_editor_limit_stock)
    limit.isGpu -> stringResource(R.string.settings_perf_editor_limit_mhz, gpuMhz(limit.value))
    else -> stringResource(R.string.settings_perf_editor_limit_ghz, formatGhz(limit.value, Locale.getDefault()))
}
