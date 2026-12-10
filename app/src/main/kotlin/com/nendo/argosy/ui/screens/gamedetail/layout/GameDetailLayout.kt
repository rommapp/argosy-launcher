package com.nendo.argosy.ui.screens.gamedetail.layout

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.nendo.argosy.R
import com.nendo.argosy.ui.common.rememberFileImageModel
import com.nendo.argosy.ui.common.rememberResolvedBackgroundPath
import com.nendo.argosy.ui.common.rememberTaskSnapshotRequest
import com.nendo.argosy.ui.common.stackedScreenshotBackdrop
import com.nendo.argosy.ui.screens.gamedetail.ACHIEVEMENT_FILTER_STOPS
import com.nendo.argosy.ui.screens.gamedetail.DetailSection
import com.nendo.argosy.ui.screens.gamedetail.GameDetailUi
import com.nendo.argosy.ui.screens.gamedetail.GameDetailUiState
import com.nendo.argosy.ui.screens.gamedetail.GameDetailViewModel
import com.nendo.argosy.ui.screens.gamedetail.OverviewStop
import com.nendo.argosy.ui.theme.Dimens
import com.nendo.argosy.ui.theme.LocalArgosyTheme
import com.nendo.argosy.ui.theme.generated.ComponentDefaults
import com.nendo.argosy.ui.util.clickableNoFocus

private const val SCRIM_BOTTOM_SHARE = 0.6f

@Composable
internal fun GameDetailBackdrop(
    game: GameDetailUi,
    uiState: GameDetailUiState,
    onRepairBackground: (failedPath: String) -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = ComponentDefaults.GameDetail
    val scrim = LocalArgosyTheme.current.surfaceBase
    val liveBackgroundPath = rememberResolvedBackgroundPath(game.id, game.backgroundPath)
    val backgroundPath = uiState.repairedBackgroundPath ?: liveBackgroundPath
    val runningFrame = rememberTaskSnapshotRequest(
        uiState.running?.snapshotPath,
        uiState.running?.snapshotTakenAtMillis ?: 0L
    )
    Box(modifier = modifier.fillMaxSize()) {
        if (runningFrame != null || backgroundPath != null) {
            val backgroundModel = rememberFileImageModel(backgroundPath)
            val context = LocalContext.current
            val artRequest = remember(backgroundModel) {
                ImageRequest.Builder(context)
                    .data(backgroundModel)
                    .stackedScreenshotBackdrop()
                    .build()
            }
            AsyncImage(
                model = runningFrame ?: artRequest,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .blur(tokens.backdropBlurDp.dp),
                onError = {
                    val failedPath = liveBackgroundPath
                    if (runningFrame == null && uiState.repairedBackgroundPath == null &&
                        failedPath?.startsWith("/") == true
                    ) {
                        onRepairBackground(failedPath)
                    }
                }
            )
        }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.horizontalGradient(
                        listOf(scrim.copy(alpha = tokens.scrimStartAlpha), scrim.copy(alpha = tokens.scrimEndAlpha))
                    )
                )
                .background(
                    Brush.verticalGradient(
                        SCRIM_BOTTOM_SHARE to Color.Transparent,
                        1f to scrim.copy(alpha = tokens.scrimBottomAlpha)
                    )
                )
        )
    }
}

@Composable
internal fun GameDetailLayout(
    game: GameDetailUi,
    uiState: GameDetailUiState,
    viewModel: GameDetailViewModel,
    downloadProgress: State<Float>,
    overviewScroll: ScrollState,
    heroOnOtherScreen: Boolean,
    onBackTap: () -> Unit,
    onNavigateToGame: (Long) -> Unit,
    onOpenRAWebApiKeySettings: () -> Unit,
    onDescriptionPositioned: (top: Int, height: Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = ComponentDefaults.GameDetail
    val layout = uiState.detailLayout
    val focus = uiState.detailFocus
    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val narrow = maxWidth / maxHeight <= tokens.narrowMaxAspectRatio
        LaunchedEffect(narrow) { viewModel.setNarrowLayout(narrow) }
        Icon(
            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
            contentDescription = stringResource(R.string.gamedetail_header_back_desc),
            tint = LocalArgosyTheme.current.textSecondary,
            modifier = Modifier
                .padding(start = tokens.railStartDp.dp, top = Dimens.spacingMd)
                .clickableNoFocus(onClick = onBackTap)
                .padding(Dimens.spacingXs)
                .size(Dimens.iconMd)
        )
        Row(modifier = Modifier.fillMaxSize()) {
            DetailRail(
                sections = layout.sections,
                focus = focus,
                onSelect = viewModel::focusDetailRail,
                modifier = Modifier
                    .padding(start = tokens.railStartDp.dp, top = tokens.railTopDp.dp)
                    .width(tokens.railWidthDp.dp)
            )
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(start = tokens.contentGapDp.dp, end = tokens.contentEndDp.dp, top = tokens.contentTopDp.dp)
            ) {
                when (focus.section) {
                    DetailSection.OVERVIEW -> OverviewSection(
                        game = game,
                        uiState = uiState,
                        focus = focus,
                        layout = layout,
                        narrow = narrow,
                        heroOnOtherScreen = heroOnOtherScreen,
                        downloadProgress = downloadProgress,
                        scrollState = overviewScroll,
                        onStop = { stop: OverviewStop ->
                            val index = layout.overviewStops.indexOf(stop)
                            if (index >= 0) viewModel.tapDetailStop(DetailSection.OVERVIEW, index, onNavigateToGame)
                        },
                        onDescriptionPositioned = onDescriptionPositioned
                    )
                    DetailSection.SCREENSHOTS -> ScreenshotsSection(
                        game = game,
                        focusedIndex = focus.indexIn(DetailSection.SCREENSHOTS),
                        columns = layout.screenshotColumns,
                        cacheEnabled = uiState.syncScreenshotsEnabled,
                        onTap = { viewModel.tapDetailStop(DetailSection.SCREENSHOTS, it, onNavigateToGame) }
                    )
                    DetailSection.ACHIEVEMENTS -> AchievementsSection(
                        game = game,
                        rows = uiState.achievementRows,
                        filter = uiState.achievementFilter,
                        focusedIndex = focus.indexIn(DetailSection.ACHIEVEMENTS),
                        comments = viewModel.achievementComments,
                        onFilter = { filter ->
                            viewModel.tapDetailStop(DetailSection.ACHIEVEMENTS, filter.ordinal, onNavigateToGame)
                        },
                        onRowTap = { row ->
                            viewModel.tapDetailStop(
                                DetailSection.ACHIEVEMENTS,
                                ACHIEVEMENT_FILTER_STOPS + row,
                                onNavigateToGame
                            )
                        },
                        onOpenKeySettings = onOpenRAWebApiKeySettings
                    )
                    DetailSection.DOCUMENTS -> DocumentsSection(
                        game = game,
                        documents = uiState.documents,
                        focusedIndex = focus.indexIn(DetailSection.DOCUMENTS),
                        onTap = { viewModel.tapDetailStop(DetailSection.DOCUMENTS, it, onNavigateToGame) }
                    )
                    DetailSection.REVIEWS -> ReviewsSection(
                        game = game,
                        page = uiState.reviewPage,
                        showWriteRow = uiState.reviewListHasWriteRow,
                        focusedIndex = focus.indexIn(DetailSection.REVIEWS),
                        onTap = { viewModel.tapDetailStop(DetailSection.REVIEWS, it, onNavigateToGame) }
                    )
                    DetailSection.RELATED -> RelatedSection(
                        game = game,
                        games = uiState.relatedGames,
                        focusedIndex = focus.indexIn(DetailSection.RELATED),
                        columns = layout.relatedColumns,
                        onTap = { viewModel.tapDetailStop(DetailSection.RELATED, it, onNavigateToGame) }
                    )
                }
            }
        }
    }
}
