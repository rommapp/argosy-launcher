package com.nendo.argosy.ui.components

import com.nendo.argosy.R
import com.nendo.argosy.data.local.entity.PageAudioKind
import com.nendo.argosy.data.local.entity.PageBackgroundKind
import com.nendo.argosy.domain.model.HomeScrollAxis
import com.nendo.argosy.domain.model.HomeTileTargetRef
import com.nendo.argosy.domain.model.sectionHolding

/**
 * What the full-screen picker draws for the picker [CustomGridState.activePicker] names, or null
 * when none is open.
 */
fun CustomGridState.pickerUi(): FullScreenPickerUi? = when (activePicker) {
    GridPickerKind.TILE -> tilePickerUi()
    GridPickerKind.PAGE -> pageChooser?.let { pageChooserUi(it) }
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

private fun CustomGridState.pageChooserUi(chooser: PageChooserState): FullScreenPickerUi {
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
                isHeader = entry.isHeader,
                themeTitle = entry.themeLabel,
                themeSubtitle = entry.themeSubtitle,
                isCurrent = isCurrentEntry(chooser, entry)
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

/**
 * Whether the Music chooser for [chooser] offers the sound of a video tile: the page or section it
 * sets holds a media tile, or already plays one.
 */
fun CustomGridState.offersTileAudio(chooser: PageChooserState): Boolean {
    if (chooserSettings(chooser).audioKind == PageAudioKind.TILE) return true
    val axis = scrollAxis
    val section = chooser.sectionStart
    val tiles = if (axis == null || section == null) {
        tilesOnPage(chooser.page)
    } else {
        tilesOnPage(chooser.page).filter { tile ->
            val line = if (axis == HomeScrollAxis.VERTICAL) tile.rect.rowIndex else tile.rect.columnIndex
            sectionHolding(line, sectionSettings.keys) == section
        }
    }
    return tiles.any { it.target is HomeTileTargetRef.Media || it.target is HomeTileTargetRef.LocalMedia }
}

/**
 * Whether [entry] is the choice already in effect for what [chooser] decorates. The decor chooser
 * places a new picture each time and has no current row.
 */
fun CustomGridState.isCurrentEntry(chooser: PageChooserState, entry: PageChooserEntry): Boolean {
    if (chooser.kind == PageChooserKind.DECOR) return false
    val action = entry.action ?: return false
    return isCurrentChoice(action, chooserSettings(chooser), chooser.gameId, focusedCollection?.focusGameId)
}

fun CustomGridState.sharedBackdropActions(chooser: PageChooserState): List<PageChooserAction> =
    sharedBackdropActions(chooserSettings(chooser), defaultBackdrop)

fun CustomGridState.initialChooserFocus(chooser: PageChooserState, entries: List<PageChooserEntry>): Int =
    initialChoiceIndex(entries, isCurrent = { isCurrentEntry(chooser, it) }, isChoosable = { !it.isHeader })

private fun CustomGridState.chooserSettings(chooser: PageChooserState): GridPageSettings {
    val section = chooser.sectionStart
    return if (section != null) {
        sectionSettings[section] ?: GridPageSettings()
    } else {
        pageSettings[chooser.page] ?: GridPageSettings()
    }
}

/**
 * Whether choosing [action] would leave [settings] as they are: the backdrop, sound or focus game
 * already in effect. [openedGameId] is the game whose artwork the chooser lists, null at its root.
 */
fun isCurrentChoice(
    action: PageChooserAction,
    settings: GridPageSettings,
    openedGameId: Long?,
    focusGameId: Long?
): Boolean = when (action) {
    PageChooserAction.UseLauncherMusic -> settings.audioKind == PageAudioKind.GLOBAL
    PageChooserAction.UseSilence -> settings.audioKind == PageAudioKind.SILENT
    PageChooserAction.UseTileAudio -> settings.audioKind == PageAudioKind.TILE
    is PageChooserAction.UseTrack -> settings.audioKind == PageAudioKind.THEME && settings.audioPath == action.path
    PageChooserAction.ClearBackdrop -> settings.backgroundKind == PageBackgroundKind.NONE
    PageChooserAction.UseCoverGlow -> settings.backgroundKind == PageBackgroundKind.COVER_GLOW
    PageChooserAction.OpenFileBrowser -> settings.backgroundKind == PageBackgroundKind.FILE
    PageChooserAction.BrowseGameArt -> settings.backgroundKind == PageBackgroundKind.GAME_ART
    is PageChooserAction.OpenGameArt ->
        settings.backgroundKind == PageBackgroundKind.GAME_ART && settings.backgroundGameId == action.gameId
    is PageChooserAction.UseArt ->
        settings.backgroundKind == PageBackgroundKind.GAME_ART && settings.backgroundPath == action.path
    PageChooserAction.UseGameBackground -> settings.backgroundKind == PageBackgroundKind.GAME_ART &&
        settings.backgroundPath == null && openedGameId != null && settings.backgroundGameId == openedGameId
    is PageChooserAction.UseFocusGame -> action.gameId == focusGameId
    is PageChooserAction.UseDecorArt -> false
    PageChooserAction.UseBackdropForAllPages,
    PageChooserAction.UseDefaultBackdrop,
    PageChooserAction.ClearDefaultBackdrop -> false
}

private fun CustomGridState.folderChooserUi(chooser: FolderChooserState): FullScreenPickerUi =
    FullScreenPickerUi(
        kind = GridPickerKind.FOLDER,
        titleRes = R.string.ui_folder_chooser_title,
        rows = listOf(
            PickerRow(
                key = "folder:new",
                titleRes = R.string.ui_folder_chooser_new,
                subtitleRes = R.string.ui_folder_chooser_new_subtitle
            )
        ) +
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
