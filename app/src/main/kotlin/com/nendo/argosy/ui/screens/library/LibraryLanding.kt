package com.nendo.argosy.ui.screens.library

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.Tv
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import coil.compose.AsyncImage
import com.nendo.argosy.R
import com.nendo.argosy.ui.common.groupedPluralResource
import com.nendo.argosy.ui.common.rememberFileImageModel
import com.nendo.argosy.ui.components.GridFocusedScroll
import com.nendo.argosy.ui.components.pageCardFill
import com.nendo.argosy.ui.components.PlatformIconAssets
import com.nendo.argosy.ui.components.withNavBarClearance
import com.nendo.argosy.ui.gamesview.GamesViewFilterButtons
import com.nendo.argosy.ui.gamesview.GamesViewHeaderFilters
import com.nendo.argosy.ui.gamesview.GamesViewRegion
import com.nendo.argosy.ui.primitives.FocusIndicators
import com.nendo.argosy.ui.primitives.argosyFocusIndicators
import com.nendo.argosy.ui.theme.Dimens
import com.nendo.argosy.ui.theme.LocalArgosyTheme
import com.nendo.argosy.ui.theme.LocalArgosyType
import com.nendo.argosy.ui.theme.LocalBoxArtStyle
import com.nendo.argosy.ui.theme.generated.ComponentDefaults
import com.nendo.argosy.ui.theme.isShortScreen
import com.nendo.argosy.ui.util.clickableNoFocus
import com.nendo.argosy.ui.util.scrollEdgeFade

private const val MIN_LANDING_COLUMNS = 2

/**
 * How many landing cells fit a row [contentWidthDp] wide at their minimum width.
 */
fun landingColumns(contentWidthDp: Float): Int {
    val tokens = ComponentDefaults.LibraryLanding
    val fit = ((contentWidthDp + tokens.cellGapDp) / (tokens.cellMinWidthDp + tokens.cellGapDp)).toInt()
    return fit.coerceAtLeast(MIN_LANDING_COLUMNS)
}

internal data class LibraryLandingHeader(val filters: GamesViewHeaderFilters, val focusedStop: GamesViewRegion?)

@Composable
internal fun LibraryLanding(
    cells: List<LibraryCellUi>,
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
        val columns = landingColumns((maxWidth - inset * 2).value)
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
                LandingCell(
                    cell = cell,
                    isFocused = index == focusedIndex,
                    isHeld = index == heldIndex,
                    onClick = { onCellClick(index) },
                    onLongClick = { onCellLongClick(index) },
                    modifier = Modifier.zIndex(if (index == heldIndex) 1f else 0f)
                )
            }
        }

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
private fun LandingCell(
    cell: LibraryCellUi,
    isFocused: Boolean,
    isHeld: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = ComponentDefaults.LibraryLanding
    val theme = LocalArgosyTheme.current
    val type = LocalArgosyType.current
    val shape = RoundedCornerShape(Dimens.radiusContainer)
    val rest = pageCardFill()
    val fill = if (isFocused) {
        theme.accent.copy(alpha = ComponentDefaults.Overlay.focusFillAlpha).compositeOver(rest)
    } else {
        rest
    }
    val short = isShortScreen()
    val heldScale = if (isHeld) tokens.heldScale else 1f
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(tokens.cellHeightDp.dp)
            .graphicsLayer {
                scaleX = heldScale
                scaleY = heldScale
            }
            .argosyFocusIndicators(focused = isFocused || isHeld, indicators = FocusIndicators.Ring, shape = shape)
            .clip(shape)
            .background(fill)
            .clickableNoFocus(onClick = onClick, onLongClick = onLongClick)
    ) {
        LandingFan(cell = cell, modifier = Modifier.align(Alignment.BottomEnd))
        Row(
            modifier = Modifier
                .align(Alignment.TopStart)
                .fillMaxWidth()
                .padding(
                    start = if (short) Dimens.spacingSm else tokens.textInsetStartDp.dp,
                    top = tokens.textInsetTopDp.dp,
                    end = if (short) Dimens.spacingSm else tokens.textInsetStartDp.dp
                ),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(tokens.textGapDp.dp)
        ) {
            LandingCellIcon(cell)
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (cell.isAllGames) stringResource(R.string.library_cell_all_games) else cell.name,
                    style = type.row.copy(fontWeight = FontWeight.Bold),
                    color = theme.textPrimary,
                    maxLines = if (short) 2 else 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = groupedPluralResource(cell.itemCountRes, cell.itemCount, cell.itemCount),
                    style = type.fact,
                    color = theme.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

private fun LibraryCellUi.glyph(): ImageVector? = when {
    isAllGames -> Icons.Default.GridView
    mediaKind == MediaCellKind.MOVIES -> Icons.Default.Movie
    mediaKind == MediaCellKind.SHOWS -> Icons.Default.Tv
    else -> null
}

@Composable
private fun LandingCellIcon(cell: LibraryCellUi) {
    val tokens = ComponentDefaults.LibraryLanding
    val theme = LocalArgosyTheme.current
    val context = LocalContext.current
    val iconUri = remember(cell.slug) {
        if (cell.slug.isBlank()) null else PlatformIconAssets.resolveAssetUri(context, cell.slug)
    }
    val glyph = cell.glyph()
    val size = Modifier.size(tokens.iconDp.dp)
    when {
        glyph != null -> Icon(imageVector = glyph, contentDescription = null, tint = theme.textPrimary, modifier = size)
        iconUri != null || cell.logoPath != null -> AsyncImage(
            model = iconUri ?: cell.logoPath,
            contentDescription = null,
            contentScale = ContentScale.Fit,
            modifier = size
        )
        else -> Box(modifier = size, contentAlignment = Alignment.Center) {
            Text(
                text = cell.name.take(INITIALS_LENGTH).uppercase(),
                style = LocalArgosyType.current.fact.copy(fontWeight = FontWeight.Bold),
                color = theme.textPrimary,
                maxLines = 1
            )
        }
    }
}

private const val INITIALS_LENGTH = 3

private class FanSlot(val offsetEndDp: Int, val rotation: Int, val dimAlpha: Float)

@Composable
private fun LandingFan(cell: LibraryCellUi, modifier: Modifier = Modifier) {
    val tokens = ComponentDefaults.LibraryLanding
    val theme = LocalArgosyTheme.current
    val coverShape = RoundedCornerShape(LocalBoxArtStyle.current.cornerRadiusDp)
    val slots = remember {
        listOf(
            FanSlot(tokens.fanFrontOffsetEndDp, tokens.fanFrontRotation, 0f),
            FanSlot(tokens.fanMiddleOffsetEndDp, tokens.fanMiddleRotation, tokens.fanMiddleDimAlpha),
            FanSlot(tokens.fanBackOffsetEndDp, tokens.fanBackRotation, tokens.fanBackDimAlpha)
        )
    }
    Box(
        modifier = modifier
            .offset(x = tokens.fanOverhangEndDp.dp, y = tokens.fanOverhangBottomDp.dp)
            .width(tokens.fanWidthDp.dp)
            .fillMaxHeight()
            .padding(top = tokens.fanInsetTopDp.dp)
    ) {
        val covers = cell.fanCoverPaths.take(slots.size)
        if (covers.isEmpty()) {
            val glyph = cell.glyph() ?: return@Box
            Icon(
                imageVector = glyph,
                contentDescription = null,
                tint = theme.textPrimary.copy(alpha = tokens.fanGlyphAlpha),
                modifier = Modifier
                    .align(Alignment.Center)
                    .size(tokens.fanGlyphDp.dp)
            )
            return@Box
        }
        covers.indices.reversed().forEach { rank ->
            val slot = slots[rank]
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .offset(x = -slot.offsetEndDp.dp)
                    .size(width = tokens.fanCoverWidthDp.dp, height = tokens.fanCoverHeightDp.dp)
                    .graphicsLayer { rotationZ = slot.rotation.toFloat() }
                    .clip(coverShape)
                    .background(theme.surfaceSunken)
            ) {
                AsyncImage(
                    model = rememberFileImageModel(covers[rank]),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
                if (slot.dimAlpha > 0f) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(theme.surfaceBase.copy(alpha = slot.dimAlpha))
                    )
                }
            }
        }
    }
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
