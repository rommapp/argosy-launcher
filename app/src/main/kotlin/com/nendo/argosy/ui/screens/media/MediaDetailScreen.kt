package com.nendo.argosy.ui.screens.media

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.res.stringResource
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.nendo.argosy.R
import com.nendo.argosy.ui.components.FooterHints
import com.nendo.argosy.ui.components.InputButton
import com.nendo.argosy.ui.components.LocalNavBarClearance
import com.nendo.argosy.ui.input.LocalInputDispatcher
import com.nendo.argosy.ui.navigation.Screen
import com.nendo.argosy.ui.screens.media.components.MediaDetailSkeleton
import com.nendo.argosy.ui.screens.media.components.MediaErrorState
import com.nendo.argosy.ui.screens.media.layout.MediaDetailBackdrop
import com.nendo.argosy.ui.screens.media.layout.MediaDetailContent
import com.nendo.argosy.ui.screens.media.modals.MediaDetailMenuModalHost
import com.nendo.argosy.ui.screens.media.modals.MediaDownloadModalHost
import com.nendo.argosy.ui.screens.media.modals.MediaResumeModalHost

/**
 * The detail page for a movie or a show, on the layout Game Details uses: a rail of sections
 * (Overview, Episodes, Cast, More Like This) beside one section at full size.
 */
@Composable
fun MediaDetailScreen(
    itemId: String,
    onBack: () -> Unit,
    onPlay: (itemId: String, startOver: Boolean) -> Unit,
    onNavigateToLibrary: (String) -> Unit = {},
    viewModel: MediaDetailViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsState()
    val backdropSettings by viewModel.backdropSettings.collectAsState()
    val inputDispatcher = LocalInputDispatcher.current

    LaunchedEffect(itemId) { viewModel.load(itemId) }

    val inputHandler = remember(viewModel, onBack, onPlay) {
        viewModel.createInputHandler(onBack = onBack, onPlay = onPlay)
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, inputHandler) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                inputDispatcher.subscribeView(inputHandler, forRoute = Screen.ROUTE_MEDIA_DETAIL)
                viewModel.republishCompanionDetail()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        inputDispatcher.subscribeView(inputHandler, forRoute = Screen.ROUTE_MEDIA_DETAIL)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            viewModel.clearCompanionDetail()
        }
    }

    val item = uiState.item
    Box(modifier = Modifier.fillMaxSize()) {
        MediaDetailBackdrop(imageUrl = item?.backdropUrl.orEmpty(), settings = backdropSettings)

        when {
            uiState.isLoading -> MediaDetailSkeleton()
            item == null -> MediaErrorState(
                message = uiState.errorMessage ?: stringResource(R.string.media_detail_open_failed)
            )
            else -> MediaDetailContent(
                item = item,
                uiState = uiState,
                viewModel = viewModel,
                onPlay = onPlay,
                onBackTap = { inputHandler.onBack() },
                modifier = Modifier.padding(bottom = LocalNavBarClearance.current)
            )
        }

        val overlayOpen = uiState.menu != null || uiState.downloadPrompt != null || uiState.resumePrompt != null
        if (item != null && !overlayOpen && uiState.shownFocus.section != MediaDetailSection.OVERVIEW) {
            val favoriteHint = if (item.isFavorite) {
                stringResource(R.string.media_detail_footer_unfavorite)
            } else {
                stringResource(R.string.media_detail_footer_favorite)
            }
            FooterHints(
                hints = listOf(InputButton.Y to favoriteHint),
                onHintClick = { button -> if (button == InputButton.Y) viewModel.toggleFavorite() }
            )
        }
    }

    MediaResumeModalHost(
        prompt = uiState.resumePrompt,
        onResume = { id ->
            viewModel.dismissResumePrompt()
            onPlay(id, false)
        },
        onStartOver = { id ->
            viewModel.dismissResumePrompt()
            onPlay(id, true)
        },
        onDismiss = viewModel::dismissResumePrompt
    )

    MediaDownloadModalHost(
        prompt = uiState.downloadPrompt,
        onMove = viewModel::moveDownloadFocus,
        onFocus = viewModel::focusDownloadOption,
        onConfirm = viewModel::confirmDownloadOption,
        onDismiss = viewModel::dismissDownloadPrompt,
        onCollapseSeason = viewModel::moveDownloadSideways,
        onCommitSelection = viewModel::commitEpisodeSelection
    )

    MediaDetailMenuModalHost(
        menu = uiState.menu,
        onMove = viewModel::moveMenuFocus,
        onFocus = viewModel::focusMenuOption,
        onConfirm = { viewModel.confirmMenuOption(onNavigateToLibrary, onPlay) },
        onDismiss = viewModel::dismissMenu
    )
}
