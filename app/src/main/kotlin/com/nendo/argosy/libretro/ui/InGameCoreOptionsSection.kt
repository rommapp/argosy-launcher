package com.nendo.argosy.libretro.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.nendo.argosy.R
import com.nendo.argosy.ui.components.CyclePreference
import com.nendo.argosy.ui.components.FocusedScroll
import com.nendo.argosy.ui.components.InfoPreference
import com.nendo.argosy.ui.components.SwitchPreference
import com.nendo.argosy.ui.primitives.EnumForm
import com.nendo.argosy.ui.primitives.enumForm
import com.nendo.argosy.ui.screens.settings.CoreOptionViewItem
import com.nendo.argosy.ui.theme.Dimens

internal fun CoreOptionViewItem.pickLabels(): List<String> = values.map { displayValueFor(it) }

internal fun CoreOptionViewItem.currentValueIndex(): Int = values.indexOf(currentValue).coerceAtLeast(0)

internal fun coreOptionForm(option: CoreOptionViewItem): EnumForm? {
    if (option.isHeldByDualScreen || option.values.size < 2) return null
    return enumForm(option.pickLabels())
}

@Composable
internal fun InGameCoreOptionsSection(
    options: List<CoreOptionViewItem>,
    focusedIndex: Int,
    onStep: (String, Int) -> Unit,
    onOpenList: (CoreOptionViewItem) -> Unit,
    onReset: (String) -> Unit,
    listState: LazyListState,
    perGameToggleVisible: Boolean = false,
    perGameEnabled: Boolean = false,
    onTogglePerGame: (Boolean) -> Unit = {}
) {
    FocusedScroll(listState = listState, focusedIndex = focusedIndex)

    val offset = if (perGameToggleVisible) 1 else 0

    LazyColumn(
        state = listState,
        modifier = Modifier
            .fillMaxSize()
            .padding(Dimens.spacingMd),
        verticalArrangement = Arrangement.spacedBy(Dimens.spacingSm)
    ) {
        if (perGameToggleVisible) {
            item(key = "__per_game_settings_toggle__") {
                SwitchPreference(
                    title = stringResource(R.string.ingame_coreoptions_per_game_title),
                    subtitle = if (perGameEnabled) {
                        stringResource(R.string.ingame_coreoptions_per_game_subtitle_on)
                    } else {
                        stringResource(R.string.ingame_coreoptions_per_game_subtitle_off)
                    },
                    isEnabled = perGameEnabled,
                    isFocused = focusedIndex == 0,
                    onToggle = onTogglePerGame
                )
            }
        }
        itemsIndexed(options, key = { _, option -> option.key }) { index, option ->
            val isFocused = index + offset == focusedIndex
            if (option.isHeldByDualScreen) {
                InfoPreference(
                    title = option.displayName,
                    value = option.displayValue,
                    isFocused = isFocused,
                    subtitle = stringResource(R.string.ingame_coreoptions_held_by_dual_screen)
                )
                return@itemsIndexed
            }
            val currentIndex = option.currentValueIndex()
            when (coreOptionForm(option)) {
                EnumForm.Pill -> CyclePreference(
                    title = option.displayName,
                    value = option.displayValue,
                    isFocused = isFocused,
                    subtitle = option.description,
                    showResetButton = option.isOverridden && isFocused,
                    onReset = { onReset(option.key) },
                    options = option.pickLabels(),
                    selectedIndex = currentIndex,
                    onSelect = { onStep(option.key, it - currentIndex) }
                )
                EnumForm.List -> CyclePreference(
                    title = option.displayName,
                    value = option.displayValue,
                    isFocused = isFocused,
                    onClick = { onOpenList(option) },
                    subtitle = option.description,
                    showResetButton = option.isOverridden && isFocused,
                    onReset = { onReset(option.key) }
                )
                null -> InfoPreference(
                    title = option.displayName,
                    value = option.displayValue,
                    isFocused = isFocused,
                    subtitle = option.description
                )
            }
        }
    }
}
