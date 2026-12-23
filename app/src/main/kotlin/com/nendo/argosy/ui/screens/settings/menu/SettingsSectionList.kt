package com.nendo.argosy.ui.screens.settings.menu

import androidx.annotation.StringRes
import com.nendo.argosy.ui.input.InputResult
import com.nendo.argosy.ui.screens.settings.SettingsUiState
import com.nendo.argosy.ui.screens.settings.SettingsViewModel

/**
 * Rows under one heading. [key] is unique within the section and prefixes the keys of the group's
 * heading and spacer. A null [titleRes] leaves the group unnamed and without a heading;
 * [drawsHeading] false names the group and draws no heading. In a section with spaced groups,
 * [spacerWhen] decides whether the spacer above this group shows.
 */
internal class SettingsGroup(
    val key: String,
    @StringRes val titleRes: Int?,
    val items: List<SettingsItem>,
    val drawsHeading: Boolean = true,
    val spacerWhen: (SettingsUiState) -> Boolean = { true }
)

/**
 * The rows of one settings section. Drawing, touch, gamepad input, focus limits and search all
 * read this list.
 *
 * [spacedGroups] puts a spacer above every group after the first. [compactHeadings] draws headings
 * indented and without vertical padding. [pinnedHeadings] keeps the current group's heading at the
 * top of the list while its rows scroll. [focusesOnTouch] focuses a switch, choice or slider when
 * touch changes it. [wideRowGaps] draws a larger gap between items.
 */
internal class SettingsSectionList(
    groups: List<SettingsGroup>,
    spacedGroups: Boolean = false,
    val compactHeadings: Boolean = false,
    val pinnedHeadings: Boolean = true,
    val focusesOnTouch: Boolean = false,
    val wideRowGaps: Boolean = false
) {
    val layout: SettingsLayout<SettingsItem, SettingsUiState>

    init {
        val itemsByGroup: List<Pair<String, List<SettingsItem>>> = groups.mapIndexed { index, group ->
            val leading = listOfNotNull<SettingsItem>(
                if (spacedGroups && index > 0) {
                    SettingsItem.GroupSpacer("${group.key}Spacer", group.spacerWhen)
                } else {
                    null
                },
                group.titleRes?.takeIf { group.drawsHeading }?.let { SettingsItem.Header("${group.key}Header", it) }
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

    fun focusedRow(state: SettingsUiState): SettingsRow? =
        layout.itemAtFocusIndex(state.focusedIndex, state) as? SettingsRow
}
