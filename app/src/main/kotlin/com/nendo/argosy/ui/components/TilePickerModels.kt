package com.nendo.argosy.ui.components

import androidx.annotation.StringRes
import com.nendo.argosy.R
import com.nendo.argosy.domain.model.HomeTileTargetRef

/**
 * What confirming a picker row does. [BROWSE_LOCAL_FILE] opens the device's file browser,
 * [OPEN_MEDIA_LIBRARY] lists one media library, and [TRACK_RA_GAME] lists the games a new
 * RetroAchievements tile can follow.
 */
enum class TilePickerAction { PLACE, BROWSE_LOCAL_FILE, OPEN_MEDIA_LIBRARY, TRACK_RA_GAME }

/**
 * One thing the add-tile picker offers. [isSeries] marks a series, which asks how it plays before
 * it is placed.
 */
data class TilePickerEntry(
    val target: HomeTileTargetRef,
    val title: String,
    val subtitle: String,
    val coverPath: String? = null,
    val packageName: String? = null,
    val posterUrl: String? = null,
    val action: TilePickerAction = TilePickerAction.PLACE,
    val isSeries: Boolean = false,
    val isLocal: Boolean = false,
    val libraryId: String? = null
) {
    val gameId: Long?
        get() = (target as? HomeTileTargetRef.Game)?.gameId

    val mediaItemId: String?
        get() = (target as? HomeTileTargetRef.Media)?.itemId

    val key: String
        get() = "$action:${libraryId ?: target}"
}

/**
 * The add-tile picker's source tabs. Which are offered is [CustomGridState.pickerCategories].
 */
enum class TilePickerCategory {
    GAMES, COLLECTIONS, APPS, MEDIA, FEATURES;

    @get:StringRes
    val labelRes: Int
        get() = when (this) {
            GAMES -> R.string.tile_picker_category_games
            COLLECTIONS -> R.string.tile_picker_category_collections
            APPS -> R.string.tile_picker_category_apps
            MEDIA -> R.string.tile_picker_category_media
            FEATURES -> R.string.tile_picker_category_features
        }
}
