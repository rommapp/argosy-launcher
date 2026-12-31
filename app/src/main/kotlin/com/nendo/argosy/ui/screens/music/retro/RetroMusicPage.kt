package com.nendo.argosy.ui.screens.music.retro

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.nendo.argosy.R
import com.nendo.argosy.ui.components.InputButton
import com.nendo.argosy.ui.gamebuttons.overlayShown
import com.nendo.argosy.ui.input.LocalHintTapDispatch
import com.nendo.argosy.ui.navigation.Screen
import com.nendo.argosy.ui.retro.RetroJump
import com.nendo.argosy.ui.retro.RetroPage
import com.nendo.argosy.ui.retro.RetroPageBars
import com.nendo.argosy.ui.retro.rememberMenuSkin
import com.nendo.argosy.ui.retro.retroWindow
import com.nendo.argosy.ui.screens.music.MusicContentsUiState
import com.nendo.argosy.ui.screens.music.MusicHeaderButton
import com.nendo.argosy.ui.screens.music.MusicUiState
import com.nendo.argosy.ui.screens.music.MusicViewModel
import com.nendo.argosy.ui.screens.music.MusicZone
import com.nendo.argosy.ui.screens.music.labelRes
import kotlin.math.roundToInt

private const val MESSAGE_WIDTH = 400
private const val MESSAGE_HEIGHT = 130

/**
 * The Music page in the 16-bit look: a shelf of records, or the one that was opened.
 */
@Composable
fun RetroMusicPage(
    uiState: MusicUiState,
    viewModel: MusicViewModel,
    onOpenMusicSettings: () -> Unit,
    onOpenListening: () -> Unit,
    modifier: Modifier = Modifier
) {
    val art = rememberRetroSleeveArt()
    val quickNavigation by viewModel.quickNavigationEnabled.collectAsState()
    val press: (InputButton) -> Unit = LocalHintTapDispatch.current ?: {}
    val shoulders = if (quickNavigation) "LT" to "RT" else "L" to "R"
    val jump = if (uiState.contents == null && uiState.showsChrome) {
        RetroJump(stringResource(uiState.grouping.labelRes), shoulders.first, shoulders.second)
    } else {
        null
    }
    RetroPage(
        bars = RetroPageBars(Screen.Music.route, jump, if (overlayShown()) emptyList() else retroMusicButtons(uiState)),
        skin = rememberMenuSkin(),
        onJump = { delta -> if (jump != null) viewModel.cycleGrouping(delta) },
        onPress = press,
        modifier = modifier
    ) {
        val width = maxWidth.value.roundToInt()
        val height = maxHeight.value.roundToInt()
        val contents = uiState.contents
        if (contents != null) {
            val actions = remember(viewModel) { recordActions(viewModel) }
            RetroOpenedRecord(contents, uiState.playing, art, actions, width, height)
        } else {
            val layout = remember(width, height) { RetroShelfLayout(width, height) }
            Shelf(uiState, viewModel, art, layout, onOpenMusicSettings)
            if (uiState.showsChrome) {
                RetroMusicHeader(
                    state = uiState,
                    onGrouping = viewModel::selectGrouping,
                    onButton = { button ->
                        when (button) {
                            MusicHeaderButton.SEARCH -> viewModel.search.open()
                            MusicHeaderButton.LISTENING -> onOpenListening()
                        }
                    }
                )
            }
        }
    }
}

@Composable
private fun Shelf(
    uiState: MusicUiState,
    viewModel: MusicViewModel,
    art: RetroSleeveArt,
    layout: RetroShelfLayout,
    onOpenMusicSettings: () -> Unit
) {
    val messageWidth = minOf(MESSAGE_WIDTH, layout.windowWidth)
    val window = Modifier.retroWindow(
        x = (layout.width - messageWidth) / 2,
        y = (layout.height - MESSAGE_HEIGHT) / 2,
        width = messageWidth,
        height = MESSAGE_HEIGHT
    )
    when {
        uiState.hasNoSources -> RetroMusicMessage(
            message = RetroMessage(
                title = stringResource(R.string.music_library_empty_title),
                body = stringResource(R.string.music_library_empty_message),
                action = stringResource(R.string.music_library_empty_action)
            ),
            modifier = window,
            onAction = onOpenMusicSettings
        )
        uiState.loadFailed -> RetroMusicMessage(
            message = RetroMessage(
                title = stringResource(R.string.music_library_error_title),
                body = stringResource(R.string.music_library_error_message),
                action = stringResource(R.string.music_library_error_retry),
                actionFocused = uiState.zone == MusicZone.COLUMNS
            ),
            modifier = window,
            onAction = viewModel::retry
        )
        uiState.columns.isNotEmpty() -> {
            val tracks = rememberFirstTracks(viewModel.actions, uiState)
            RetroShelf(uiState, art, layout, remember(viewModel) { shelfActions(viewModel) })
            RetroShelfDetails(uiState, tracks, layout)
        }
        uiState.isLoading || uiState.sources == null -> RetroMusicLoading(window)
        else -> RetroMusicMessage(
            message = RetroMessage(
                title = stringResource(R.string.music_library_no_columns_title),
                body = stringResource(R.string.music_library_no_columns_message)
            ),
            modifier = window
        )
    }
}

private fun shelfActions(viewModel: MusicViewModel) = RetroShelfActions(
    onTap = { steps ->
        viewModel.focusColumns()
        viewModel.tapColumn(steps)
    },
    onHold = { steps ->
        viewModel.focusColumns()
        if (steps == 0) viewModel.openFocusedColumnOptions() else viewModel.tapColumn(steps)
    },
    onSwipe = { delta ->
        viewModel.focusColumns()
        viewModel.moveColumnFocus(delta)
    },
    onFlip = { delta -> viewModel.moveStack(delta) }
)

private fun recordActions(viewModel: MusicViewModel) = RetroRecordActions(
    onAction = viewModel::confirmContentsAction,
    onAlbum = viewModel::selectAlbum,
    onTrack = viewModel::playTrackAt,
    onTrackHold = viewModel::openTrackOptionsAt,
    onMove = { delta -> viewModel.playlistActions.moveFocused(delta) },
    onEndMove = { viewModel.playlistActions.endMove() },
    onRetry = viewModel::retryContents
)

@Composable
internal fun retroMusicButtons(state: MusicUiState): List<Pair<InputButton, String>> {
    val back = InputButton.B to stringResource(R.string.retro_music_action_back)
    val filter = InputButton.X to stringResource(R.string.music_library_footer_filter)
    val contents = state.contents
    return when {
        contents != null && contents.isMoving -> listOf(InputButton.A to stringResource(R.string.retro_music_action_done))
        contents != null -> listOfNotNull(openedButton(contents), back)
        !state.showsChrome -> listOf(back)
        state.showsColumns -> listOf(InputButton.Y to stringResource(R.string.music_library_footer_play), filter)
        else -> listOf(filter, back)
    }
}

@Composable
private fun openedButton(contents: MusicContentsUiState): Pair<InputButton, String>? {
    val action = contents.actionFocus
    return when {
        contents.loadFailed -> InputButton.A to stringResource(R.string.music_library_error_retry)
        action != null -> InputButton.A to stringResource(action.nameRes)
        contents.tracks.isEmpty() -> null
        !contents.isFlat -> InputButton.Y to stringResource(R.string.music_library_footer_play_album)
        else -> InputButton.A to stringResource(R.string.retro_music_action_play)
    }
}
