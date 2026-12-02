package com.nendo.argosy.ui.components

import com.nendo.argosy.R
import com.nendo.argosy.domain.model.HomeTileTargetRef

/**
 * What the full-screen picker draws for the picker [CustomGridState.activePicker] names, or null
 * when none is open.
 */
fun CustomGridState.pickerUi(): FullScreenPickerUi? = when (activePicker) {
    GridPickerKind.TILE -> tilePickerUi()
    GridPickerKind.PAGE -> pageChooser?.let(::pageChooserUi)
    GridPickerKind.FOLDER -> folderChooser?.let { folderChooserUi(it) }
    GridPickerKind.FILTER -> filterPicker?.let(::filterPickerUi)
    null -> null
}

private fun CustomGridState.tilePickerUi(): FullScreenPickerUi {
    val tracking = pickerPurpose == TilePickerPurpose.TRACK_RA_GAME
    val categories = pickerCategories
    return FullScreenPickerUi(
        kind = GridPickerKind.TILE,
        titleRes = if (tracking) R.string.ui_tile_picker_title_track_game else R.string.ui_tile_picker_title,
        tabs = categories.map { PickerTab(it.name, it.labelRes) },
        tabIndex = categories.indexOf(pickerCategory).coerceAtLeast(0),
        tabsFocused = pickerTabsFocused,
        rows = pickerEntries.map { entry ->
            PickerRow(
                key = entry.key,
                title = entry.title,
                subtitle = entry.subtitle,
                imagePath = entry.coverPath,
                posterUrl = entry.posterUrl,
                packageName = entry.packageName,
                needsDownload = tracking && !entry.isLocal
            )
        },
        focusIndex = pickerFocusIndex,
        search = PickerSearch(pickerQuery, pickerSearchFocused, pickerKeyboardOpen),
        emptyRes = when {
            pickerQuery.isNotBlank() -> R.string.ui_tile_picker_empty_search
            tracking -> R.string.ui_tile_picker_empty_ra_games
            pickerCategory == TilePickerCategory.GAMES -> R.string.ui_tile_picker_empty_games
            pickerCategory == TilePickerCategory.COLLECTIONS -> R.string.ui_tile_picker_empty_collections
            pickerCategory == TilePickerCategory.APPS -> R.string.ui_tile_picker_empty_apps
            pickerCategory == TilePickerCategory.MEDIA -> R.string.ui_tile_picker_empty_media
            else -> R.string.ui_tile_picker_empty_features
        },
        jumpsByLetter = true
    )
}

private fun pageChooserUi(chooser: PageChooserState): FullScreenPickerUi {
    val focused = chooser.entries.getOrNull(chooser.focusIndex)?.takeIf { !chooser.searchFocused }
    return FullScreenPickerUi(
        kind = GridPickerKind.PAGE,
        titleRes = chooser.titleRes,
        title = if (chooser.titleRes == null) chooser.gameTitle.orEmpty() else "",
        subtitleRes = chooser.subtitleRes,
        rows = chooser.entries.mapIndexed { index, entry ->
            PickerRow(
                key = "page:$index",
                title = entry.label,
                subtitle = entry.subtitle,
                imagePath = entry.previewPath,
                isHeader = entry.isHeader
            )
        },
        focusIndex = chooser.focusIndex,
        search = if (chooser.offersSearch) {
            PickerSearch(
                query = chooser.query,
                focused = chooser.searchFocused,
                keyboardOpen = chooser.searchKeyboardOpen,
                placeholderRes = R.string.ui_page_chooser_search_placeholder
            )
        } else {
            null
        },
        isLoading = chooser.isLoading,
        emptyRes = R.string.ui_page_chooser_empty,
        previewPath = focused?.previewPath?.takeIf { chooser.kind == PageChooserKind.DECOR }
    )
}

private fun CustomGridState.folderChooserUi(chooser: FolderChooserState): FullScreenPickerUi =
    FullScreenPickerUi(
        kind = GridPickerKind.FOLDER,
        titleRes = R.string.ui_folder_chooser_title,
        rows = listOf(PickerRow(key = "folder:new", titleRes = R.string.ui_folder_chooser_new)) +
            folderChooserTargets.map { folder ->
                PickerRow(
                    key = "folder:${folder.id}",
                    title = (folder.target as? HomeTileTargetRef.Folder)?.name.orEmpty()
                )
            },
        focusIndex = chooser.focusIndex,
        emptyRes = R.string.ui_page_chooser_empty
    )

private fun filterPickerUi(picker: FilterPickerState): FullScreenPickerUi = FullScreenPickerUi(
    kind = GridPickerKind.FILTER,
    titleRes = picker.titleRes,
    rows = listOf(PickerRow(key = "filter:done", titleRes = R.string.ui_feature_setup_done)) +
        picker.options.map { option ->
            PickerRow(
                key = "filter:${option.key}",
                title = option.label,
                titleRes = option.labelRes,
                checked = option.key in picker.selected
            )
        },
    focusIndex = picker.focusIndex,
    isLoading = picker.isLoading,
    emptyRes = R.string.ui_page_chooser_empty
)
