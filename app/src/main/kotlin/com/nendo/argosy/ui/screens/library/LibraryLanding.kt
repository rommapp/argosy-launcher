package com.nendo.argosy.ui.screens.library

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.Tv
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.nendo.argosy.R
import com.nendo.argosy.data.preferences.CardArt
import com.nendo.argosy.domain.model.HomeSectionKey
import com.nendo.argosy.ui.cardart.UnnamedCardTitle
import com.nendo.argosy.ui.common.groupedPluralResource
import com.nendo.argosy.ui.components.GridFocusedScroll
import com.nendo.argosy.ui.components.SectionCard
import com.nendo.argosy.ui.components.SectionCardUi
import com.nendo.argosy.ui.components.sectionCardColumns
import com.nendo.argosy.ui.components.withArt
import com.nendo.argosy.ui.components.withNavBarClearance
import com.nendo.argosy.ui.gamesview.GamesViewFilterButtons
import com.nendo.argosy.ui.gamesview.GamesViewHeaderFilters
import com.nendo.argosy.ui.gamesview.GamesViewRegion
import com.nendo.argosy.ui.theme.Dimens
import com.nendo.argosy.ui.theme.LocalArgosyTheme
import com.nendo.argosy.ui.theme.LocalArgosyType
import com.nendo.argosy.ui.theme.generated.ComponentDefaults
import com.nendo.argosy.ui.util.scrollEdgeFade

internal data class LibraryLandingHeader(val filters: GamesViewHeaderFilters, val focusedStop: GamesViewRegion?)

@Composable
internal fun LibraryLanding(
    cells: List<LibraryCellUi>,
    arts: Map<HomeSectionKey, CardArt>,
    platformCount: Int,
    mediaLibraryCount: Int,
    focusedIndex: Int,
    header: LibraryLandingHeader,
    onHeaderClick: (GamesViewRegion) -> Unit,
    heldIndex: Int?,
    gridState: LazyGridState,
    onColumnsChange: (Int) -> Unit,
    onCellClick: (Int) -> Unit,
    onCellLongClick: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = ComponentDefaults.LibraryLanding
    val theme = LocalArgosyTheme.current
    val type = LocalArgosyType.current
    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val inset = tokens.edgeInsetDp.dp + tokens.contentPaddingDp.dp
        val columns = sectionCardColumns((maxWidth - inset * 2).value)
        LaunchedEffect(columns) { onColumnsChange(columns) }
        GridFocusedScroll(gridState = gridState, focusedIndex = focusedIndex)

        LazyVerticalGrid(
            columns = GridCells.Fixed(columns),
            state = gridState,
            contentPadding = PaddingValues(
                start = inset,
                end = inset,
                top = tokens.contentPaddingDp.dp,
                bottom = withNavBarClearance(ComponentDefaults.GamesView.contentBottomDp.dp)
            ),
            horizontalArrangement = Arrangement.spacedBy(tokens.cellGapDp.dp),
            verticalArrangement = Arrangement.spacedBy(tokens.cellGapDp.dp),
            modifier = Modifier
                .fillMaxSize()
                .padding(top = tokens.contentTopDp.dp)
                .scrollEdgeFade(gridState)
        ) {
            itemsIndexed(items = cells, key = { _, cell -> cell.key }) { index, cell ->
                SectionCard(
                    card = cell.toSectionCardUi().withArt(arts[cell.artKey]),
                    isFocused = index == focusedIndex,
                    isHeld = index == heldIndex,
                    onClick = { onCellClick(index) },
                    onLongClick = { onCellLongClick(index) },
                    modifier = Modifier.zIndex(if (index == heldIndex) 1f else 0f)
                )
            }
        }

        UnnamedCardTitle(
            card = cells.getOrNull(focusedIndex)?.let { it.toSectionCardUi().withArt(arts[it.artKey]) },
            pageWidth = maxWidth,
            modifier = Modifier.align(Alignment.TopStart)
        )

        Column(
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(
                    start = ComponentDefaults.GamesView.headerInsetStartDp.dp,
                    top = ComponentDefaults.GamesView.headerInsetTopDp.dp
                )
        ) {
            Text(
                text = stringResource(R.string.library_landing_screen_title),
                style = type.screenTitle,
                color = theme.textPrimary
            )
            Text(
                text = landingCountLine(platformCount = platformCount, mediaLibraryCount = mediaLibraryCount),
                style = type.fact,
                color = theme.textSecondary
            )
        }

        Box(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(
                    top = ComponentDefaults.GamesView.headerInsetTopDp.dp,
                    end = ComponentDefaults.GamesView.headerInsetStartDp.dp
                )
        ) {
            GamesViewFilterButtons(
                filters = header.filters,
                focusedRegion = header.focusedStop,
                labelled = true,
                onSearchClick = { onHeaderClick(GamesViewRegion.SEARCH_BUTTON) },
                onFilterClick = { onHeaderClick(GamesViewRegion.FILTER_BUTTON) }
            )
        }
    }
}

@Composable
private fun landingCountLine(platformCount: Int, mediaLibraryCount: Int): String {
    val platforms = pluralStringResource(R.plurals.library_landing_platform_count, platformCount, platformCount)
    val libraries = if (mediaLibraryCount == 0) {
        null
    } else {
        pluralStringResource(R.plurals.library_landing_media_library_count, mediaLibraryCount, mediaLibraryCount)
    }
    return listOfNotNull(platforms, libraries).joinToString(stringResource(R.string.gamesview_fact_separator))
}

@Composable
private fun LibraryCellUi.toSectionCardUi() = SectionCardUi(
    name = if (isAllGames) stringResource(R.string.library_cell_all_games) else name,
    countText = groupedPluralResource(itemCountRes, itemCount, itemCount),
    glyph = glyph(),
    platformSlug = slug,
    logoPath = logoPath,
    covers = fanCoverPaths
)

private fun LibraryCellUi.glyph(): ImageVector? = when {
    isAllGames -> Icons.Default.GridView
    mediaKind == MediaCellKind.MOVIES -> Icons.Default.Movie
    mediaKind == MediaCellKind.SHOWS -> Icons.Default.Tv
    else -> null
}

@Composable
internal fun LibraryLandingEmpty(serverConfigured: Boolean, modifier: Modifier = Modifier) {
    val theme = LocalArgosyTheme.current
    val type = LocalArgosyType.current
    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = stringResource(R.string.library_landing_empty_title),
                style = type.sectionTitle,
                color = theme.textPrimary
            )
            Spacer(modifier = Modifier.height(Dimens.spacingSm))
            Text(
                text = stringResource(
                    if (serverConfigured) {
                        R.string.library_landing_empty_body
                    } else {
                        R.string.library_landing_empty_body_local
                    }
                ),
                style = type.body,
                color = theme.textSecondary,
                textAlign = TextAlign.Center
            )
        }
    }
}
