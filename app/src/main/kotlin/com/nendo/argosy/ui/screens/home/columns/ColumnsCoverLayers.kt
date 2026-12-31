package com.nendo.argosy.ui.screens.home.columns

import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import coil.compose.AsyncImage
import com.nendo.argosy.ui.common.rememberFileImageModel
import com.nendo.argosy.ui.common.rememberResolvedArt
import com.nendo.argosy.ui.common.rememberResolvedCoverPath
import com.nendo.argosy.ui.screens.home.HomeRowItem
import com.nendo.argosy.ui.theme.generated.ComponentDefaults

private val Tokens = ComponentDefaults.HomeColumns

@Composable
internal fun rememberColumnCoverPath(item: HomeRowItem): String? = when (item) {
    is HomeRowItem.Game -> rememberResolvedCoverPath(item.game.id, item.game.coverPath)
    is HomeRowItem.Media -> item.media.posterUrl
    is HomeRowItem.ViewAll, is HomeRowItem.Section -> null
}

internal fun sideCoverShown(widthProgress: Float): Float =
    (1f - widthProgress * Tokens.sideCoverFadeRate).coerceIn(0f, 1f)

@Composable
internal fun BoxScope.SideColumnCover(item: HomeRowItem, metrics: ColumnsStripMetrics, widthProgress: () -> Float) {
    val model = rememberFileImageModel(rememberColumnCoverPath(item)) ?: return
    AsyncImage(
        model = model,
        contentDescription = null,
        contentScale = ContentScale.Crop,
        modifier = Modifier
            .align(BiasAlignment(0f, 0f))
            .requiredSize(maxOf(metrics.surfaceHeight * Tokens.sideCoverAspect, metrics.columnWidth), metrics.surfaceHeight)
            .graphicsLayer { alpha = sideCoverShown(widthProgress()) }
    )
}

@Composable
internal fun BoxScope.TitleCardEmblem(item: HomeRowItem, metrics: ColumnsStripMetrics, shown: () -> Float) {
    val game = (item as? HomeRowItem.Game)?.game ?: return
    val logo = rememberResolvedArt(game.id)?.logoPath ?: game.logoPath
    val model = rememberFileImageModel(logo ?: rememberColumnCoverPath(item)) ?: return
    AsyncImage(
        model = model,
        contentDescription = null,
        contentScale = ContentScale.Fit,
        modifier = Modifier
            .align(BiasAlignment(0f, Tokens.emblemBiasY))
            .requiredSize(
                metrics.focusedWidth * Tokens.emblemWidthRatio,
                metrics.surfaceHeight * if (logo != null) Tokens.emblemLogoHeightRatio else Tokens.emblemCoverHeightRatio
            )
            .graphicsLayer { alpha = shown() }
    )
}
