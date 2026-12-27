package com.nendo.argosy.ui.screens.media.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.nendo.argosy.R
import com.nendo.argosy.ui.components.materialColor
import com.nendo.argosy.ui.screens.media.MediaBackdropSettings
import com.nendo.argosy.ui.screens.media.MediaItemUi
import com.nendo.argosy.ui.screens.media.episodeLabel
import com.nendo.argosy.ui.screens.media.formatRuntime
import com.nendo.argosy.ui.screens.media.runtimeLabel
import com.nendo.argosy.ui.theme.SurfaceRole
import com.nendo.argosy.ui.theme.generated.ComponentDefaults

internal const val MEDIA_FACT_SEPARATOR = " · "

fun mediaLibraryIsCompact(height: Dp): Boolean = height < ComponentDefaults.MediaLibrary.compactMaxHeightDp.dp

/**
 * The focused item's art across the page, dimmed as Home dims a game's behind its grid.
 */
@Composable
fun MediaLibraryArt(imageUrl: String, settings: MediaBackdropSettings, modifier: Modifier = Modifier) {
    if (imageUrl.isBlank()) return
    val dim = materialColor(SurfaceRole.CANVAS).copy(alpha = ComponentDefaults.GamesView.homeArtScrimAlpha)
    Box(modifier = modifier.fillMaxSize()) {
        MediaBackdrop(imageUrl = imageUrl, settings = settings, modifier = Modifier.fillMaxSize())
        Box(modifier = Modifier.fillMaxSize().background(dim))
    }
}

/**
 * One line of facts for [item]: the episode code or year, the runtime or season count, and the
 * time left when it was stopped part way.
 */
@Composable
fun mediaItemFacts(item: MediaItemUi): String {
    val context = LocalContext.current
    val seasons = item.childCount?.takeIf { item.isSeries && it > 0 }
        ?.let { pluralStringResource(R.plurals.media_detail_chip_season_count, it, it) }
    val left = item.remainingTicks?.let {
        stringResource(R.string.media_library_fact_time_left, formatRuntime(context, it))
    }
    return listOfNotNull(
        item.episodeLabel(context) ?: item.year?.toString(),
        item.runtimeLabel(context),
        seasons,
        left
    ).joinToString(MEDIA_FACT_SEPARATOR)
}
