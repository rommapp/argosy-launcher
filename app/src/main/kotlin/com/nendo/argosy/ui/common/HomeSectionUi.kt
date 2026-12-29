package com.nendo.argosy.ui.common

import androidx.annotation.StringRes
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Category
import androidx.compose.material.icons.outlined.CollectionsBookmark
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.Group
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.HourglassEmpty
import androidx.compose.material.icons.outlined.LibraryAdd
import androidx.compose.material.icons.outlined.Movie
import androidx.compose.material.icons.outlined.PlayCircle
import androidx.compose.material.icons.outlined.Replay
import androidx.compose.material.icons.outlined.SkipNext
import androidx.compose.material.icons.outlined.SportsEsports
import androidx.compose.ui.graphics.vector.ImageVector
import com.nendo.argosy.R
import com.nendo.argosy.domain.model.HomeColumnTheme
import com.nendo.argosy.domain.model.HomeLayoutKind
import com.nendo.argosy.domain.model.HomeMediaColumnKind
import com.nendo.argosy.domain.model.HomeSectionGroup
import com.nendo.argosy.domain.model.HomeSectionKey

/**
 * What [layout] calls a section the app itself names, or null for one named after something in the
 * library.
 */
@StringRes
fun HomeSectionKey.labelRes(layout: HomeLayoutKind): Int? =
    if (theme == HomeColumnTheme.CONTINUE && layout != HomeLayoutKind.COLUMNS) {
        R.string.home_breadcrumb_continue
    } else {
        theme?.labelRes ?: media?.labelRes ?: R.string.home_breadcrumb_overview.takeIf { this == HomeSectionKey.OVERVIEW }
    }

/**
 * What kind of thing a section is, for the kinds that have a section each.
 */
@get:StringRes
val HomeSectionGroup.kindRes: Int?
    get() = when (this) {
        HomeSectionGroup.PLATFORM -> R.string.home_sections_kind_platform
        HomeSectionGroup.COLLECTION -> R.string.home_sections_kind_collection
        HomeSectionGroup.LIBRARY -> R.string.home_sections_kind_library
        HomeSectionGroup.OVERVIEW, HomeSectionGroup.THEME, HomeSectionGroup.MEDIA -> null
    }

val HomeSectionKey.icon: ImageVector
    get() = when (group) {
        HomeSectionGroup.OVERVIEW -> Icons.Outlined.GridView
        HomeSectionGroup.THEME -> theme?.icon ?: Icons.Outlined.Category
        HomeSectionGroup.MEDIA -> when (media) {
            HomeMediaColumnKind.NEXT_UP -> Icons.Outlined.SkipNext
            HomeMediaColumnKind.CONTINUE_WATCHING, null -> Icons.Outlined.PlayCircle
        }
        HomeSectionGroup.LIBRARY -> Icons.Outlined.Movie
        HomeSectionGroup.COLLECTION -> Icons.Outlined.CollectionsBookmark
        HomeSectionGroup.PLATFORM, null -> Icons.Outlined.SportsEsports
    }

private val HomeColumnTheme.icon: ImageVector
    get() = when (this) {
        HomeColumnTheme.CONTINUE -> Icons.Outlined.History
        HomeColumnTheme.RECOMMENDATIONS -> Icons.Outlined.AutoAwesome
        HomeColumnTheme.PLAY_IT_AGAIN -> Icons.Outlined.Replay
        HomeColumnTheme.ALMOST_THERE -> Icons.Outlined.Flag
        HomeColumnTheme.FRIENDS_PLAYING -> Icons.Outlined.Group
        HomeColumnTheme.JUST_ADDED -> Icons.Outlined.LibraryAdd
        HomeColumnTheme.GATHERING_DUST -> Icons.Outlined.HourglassEmpty
        HomeColumnTheme.FAVORITES -> Icons.Outlined.FavoriteBorder
        HomeColumnTheme.PINNED_COLLECTION -> Icons.Outlined.CollectionsBookmark
        HomeColumnTheme.MOST_PLAYED_GENRE -> Icons.Outlined.Category
    }
