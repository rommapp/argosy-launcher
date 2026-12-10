package com.nendo.argosy.ui.screens.gamedetail.layout

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.Gamepad
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.ThumbUp
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import com.nendo.argosy.R
import com.nendo.argosy.ui.common.rememberFileImageModel
import com.nendo.argosy.ui.common.rememberResolvedCoverPath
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
        DetailSection.SCREENSHOTS -> R.string.gamedetail_menu_screenshots
        DetailSection.ACHIEVEMENTS -> R.string.gamedetail_menu_achievements
        DetailSection.DOCUMENTS -> R.string.gamedetail_menu_documents
        DetailSection.REVIEWS -> R.string.gamedetail_menu_reviews
        DetailSection.RELATED -> R.string.gamedetail_menu_related_games
    }

internal val DetailSection.icon: ImageVector
    get() = when (this) {
        DetailSection.OVERVIEW -> Icons.Default.Info
        DetailSection.SCREENSHOTS -> Icons.Default.Image
        DetailSection.ACHIEVEMENTS -> Icons.Default.EmojiEvents
        DetailSection.DOCUMENTS -> Icons.AutoMirrored.Filled.MenuBook
        DetailSection.REVIEWS -> Icons.Default.ThumbUp
        DetailSection.RELATED -> Icons.Default.Gamepad
    }

internal fun DetailFocus.indexIn(section: DetailSection): Int =
    if (this.section == section && zone == DetailZone.SECTION) index else -1

@Composable
internal fun DetailCover(
    game: GameDetailUi,
    modifier: Modifier = Modifier,
    titleOnTile: Boolean = true
) {
    val coverPath = rememberResolvedCoverPath(game.id, game.coverPath)
    DetailCoverTile(
        model = rememberFileImageModel(coverPath),
        title = game.title,
        modifier = modifier,
        titleOnTile = titleOnTile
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
                modifier = Modifier.size(width = tokens.miniCoverWidthDp.dp, height = tokens.miniCoverHeightDp.dp),
                titleOnTile = false
            )
        },
        modifier = modifier,
        subtitle = game.platformName,
        trailing = trailing
    )
}
