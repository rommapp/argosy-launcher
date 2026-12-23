package com.nendo.argosy.ui.screens.settings.menu

import androidx.annotation.StringRes
import com.nendo.argosy.ui.input.InputResult
import com.nendo.argosy.ui.screens.settings.SettingsUiState
import com.nendo.argosy.ui.screens.settings.SettingsViewModel

/**
 * Rows under one heading. [key] is unique within the section and prefixes the keys of the group's
 * heading and spacer.
 */
internal class SettingsGroup(
    val key: String,
    @StringRes val titleRes: Int,
    val items: List<SettingsItem>
)

/**
 * The rows of one settings section. Drawing, touch, gamepad input, focus limits and search all
 * read this list.
 *
 * [spacedGroups] puts a spacer above every group after the first. The pane rebuilds its drawn rows
 * only when [shownRowsKey] returns a different value; focus and input always use the live state.
 */
internal class SettingsSectionList(
    groups: List<SettingsGroup>,
    spacedGroups: Boolean = false,
    val shownRowsKey: (SettingsUiState) -> Any = { Unit }
) {
    val layout: SettingsLayout<SettingsItem, SettingsUiState>

    init {
        val itemsByGroup: List<Pair<String, List<SettingsItem>>> = groups.mapIndexed { index, group ->
            val leading = listOfNotNull<SettingsItem>(
                if (spacedGroups && index > 0) SettingsItem.GroupSpacer("${group.key}Spacer") else null,
                SettingsItem.Header("${group.key}Header", group.titleRes)
            )
            group.key to (leading + group.items)
        }
        val titleResByGroup = groups.associate { it.key to it.titleRes }
        val groupKeyByItemKey = itemsByGroup
            .flatMap { (groupKey, items) -> items.map { it.key to groupKey } }
            .toMap()
        layout = SettingsLayout(
            allItems = itemsByGroup.flatMap { it.second },
            isFocusable = { it is SettingsRow },
            visibleWhen = { item, state -> item.visibleWhen(state) },
            sectionOf = { groupKeyByItemKey[it.key] },
            sectionTitleRes = { titleResByGroup[it] }
        )
    }

    fun confirm(viewModel: SettingsViewModel, state: SettingsUiState): InputResult =
        focusedRow(state)?.confirm(viewModel, state) ?: InputResult.HANDLED

    fun adjust(viewModel: SettingsViewModel, state: SettingsUiState, direction: Int): InputResult =
        focusedRow(state)?.adjust(viewModel, state, direction) ?: InputResult.UNHANDLED

    private fun focusedRow(state: SettingsUiState): SettingsRow? =
        layout.itemAtFocusIndex(state.focusedIndex, state) as? SettingsRow
}
