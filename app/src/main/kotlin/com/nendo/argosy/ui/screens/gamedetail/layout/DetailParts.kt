package com.nendo.argosy.ui.screens.gamedetail.layout

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.Gamepad
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.ThumbUp
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.nendo.argosy.R
import com.nendo.argosy.data.model.ArtSlot
import com.nendo.argosy.ui.common.coverSizeWithin
import com.nendo.argosy.ui.common.rememberArtRepair
import com.nendo.argosy.ui.common.rememberBox3dImageModel
import com.nendo.argosy.ui.common.rememberCoverAspectRatio
import com.nendo.argosy.ui.common.rememberFileImageModel
import com.nendo.argosy.ui.common.rememberResolvedArt
import com.nendo.argosy.ui.components.Box3dCover
import com.nendo.argosy.ui.components.BoxArtRoute
import com.nendo.argosy.ui.components.boxArtRoutes
import com.nendo.argosy.ui.components.firstWorking
import com.nendo.argosy.ui.detail.DetailCoverTile
import com.nendo.argosy.ui.detail.DetailSectionHeader
import com.nendo.argosy.ui.detail.DetailZone
import com.nendo.argosy.ui.screens.gamedetail.DetailFocus
import com.nendo.argosy.ui.screens.gamedetail.DetailSection
import com.nendo.argosy.ui.screens.gamedetail.GameDetailUi
import com.nendo.argosy.ui.theme.generated.ComponentDefaults

internal val DetailSection.labelRes: Int
    @StringRes get() = when (this) {
        DetailSection.OVERVIEW -> R.string.gamedetail_rail_overview
        DetailSection.PLAY_TIME -> R.string.gamedetail_rail_play_time
        DetailSection.SCREENSHOTS -> R.string.gamedetail_menu_screenshots
        DetailSection.ACHIEVEMENTS -> R.string.gamedetail_menu_achievements
        DetailSection.DOCUMENTS -> R.string.gamedetail_menu_documents
        DetailSection.REVIEWS -> R.string.gamedetail_menu_reviews
        DetailSection.RELATED -> R.string.gamedetail_menu_related_games
    }

internal val DetailSection.icon: ImageVector
    get() = when (this) {
        DetailSection.OVERVIEW -> Icons.Default.Info
        DetailSection.PLAY_TIME -> Icons.Default.BarChart
        DetailSection.SCREENSHOTS -> Icons.Default.Image
        DetailSection.ACHIEVEMENTS -> Icons.Default.EmojiEvents
        DetailSection.DOCUMENTS -> Icons.AutoMirrored.Filled.MenuBook
        DetailSection.REVIEWS -> Icons.Default.ThumbUp
        DetailSection.RELATED -> Icons.Default.Gamepad
    }

internal fun DetailFocus.indexIn(section: DetailSection): Int =
    if (this.section == section && zone == DetailZone.SECTION) index else -1

private const val UNKNOWN_COVER_RATIO = 3f / 4f
private const val TURNING_BOX_OVERHANG = 0.06f

@Composable
internal fun DetailCover(
    game: GameDetailUi,
    width: Dp,
    height: Dp,
    modifier: Modifier = Modifier,
    alignment: Alignment = Alignment.TopStart,
    titleOnTile: Boolean = true,
    isInteractive: Boolean = false
) {
    val art = rememberResolvedArt(game.id)
    val repairArt = rememberArtRepair()
    val coverPath = art?.coverPath ?: game.coverPath
    val spinePath = art?.boxSpinePath ?: game.boxSpinePath
    val box3dPath = art?.box3dPath ?: game.box3dPath
    var failedRoutes by remember(spinePath, box3dPath, coverPath) { mutableStateOf(emptySet<BoxArtRoute>()) }
    val routes = boxArtRoutes(useBoxArt = true, spinePath = spinePath, box3dPath = box3dPath, coverPath = coverPath)
    val image: @Composable (BoxArtRoute) -> Unit = { route ->
        DetailCoverImage(
            route = route,
            title = game.title,
            coverPath = coverPath,
            box3dPath = box3dPath,
            maxWidth = width,
            maxHeight = height,
            alignment = alignment,
            titleOnTile = titleOnTile,
            onFailed = { slot ->
                failedRoutes = failedRoutes + route
                repairArt(game.id, slot)
            }
        )
    }
    Box(modifier = modifier.size(width, height), contentAlignment = alignment) {
        when (val route = routes.firstWorking(failedRoutes)) {
            BoxArtRoute.SPINE_RENDER -> Box3dCover(
                frontPath = coverPath.orEmpty(),
                spinePath = spinePath.orEmpty(),
                backPath = (art?.boxBackPath ?: game.boxBackPath)?.takeIf { it.startsWith("/") },
                modifier = Modifier.padding(vertical = if (isInteractive) height * TURNING_BOX_OVERHANG else 0.dp),
                isInteractive = isInteractive,
                onUnavailable = {
                    repairArt(game.id, ArtSlot.BOX_SPINE)
                    repairArt(game.id, ArtSlot.COVER)
                },
                fallback = { image(routes.firstWorking(failedRoutes + BoxArtRoute.SPINE_RENDER)) }
            )
            else -> image(route)
        }
    }
}

@Composable
private fun DetailCoverImage(
    route: BoxArtRoute,
    title: String,
    coverPath: String?,
    box3dPath: String?,
    maxWidth: Dp,
    maxHeight: Dp,
    alignment: Alignment,
    titleOnTile: Boolean,
    onFailed: (ArtSlot) -> Unit
) {
    if (route == BoxArtRoute.BOX_3D_IMAGE) {
        AsyncImage(
            model = rememberBox3dImageModel(box3dPath),
            contentDescription = title,
            contentScale = ContentScale.Fit,
            alignment = alignment,
            modifier = Modifier.size(maxWidth, maxHeight),
            onError = { onFailed(ArtSlot.BOX_3D) }
        )
        return
    }
    val shownPath = coverPath.takeIf { route == BoxArtRoute.FLAT_COVER }
    DetailCoverTile(
        model = rememberFileImageModel(shownPath),
        title = title,
        modifier = Modifier.size(
            coverSizeWithin(maxWidth, maxHeight, rememberCoverAspectRatio(shownPath, UNKNOWN_COVER_RATIO))
        ),
        titleOnTile = titleOnTile,
        onError = { onFailed(ArtSlot.COVER) }
    )
}

@Composable
internal fun SectionHeader(
    game: GameDetailUi,
    modifier: Modifier = Modifier,
    trailing: @Composable RowScope.() -> Unit = {}
) {
    val tokens = ComponentDefaults.GameDetail
    DetailSectionHeader(
        title = game.title,
        cover = {
            DetailCover(
                game = game,
                width = tokens.miniCoverWidthDp.dp,
                height = tokens.miniCoverHeightDp.dp,
                alignment = Alignment.Center,
                titleOnTile = false
            )
        },
        modifier = modifier,
        subtitle = game.platformName,
        trailing = trailing
    )
}
