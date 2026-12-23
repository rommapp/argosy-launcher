package com.nendo.argosy.ui.screens.settings.sections

import android.content.Context
import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.viewModelScope
import com.nendo.argosy.R
import com.nendo.argosy.core.input.SoundType
import com.nendo.argosy.data.local.entity.getDisplayName
import com.nendo.argosy.data.model.SortOption
import com.nendo.argosy.data.preferences.GridDensity
import com.nendo.argosy.data.preferences.LibraryLayout
import com.nendo.argosy.domain.model.PlayerCountBucket
import com.nendo.argosy.ui.common.labelRes
import com.nendo.argosy.ui.components.MultiSelectPreference
import com.nendo.argosy.ui.gamesview.GamesViewDensity
import com.nendo.argosy.ui.input.InputResult
import com.nendo.argosy.ui.screens.library.toGridDensity
import com.nendo.argosy.ui.screens.settings.DisplayState
import com.nendo.argosy.ui.screens.settings.SettingsUiState
import com.nendo.argosy.ui.screens.settings.SettingsViewModel
import com.nendo.argosy.ui.screens.settings.components.SettingsSectionPane
import com.nendo.argosy.ui.screens.settings.menu.SettingsGroup
import com.nendo.argosy.ui.screens.settings.menu.SettingsRow
import com.nendo.argosy.ui.screens.settings.menu.SettingsSectionList
import com.nendo.argosy.ui.screens.settings.menu.pickerTokenFor
import com.nendo.argosy.ui.screens.settings.menu.resourceLabel

private const val SOURCE_ALL = "ALL"
private const val SOURCE_PLAYABLE = "PLAYABLE"
private const val SOURCE_FAVORITES = "FAVORITES"
private val SOURCES = listOf(SOURCE_ALL, SOURCE_PLAYABLE, SOURCE_FAVORITES)

private const val DEFAULT_REGION_KEY = "libraryDefaultRegion"

private val SORT_POSITIONS = (0 until SortOption.entries.size * 2).toList()

private val PLAYER_BUCKETS: List<PlayerCountBucket?> = listOf<PlayerCountBucket?>(null) + PlayerCountBucket.entries

private data class LibraryPlatformOption(val id: Long, val name: String)

internal val librarySettings = SettingsSectionList(
    compactHeadings = true,
    groups = listOf(
        SettingsGroup(
            key = "libraryLayout",
            titleRes = R.string.settings_library_section_layout,
            items = listOf(
                SettingsRow.Choice(
                    key = "libraryLayout",
                    labelRes = R.string.settings_library_layout_title,
                    options = LibraryLayout.entries,
                    optionLabelRes = ::libraryLayoutLabelRes,
                    current = { it.display.libraryLayout },
                    change = { vm, layout -> vm.displayDelegate.setLibraryLayout(vm.viewModelScope, layout) }
                ),
                SettingsRow.Choice(
                    key = "libraryGridDensity",
                    labelRes = R.string.settings_library_grid_density_title,
                    options = GamesViewDensity.entries.map { it.toGridDensity() },
                    optionLabelRes = ::gridDensityLabelRes,
                    current = { it.display.gridDensity },
                    change = { vm, density -> vm.displayDelegate.setGridDensity(vm.viewModelScope, density) },
                    visibleWhen = { it.display.libraryLayout == LibraryLayout.GRID }
                ),
                SettingsRow.Choice(
                    key = "libraryBoxArt",
                    labelRes = R.string.settings_library_box_art_title,
                    options = listOf(false, true),
                    optionLabelRes = ::libraryBoxArtLabelRes,
                    current = { it.display.libraryBoxArt3d },
                    change = { vm, enabled -> vm.displayDelegate.setLibraryBoxArt3d(vm.viewModelScope, enabled) },
                    subtitle = { stringResource(R.string.settings_library_box_art_subtitle) },
                    visibleWhen = {
                        it.display.libraryLayout == LibraryLayout.GRID &&
                            (it.display.box3dCapableGames > 0 || it.display.libraryBoxArt3d)
                    }
                )
            )
        ),
        SettingsGroup(
            key = "libraryDefaults",
            titleRes = R.string.settings_library_section_defaults,
            items = listOf(
                SettingsRow.ListChoice(
                    key = "libraryDefaultSort",
                    labelRes = R.string.settings_library_default_sort_title,
                    options = { SORT_POSITIONS },
                    optionLabel = ::librarySortLabel,
                    current = { librarySortPosition(it.display) },
                    step = { vm, places -> vm.displayDelegate.cycleLibraryDefaultSort(vm.viewModelScope, places) },
                    select = { vm, position ->
                        vm.displayDelegate.setLibraryDefaultSortIndex(vm.viewModelScope, position)
                    }
                ),
                SettingsRow.Toggle(
                    key = "sortInstalledFirst",
                    labelRes = R.string.settings_library_installed_first_title,
                    isOn = { it.display.sortInstalledFirst },
                    change = { vm, on -> vm.displayDelegate.setSortInstalledFirst(vm.viewModelScope, on) }
                ),
                SettingsRow.Toggle(
                    key = "sortFavoritesFirst",
                    labelRes = R.string.settings_library_favorites_first_title,
                    isOn = { it.display.sortFavoritesFirst },
                    change = { vm, on -> vm.displayDelegate.setSortFavoritesFirst(vm.viewModelScope, on) }
                ),
                SettingsRow.ListChoice<LibraryPlatformOption?>(
                    key = "libraryDefaultPlatform",
                    labelRes = R.string.settings_library_default_platform_title,
                    options = ::libraryPlatformOptions,
                    optionLabel = { context, platform ->
                        platform?.name ?: context.getString(R.string.settings_library_default_platform_all)
                    },
                    current = { state ->
                        libraryPlatformOptions(state).firstOrNull { it?.id == state.display.libraryDefaultPlatformId }
                    },
                    step = { vm, places ->
                        vm.displayDelegate.cycleLibraryDefaultPlatform(
                            vm.viewModelScope,
                            places,
                            libraryPlatformOptions(vm.uiState.value).map { it?.id }
                        )
                    },
                    select = { vm, platform ->
                        vm.displayDelegate.setLibraryDefaultPlatform(vm.viewModelScope, platform?.id)
                    }
                ),
                SettingsRow.Choice(
                    key = "libraryDefaultSource",
                    labelRes = R.string.settings_library_default_source_title,
                    options = SOURCES,
                    optionLabelRes = ::librarySourceLabelRes,
                    current = { state -> state.display.libraryDefaultSource.takeIf { it in SOURCES } ?: SOURCE_ALL },
                    change = { vm, source -> vm.displayDelegate.setLibraryDefaultSource(vm.viewModelScope, source) }
                ),
                defaultRegionRow(),
                SettingsRow.ListChoice(
                    key = "libraryDefaultPlayers",
                    labelRes = R.string.settings_library_default_players_title,
                    options = { PLAYER_BUCKETS },
                    optionLabel = resourceLabel(::libraryPlayersLabelRes),
                    current = { it.display.libraryDefaultPlayers },
                    step = { vm, places -> vm.displayDelegate.cycleLibraryDefaultPlayers(vm.viewModelScope, places) },
                    select = { vm, bucket -> vm.displayDelegate.setLibraryDefaultPlayers(vm.viewModelScope, bucket) }
                )
            )
        )
    )
)

@Composable
fun LibrarySection(uiState: SettingsUiState, viewModel: SettingsViewModel) {
    SettingsSectionPane(librarySettings, uiState, viewModel)
}

private fun defaultRegionRow() = SettingsRow.Custom(
    key = DEFAULT_REGION_KEY,
    labelRes = R.string.settings_library_default_region_title,
    onConfirm = { vm, _ ->
        vm.requestEnumPicker(DEFAULT_REGION_KEY)
        InputResult.handled(SoundType.OPEN_MODAL)
    },
    onAdjust = { _, _, _ -> InputResult.UNHANDLED },
    content = { uiState, viewModel, isFocused, _ ->
        val regions = uiState.display.libraryRegionOptions
        val chosen = uiState.display.libraryDefaultRegions
        MultiSelectPreference(
            title = stringResource(R.string.settings_library_default_region_title),
            value = regionSummary(chosen),
            isFocused = isFocused,
            options = regions,
            selected = remember(regions, chosen) { regions.indices.filter { regions[it] in chosen }.toSet() },
            onToggle = {
                viewModel.displayDelegate.toggleLibraryDefaultRegion(viewModel.viewModelScope, regions[it])
            },
            emptyText = stringResource(R.string.settings_library_default_region_none_available),
            pickerRequestToken = uiState.pickerTokenFor(DEFAULT_REGION_KEY)
        )
    }
)

@Composable
private fun regionSummary(selected: Set<String>): String = when (selected.size) {
    0 -> stringResource(R.string.settings_library_default_region_any)
    1 -> selected.first()
    else -> pluralStringResource(R.plurals.settings_library_default_region_count, selected.size, selected.size)
}

private fun libraryPlatformOptions(state: SettingsUiState): List<LibraryPlatformOption?> =
    listOf<LibraryPlatformOption?>(null) + state.emulators.platforms
        .filter { it.platform.syncEnabled }
        .map { LibraryPlatformOption(it.platform.id, it.platform.getDisplayName()) }
        .sortedBy { it.name }

private fun librarySortPosition(display: DisplayState): Int {
    val option = SortOption.entries.firstOrNull { it.name == display.libraryDefaultSort } ?: SortOption.TITLE
    val descending = display.libraryDefaultSortDescending ?: option.defaultDescending
    return option.ordinal * 2 + if (descending) 1 else 0
}

private fun librarySortLabel(context: Context, position: Int): String = context.getString(
    if (position % 2 == 1) {
        R.string.settings_library_default_sort_value_descending
    } else {
        R.string.settings_library_default_sort_value_ascending
    },
    context.getString(SortOption.entries[position / 2].labelRes)
)

@StringRes
private fun libraryPlayersLabelRes(bucket: PlayerCountBucket?): Int = when (bucket) {
    null -> R.string.settings_library_default_players_any
    PlayerCountBucket.ONE -> R.string.settings_library_default_players_one
    PlayerCountBucket.TWO -> R.string.settings_library_default_players_two
    PlayerCountBucket.THREE -> R.string.settings_library_default_players_three
    PlayerCountBucket.FOUR_PLUS -> R.string.settings_library_default_players_four_plus
}

@StringRes
private fun librarySourceLabelRes(source: String): Int = when (source) {
    SOURCE_PLAYABLE -> R.string.source_filter_playable
    SOURCE_FAVORITES -> R.string.source_filter_favorites
    else -> R.string.source_filter_all
}

@StringRes
private fun libraryLayoutLabelRes(layout: LibraryLayout): Int = when (layout) {
    LibraryLayout.GRID -> R.string.settings_library_layout_grid
    LibraryLayout.LIST -> R.string.settings_library_layout_list
}

@StringRes
private fun libraryBoxArtLabelRes(is3d: Boolean): Int =
    if (is3d) R.string.settings_library_box_art_option_3d else R.string.settings_library_box_art_option_2d

@StringRes
private fun gridDensityLabelRes(density: GridDensity): Int = when (density) {
    GridDensity.SPACIOUS -> R.string.settings_library_grid_density_large
    GridDensity.NORMAL -> R.string.settings_library_grid_density_medium
    GridDensity.COMPACT -> R.string.settings_library_grid_density_small
}
