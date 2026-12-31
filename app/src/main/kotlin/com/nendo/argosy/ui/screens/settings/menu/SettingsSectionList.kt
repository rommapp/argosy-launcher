package com.nendo.argosy.ui.screens.settings.menu

import androidx.annotation.StringRes
import com.nendo.argosy.domain.model.HomeLayoutKind
import com.nendo.argosy.ui.input.InputResult
import com.nendo.argosy.ui.screens.settings.SettingsUiState
import com.nendo.argosy.ui.screens.settings.SettingsViewModel

/**
 * Rows under one heading. [key] is unique within the section and prefixes the keys of the group's
 * heading and spacer. A null [titleRes] leaves the group unnamed and without a heading;
 * [drawsHeading] false names the group and draws no heading.
 */
internal class SettingsGroup(
    val key: String,
    @StringRes val titleRes: Int?,
    val items: List<SettingsItem>,
    val drawsHeading: Boolean = true
)

internal class SettingsSectionList(
    groups: List<SettingsGroup>,
    spacedGroups: Boolean = false,
    val compactHeadings: Boolean = false,
    val focusesOnTouch: Boolean = false,
    val wideRowGaps: Boolean = false,
    val stackedChoices: Boolean = false,
    private val normalLookOnly: Set<String> = emptySet()
) {
    val layout: SettingsLayout<SettingsItem, SettingsUiState>

    init {
        val itemsByGroup: List<Pair<String, List<SettingsItem>>> = groups.mapIndexed { index, group ->
            val leading = listOfNotNull<SettingsItem>(
                if (spacedGroups && index > 0) {
                    SettingsItem.GroupSpacer("${group.key}Spacer")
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
        val spaced = itemsByGroup.mapNotNull { (_, items) ->
            items.firstOrNull { it is SettingsItem.GroupSpacer }?.let { spacer ->
                spacer.key to items.filter { it !is SettingsItem.GroupSpacer && it !is SettingsItem.Header }
            }
        }.toMap()
        fun shows(item: SettingsItem, state: SettingsUiState): Boolean =
            item.visibleWhen(state) && !(item.key in normalLookOnly && state.isInPixels)
        layout = SettingsLayout(
            allItems = itemsByGroup.flatMap { it.second },
            isFocusable = { it is SettingsRow },
            visibleWhen = { item, state ->
                shows(item, state) && spaced[item.key]?.any { shows(it, state) } != false
            },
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

internal val SettingsUiState.isInPixels: Boolean
    get() = display.homeLayout.selected == HomeLayoutKind.RETRO
