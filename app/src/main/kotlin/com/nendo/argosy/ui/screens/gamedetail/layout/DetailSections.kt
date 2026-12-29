package com.nendo.argosy.ui.screens.gamedetail.layout

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.Description
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.nendo.argosy.R
import com.nendo.argosy.data.model.VariantCategory
import com.nendo.argosy.ui.common.LocalImageCacheManager
import com.nendo.argosy.ui.common.ScreenshotImage
import com.nendo.argosy.ui.common.labelRes
import com.nendo.argosy.ui.common.nativeCover
import com.nendo.argosy.ui.components.FocusedScroll
import com.nendo.argosy.ui.detail.centerOn
import com.nendo.argosy.ui.components.GameCard
import com.nendo.argosy.ui.primitives.ArgosyRow
import com.nendo.argosy.ui.primitives.FocusIndicators
import com.nendo.argosy.ui.primitives.RowIcon
import com.nendo.argosy.ui.primitives.RowText
import com.nendo.argosy.ui.primitives.argosyFocusIndicators
import com.nendo.argosy.ui.primitives.rowSupportingColor
import com.nendo.argosy.ui.screens.gamedetail.GameDetailUi
import com.nendo.argosy.ui.screens.gamedetail.GameDocument
import com.nendo.argosy.ui.screens.gamedetail.components.VideoEntryPlaceholder
import com.nendo.argosy.ui.screens.home.HomeGameUi
import com.nendo.argosy.ui.theme.Dimens
import com.nendo.argosy.ui.theme.LocalArgosyTheme
import com.nendo.argosy.ui.theme.LocalArgosyType
import com.nendo.argosy.ui.theme.LocalBoxArtStyle
import com.nendo.argosy.ui.theme.generated.ComponentDefaults
import com.nendo.argosy.ui.theme.reducedMotion
import com.nendo.argosy.ui.util.clickableNoFocus
import com.nendo.argosy.ui.util.scrollEdgeFade

private const val SCREENSHOT_ASPECT = 16f / 9f

@Composable
internal fun ScreenshotsSection(
    game: GameDetailUi,
    focusedIndex: Int,
    columns: Int,
    cacheEnabled: Boolean,
    onTap: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val theme = LocalArgosyTheme.current
    val tokens = ComponentDefaults.GameDetail
    val cacheManager = LocalImageCacheManager.current
    LaunchedEffect(game.id, cacheEnabled, game.screenshots) {
        if (!cacheEnabled || cacheManager == null || game.id == 0L) return@LaunchedEffect
        if (game.screenshots.any { !it.isVideo && it.cachedPath == null }) {
            cacheManager.queueScreenshotCacheByGameId(game.id)
        }
    }
    val gridState = rememberLazyGridState()
    val reduced = reducedMotion()
    LaunchedEffect(focusedIndex) {
        if (focusedIndex >= 0) gridState.centerOn(focusedIndex, reduced)
    }
    val failedCachePaths = remember(game.id) { mutableStateMapOf<Int, Boolean>() }
    val shape = RoundedCornerShape(Dimens.radiusControl)
    Column(modifier = modifier.fillMaxSize()) {
        SectionHeader(game = game)
        Spacer(modifier = Modifier.height(tokens.miniHeaderGapDp.dp))
        LazyVerticalGrid(
            columns = GridCells.Fixed(columns.coerceAtLeast(1)),
            state = gridState,
            horizontalArrangement = Arrangement.spacedBy(tokens.gridGapDp.dp),
            verticalArrangement = Arrangement.spacedBy(tokens.gridGapDp.dp),
            contentPadding = PaddingValues(horizontal = Dimens.spacingXs, vertical = Dimens.spacingXs),
            modifier = Modifier
                .weight(1f)
                .scrollEdgeFade(gridState)
        ) {
            itemsIndexed(game.screenshots, key = { index, shot -> "$index:${shot.remoteUrl}" }) { index, shot ->
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(SCREENSHOT_ASPECT)
                        .argosyFocusIndicators(
                            focused = index == focusedIndex,
                            indicators = FocusIndicators.Ring,
                            shape = shape
                        )
                        .clip(shape)
                        .background(theme.surfaceRaised)
                        .clickableNoFocus { onTap(index) }
                ) {
                    val cachedPath = shot.cachedPath
                    when {
                        shot.isVideo -> VideoEntryPlaceholder(
                            iconSize = Dimens.iconLg,
                            tint = theme.textSecondary,
                            modifier = Modifier.fillMaxSize()
                        )
                        cachedPath == null || failedCachePaths[index] == true -> ScreenshotImage(
                            model = shot.remoteUrl,
                            contentDescription = null,
                            modifier = Modifier.fillMaxSize()
                        )
                        else -> ScreenshotImage(
                            model = java.io.File(cachedPath),
                            contentDescription = null,
                            modifier = Modifier.fillMaxSize(),
                            onError = { failedCachePaths[index] = true }
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun DocumentsSection(
    game: GameDetailUi,
    documents: List<GameDocument>,
    focusedIndex: Int,
    onTap: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val listState = rememberLazyListState()
    FocusedScroll(listState = listState, focusedIndex = focusedIndex)
    Column(modifier = modifier.fillMaxSize()) {
        SectionHeader(game = game)
        Spacer(modifier = Modifier.height(ComponentDefaults.GameDetail.miniHeaderGapDp.dp))
        LazyColumn(
            state = listState,
            contentPadding = PaddingValues(bottom = Dimens.spacingXl),
            modifier = Modifier
                .weight(1f)
                .scrollEdgeFade(listState)
        ) {
            itemsIndexed(documents, key = { index, document -> "$index:${document.fileName}" }) { index, document ->
                DocumentRow(document = document, focused = index == focusedIndex, onClick = { onTap(index) })
            }
        }
    }
}

@Composable
private fun DocumentRow(document: GameDocument, focused: Boolean, onClick: () -> Unit) {
    ArgosyRow(focused = focused, onClick = onClick) {
        RowIcon(
            icon = if (document.category == VariantCategory.MANUAL.key) {
                Icons.Default.Description
            } else {
                Icons.AutoMirrored.Filled.MenuBook
            },
            focused = focused
        )
        RowText(
            label = document.title,
            supporting = stringResource(VariantCategory.fromKey(document.category).labelRes),
            focused = focused,
            labelMaxLines = 2,
            modifier = Modifier.weight(1f)
        )
        if (!document.isLocal) {
            RowIcon(icon = Icons.Default.CloudDownload, focused = focused, size = Dimens.iconSm)
            Text(
                text = stringResource(R.string.gamedetail_section_documents_remote),
                style = LocalArgosyType.current.body,
                color = rowSupportingColor(),
                maxLines = 1
            )
        }
    }
}

@Composable
internal fun RelatedSection(
    game: GameDetailUi,
    games: List<HomeGameUi>,
    focusedIndex: Int,
    columns: Int,
    onTap: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = ComponentDefaults.GameDetail
    val boxArtStyle = LocalBoxArtStyle.current
    val gridState = rememberLazyGridState()
    val reduced = reducedMotion()
    LaunchedEffect(focusedIndex) {
        if (focusedIndex >= 0) gridState.centerOn(focusedIndex, reduced)
    }
    Column(modifier = modifier.fillMaxSize()) {
        SectionHeader(game = game)
        Spacer(modifier = Modifier.height(tokens.miniHeaderGapDp.dp))
        LazyVerticalGrid(
            columns = GridCells.Fixed(columns.coerceAtLeast(1)),
            state = gridState,
            horizontalArrangement = Arrangement.spacedBy(tokens.gridGapDp.dp),
            verticalArrangement = Arrangement.spacedBy(tokens.gridGapDp.dp),
            contentPadding = PaddingValues(horizontal = Dimens.spacingSm, vertical = Dimens.spacingSm),
            modifier = Modifier
                .weight(1f)
                .scrollEdgeFade(gridState)
        ) {
            itemsIndexed(games, key = { _, related -> related.id }) { index, related ->
                GameCard(
                    game = related,
                    isFocused = index == focusedIndex,
                    focusScale = 1f,
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(boxArtStyle.aspectRatio)
                        .nativeCover(related.coverPath, related.id)
                        .clickableNoFocus { onTap(index) }
                )
            }
        }
    }
}
