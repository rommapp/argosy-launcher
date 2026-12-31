package com.nendo.argosy.ui.screens.gamedetail.layout

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import com.nendo.argosy.ui.theme.blur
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
import com.nendo.argosy.ui.detail.DetailFrame
import com.nendo.argosy.ui.detail.DetailRailEntry
import com.nendo.argosy.ui.detail.DetailScrim
import com.nendo.argosy.ui.detail.DetailZone
import com.nendo.argosy.ui.screens.gamedetail.ACHIEVEMENT_FILTER_STOPS
import com.nendo.argosy.ui.screens.gamedetail.DetailSection
import com.nendo.argosy.ui.screens.gamedetail.GameDetailUi
import com.nendo.argosy.ui.screens.gamedetail.GameDetailUiState
import com.nendo.argosy.ui.screens.gamedetail.GameDetailViewModel
import com.nendo.argosy.ui.screens.gamedetail.OverviewStop
import com.nendo.argosy.ui.theme.generated.ComponentDefaults

@Composable
internal fun GameDetailBackdrop(
    game: GameDetailUi,
    uiState: GameDetailUiState,
    onRepairBackground: (failedPath: String) -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = ComponentDefaults.GameDetail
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
        DetailScrim(dense = uiState.detailFocus.section != DetailSection.OVERVIEW)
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
    val layout = uiState.detailLayout
    val focus = uiState.detailFocus
    val entries = layout.sections.map { DetailRailEntry(it.icon, stringResource(it.labelRes)) }
    DetailFrame(
        entries = entries,
        currentIndex = layout.sections.indexOf(focus.section),
        railFocused = focus.zone == DetailZone.RAIL,
        onSelectEntry = { index -> layout.sections.getOrNull(index)?.let(viewModel::focusDetailRail) },
        onBackTap = onBackTap,
        backDescription = stringResource(R.string.gamedetail_header_back_desc),
        modifier = modifier,
        onNarrowChanged = viewModel::setNarrowLayout
    ) { narrow ->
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
                        onDescriptionPositioned = onDescriptionPositioned,
                        onButtonsStacked = viewModel::setOverviewButtonsStacked,
                        onBodyStacked = viewModel::setOverviewBodyStacked
                    )
                    DetailSection.PLAY_TIME -> PlayTimeSection(
                        game = game,
                        history = uiState.playHistory,
                        friends = uiState.friendsPlayTime,
                        stops = layout.playTime,
                        focusedIndex = focus.indexIn(DetailSection.PLAY_TIME),
                        scroll = overviewScroll,
                        onTap = { viewModel.tapDetailStop(DetailSection.PLAY_TIME, it, onNavigateToGame) }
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
