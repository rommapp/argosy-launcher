package com.nendo.argosy.ui.screens.settings.sections

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Speed
import com.nendo.argosy.ui.primitives.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.nendo.argosy.R
import com.nendo.argosy.data.model.PerformanceProfile
import com.nendo.argosy.ui.components.ActionPreference
import com.nendo.argosy.ui.components.CustomTileMenuModal
import com.nendo.argosy.ui.components.CyclePreference
import com.nendo.argosy.ui.components.SwitchPreference
import com.nendo.argosy.ui.components.TextEntryModal
import com.nendo.argosy.ui.components.TrackSliderPreference
import com.nendo.argosy.ui.components.preferenceContentColor
import com.nendo.argosy.ui.components.preferenceModifier
import com.nendo.argosy.ui.components.preferenceSecondaryColor
import com.nendo.argosy.ui.components.tuning.ClockLimitRow
import com.nendo.argosy.ui.components.tuning.ClockLimitStrings
import com.nendo.argosy.ui.components.tuning.clockLimitLabel
import com.nendo.argosy.ui.components.tuning.clockLimitValue
import com.nendo.argosy.ui.components.tuning.gpuMhz
import com.nendo.argosy.ui.components.tuning.joinCpuGhz
import com.nendo.argosy.ui.primitives.ArgosyConfirmModalHost
import com.nendo.argosy.ui.screens.settings.PerformanceProfileAction
import com.nendo.argosy.ui.screens.settings.PerformanceProfileEditorState
import com.nendo.argosy.ui.screens.settings.PerformanceProfileRow
import com.nendo.argosy.ui.screens.settings.PerformancePlatformRow
import com.nendo.argosy.ui.screens.settings.PerformanceProfilesState
import com.nendo.argosy.ui.screens.settings.SettingsUiState
import com.nendo.argosy.ui.screens.settings.SettingsViewModel
import com.nendo.argosy.ui.primitives.EnumForm
import com.nendo.argosy.ui.primitives.GroupHeader
import com.nendo.argosy.ui.screens.settings.components.SectionPaneLayout
import com.nendo.argosy.ui.screens.settings.menu.SettingsLayout
import com.nendo.argosy.ui.theme.Dimens
import com.nendo.argosy.ui.theme.LocalArgosyTheme
import com.nendo.argosy.ui.util.clickableNoFocus
import java.util.Locale
import kotlin.math.roundToInt

private const val PROFILES_SECTION = "profiles"
private const val PLATFORMS_SECTION = "platforms"

internal sealed class PerformanceProfilesItem(
    val key: String,
    val section: String? = null,
    val isFocusable: Boolean = true
) {
    data object Tuning : PerformanceProfilesItem("tuning")
    data object DefaultProfile : PerformanceProfilesItem("defaultProfile")
    data object PlatformsHeader : PerformanceProfilesItem("platformsHeader", PLATFORMS_SECTION, isFocusable = false)
    data class Platform(val row: PerformancePlatformRow) : PerformanceProfilesItem("platform-${row.slug}", PLATFORMS_SECTION)
    data object ProfilesHeader : PerformanceProfilesItem("profilesHeader", PROFILES_SECTION, isFocusable = false)
    data class Profile(val row: PerformanceProfileRow) : PerformanceProfilesItem("profile-${row.id}", PROFILES_SECTION)
    data object Empty : PerformanceProfilesItem("empty", PROFILES_SECTION, isFocusable = false)
    data object NewProfile : PerformanceProfilesItem("newProfile", PROFILES_SECTION)

    companion object {
        fun buildItems(
            profiles: List<PerformanceProfileRow>,
            platforms: List<PerformancePlatformRow>
        ): List<PerformanceProfilesItem> = buildList {
            add(Tuning)
            add(DefaultProfile)
            if (platforms.isNotEmpty()) {
                add(PlatformsHeader)
                platforms.forEach { add(Platform(it)) }
            }
            add(ProfilesHeader)
            if (profiles.isEmpty()) add(Empty) else profiles.forEach { add(Profile(it)) }
            add(NewProfile)
        }
    }
}

internal data class PerformanceProfilesLayoutState(val tuningEnabled: Boolean) {
    companion object {
        fun from(state: PerformanceProfilesState) = PerformanceProfilesLayoutState(state.tuningEnabled)
    }
}

internal fun createPerformanceProfilesLayout(
    profiles: List<PerformanceProfileRow>,
    platforms: List<PerformancePlatformRow>
) =
    SettingsLayout<PerformanceProfilesItem, PerformanceProfilesLayoutState>(
        allItems = PerformanceProfilesItem.buildItems(profiles, platforms),
        isFocusable = { it.isFocusable },
        visibleWhen = { item, state -> item == PerformanceProfilesItem.Tuning || state.tuningEnabled },
        sectionOf = { it.section }
    )

internal data class PerformanceProfilesLayoutInfo(
    val layout: SettingsLayout<PerformanceProfilesItem, PerformanceProfilesLayoutState>,
    val state: PerformanceProfilesLayoutState
)

internal fun createPerformanceProfilesLayoutInfo(state: PerformanceProfilesState) = PerformanceProfilesLayoutInfo(
    createPerformanceProfilesLayout(state.profiles, state.platforms),
    PerformanceProfilesLayoutState.from(state)
)

internal fun performanceProfilesMaxFocusIndex(state: PerformanceProfilesState): Int =
    createPerformanceProfilesLayoutInfo(state).let { it.layout.maxFocusIndex(it.state) }

internal fun performanceProfilesItemAtFocusIndex(index: Int, state: PerformanceProfilesState): PerformanceProfilesItem? =
    createPerformanceProfilesLayoutInfo(state).let { it.layout.itemAtFocusIndex(index, it.state) }

internal fun performanceProfilesFocusIndexOfProfile(profileId: String, state: PerformanceProfilesState): Int? {
    val info = createPerformanceProfilesLayoutInfo(state)
    val item = state.profile(profileId)?.let { PerformanceProfilesItem.Profile(it) } ?: return null
    return info.layout.focusIndexOf(item, info.state).takeIf { it >= 0 }
}

internal sealed class PerformanceEditorItem(val key: String) {
    data class Limit(val row: Int, val limit: ClockLimitRow) : PerformanceEditorItem("limit-$row")
    data object Save : PerformanceEditorItem("save")
}

internal fun performanceEditorItems(editor: PerformanceProfileEditorState?): List<PerformanceEditorItem> {
    if (editor == null) return emptyList()
    return editor.limits.mapIndexed { i, limit -> PerformanceEditorItem.Limit(i, limit) } + PerformanceEditorItem.Save
}

internal fun createPerformanceEditorLayout(editor: PerformanceProfileEditorState?) =
    SettingsLayout<PerformanceEditorItem, Unit>(
        allItems = performanceEditorItems(editor),
        isFocusable = { true },
        visibleWhen = { _, _ -> true }
    )

internal fun performanceEditorMaxFocusIndex(editor: PerformanceProfileEditorState?): Int =
    createPerformanceEditorLayout(editor).maxFocusIndex(Unit)

internal fun performanceEditorItemAtFocusIndex(index: Int, editor: PerformanceProfileEditorState?): PerformanceEditorItem? =
    createPerformanceEditorLayout(editor).itemAtFocusIndex(index, Unit)

@Composable
fun PerformanceProfilesSection(uiState: SettingsUiState, viewModel: SettingsViewModel) {
    val state = uiState.performanceProfiles
    val layout = remember(state.profiles, state.platforms) {
        createPerformanceProfilesLayout(state.profiles, state.platforms)
    }
    val layoutState = PerformanceProfilesLayoutState.from(state)
    val visibleItems = remember(layout, layoutState) { layout.visibleItems(layoutState) }

    fun isFocused(item: PerformanceProfilesItem): Boolean =
        uiState.focusedIndex == layout.focusIndexOf(item, layoutState)

    SectionPaneLayout(
        items = visibleItems,
        sections = emptyList(),
        focusedIndex = uiState.focusedIndex,
        focusToListIndex = { layout.focusToListIndex(it, layoutState) },
        itemKey = { it.key },
        isNavItem = { false },
        isHeader = { it == PerformanceProfilesItem.ProfilesHeader || it == PerformanceProfilesItem.PlatformsHeader },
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
                val noneLabel = stringResource(R.string.settings_perf_profiles_default_none)
                val stockLabel = stringResource(R.string.settings_perf_profiles_default_stock)
                val choices = remember(state.profiles) { state.tierChoices }
                val choiceLabels = remember(choices, state.profiles, noneLabel, stockLabel) {
                    choices.map { defaultChoiceLabel(it, state, noneLabel, stockLabel) }
                }
                CyclePreference(
                    title = stringResource(R.string.settings_perf_profiles_default_title),
                    subtitle = stringResource(R.string.settings_perf_profiles_default_subtitle),
                    value = if (state.defaultProfileId?.let(PerformanceProfile::isOwnId) == true) {
                        stringResource(R.string.ui_quick_settings_profile_custom)
                    } else {
                        defaultChoiceLabel(state.defaultProfileId, state, noneLabel, stockLabel)
                    },
                    isFocused = isFocused(item),
                    options = choiceLabels,
                    onSelect = { viewModel.selectPerformanceDefault(it) },
                    selectedIndex = choices.indexOf(state.defaultProfileId),
                    pickerRequestToken = if (uiState.enumPickerKey == item.key) uiState.enumPickerToken else 0,
                    formOverride = EnumForm.List
                )
            }

            PerformanceProfilesItem.PlatformsHeader ->
                GroupHeader(stringResource(R.string.settings_perf_profiles_platforms_header))

            is PerformanceProfilesItem.Platform -> {
                val choices = state.tierChoices
                val assigned = state.platformProfileIds[item.row.slug]
                CyclePreference(
                    title = item.row.name,
                    value = platformProfileLabel(assigned, state),
                    isFocused = isFocused(item),
                    options = choices.map { platformProfileLabel(it, state) },
                    onSelect = { viewModel.selectPlatformPerformanceProfile(item.row.slug, it) },
                    selectedIndex = choices.indexOf(assigned).coerceAtLeast(0),
                    pickerRequestToken = if (uiState.enumPickerKey == item.key) uiState.enumPickerToken else 0,
                    formOverride = EnumForm.List
                )
            }

            PerformanceProfilesItem.ProfilesHeader ->
                GroupHeader(stringResource(R.string.settings_perf_profiles_header))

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
                color = LocalArgosyTheme.current.textSecondary,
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

private fun defaultChoiceLabel(
    profileId: String?,
    state: PerformanceProfilesState,
    noneLabel: String,
    stockLabel: String
): String = when (profileId) {
    null -> noneLabel
    PerformanceProfile.STOCK_ID -> stockLabel
    else -> state.profile(profileId)?.name ?: noneLabel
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
        LocalArgosyTheme.current.textFaint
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
    val resources = LocalContext.current.resources
    return stringResource(
        R.string.settings_perf_profiles_summary,
        joinCpuGhz(resources, cpuMaxKhz, Locale.getDefault()),
        gpuMhz(gpuMaxHz)
    )
}

@Composable
private fun PerformanceProfilesModals(state: PerformanceProfilesState, viewModel: SettingsViewModel) {
    val resources = LocalContext.current.resources
    val configuration = LocalConfiguration.current
    val actionLabels = remember(resources, configuration) {
        PerformanceProfileAction.entries.map { resources.getString(it.labelRes) }
    }
    state.profile(state.optionsFor)?.let { profile ->
        CustomTileMenuModal(
            header = stringResource(R.string.settings_perf_profiles_options_header),
            title = profile.name,
            entries = actionLabels,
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
    val layout = remember(editor.limits) { createPerformanceEditorLayout(editor) }
    val visibleItems = remember(layout) { layout.visibleItems(Unit) }

    SectionPaneLayout(
        items = visibleItems,
        sections = emptyList(),
        focusedIndex = uiState.focusedIndex,
        focusToListIndex = { layout.focusToListIndex(it, Unit) },
        itemKey = { it.key },
        isNavItem = { false },
        onSectionTap = {},
        modifier = Modifier.fillMaxSize().padding(Dimens.spacingMd),
        verticalArrangement = Arrangement.spacedBy(Dimens.spacingSm)
    ) { item ->
        val isFocused = uiState.focusedIndex == layout.focusIndexOf(item, Unit)
        when (item) {
            is PerformanceEditorItem.Limit -> TrackSliderPreference(
                title = clockLimitLabel(item.limit, EDITOR_LIMIT_STRINGS),
                value = item.limit.index.toFloat(),
                maxValue = item.limit.steps.lastIndex.toFloat(),
                isFocused = isFocused,
                valueLabel = clockLimitValue(item.limit, EDITOR_LIMIT_STRINGS),
                locked = item.limit.steps.size <= 1,
                onValueChange = { viewModel.setPerformanceLimitIndex(item.row, it.roundToInt()) }
            )

            PerformanceEditorItem.Save -> ActionPreference(
                title = stringResource(R.string.settings_perf_editor_save_title),
                subtitle = if (editor.dirty) {
                    null
                } else {
                    stringResource(R.string.settings_perf_editor_save_subtitle_clean)
                },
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

private val EDITOR_LIMIT_STRINGS = ClockLimitStrings(
    gpu = R.string.settings_perf_editor_limit_gpu,
    core = R.string.settings_perf_editor_limit_core,
    cores = R.string.settings_perf_editor_limit_cores,
    stock = R.string.settings_perf_editor_limit_stock,
    mhz = R.string.settings_perf_editor_limit_mhz,
    ghz = R.string.settings_perf_editor_limit_ghz
)
