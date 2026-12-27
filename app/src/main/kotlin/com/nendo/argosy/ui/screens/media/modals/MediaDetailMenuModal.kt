package com.nendo.argosy.ui.screens.media.modals

import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Gamepad
import androidx.compose.material.icons.outlined.RadioButtonUnchecked
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import com.nendo.argosy.R
import com.nendo.argosy.core.input.SoundType
import com.nendo.argosy.ui.components.FocusedScroll
import com.nendo.argosy.ui.components.Modal
import com.nendo.argosy.ui.input.InputHandler
import com.nendo.argosy.ui.input.InputResult
import com.nendo.argosy.ui.input.ModalInputEffect
import com.nendo.argosy.ui.primitives.OptionItem
import com.nendo.argosy.ui.screens.media.MediaMenuAction
import com.nendo.argosy.ui.screens.media.MediaMenuState
import com.nendo.argosy.ui.screens.media.MediaMenuTarget

/**
 * The Options menu of the media screens: the rows the menu state carries, with moves and confirms
 * reported to the caller.
 */
@Composable
fun MediaDetailMenuModalHost(
    menu: MediaMenuState?,
    onMove: (Int) -> Unit,
    onFocus: (Int) -> Unit,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val currentOnMove by rememberUpdatedState(onMove)
    val currentOnConfirm by rememberUpdatedState(onConfirm)
    val currentOnDismiss by rememberUpdatedState(onDismiss)

    val inputHandler = remember {
        object : InputHandler {
            override fun onUp(): InputResult {
                currentOnMove(-1)
                return InputResult.HANDLED
            }

            override fun onDown(): InputResult {
                currentOnMove(1)
                return InputResult.HANDLED
            }

            override fun onConfirm(): InputResult {
                currentOnConfirm()
                return InputResult.HANDLED
            }

            override fun onBack(): InputResult {
                currentOnDismiss()
                return InputResult.handled(SoundType.CLOSE_MODAL)
            }

            override fun onSelect(): InputResult {
                currentOnDismiss()
                return InputResult.handled(SoundType.CLOSE_MODAL)
            }

            override fun onLeft(): InputResult = InputResult.HANDLED
            override fun onRight(): InputResult = InputResult.HANDLED
            override fun onMenu(): InputResult = InputResult.HANDLED
            override fun onSecondaryAction(): InputResult = InputResult.HANDLED
            override fun onContextMenu(): InputResult = InputResult.HANDLED
            override fun onPrevSection(): InputResult = InputResult.HANDLED
            override fun onNextSection(): InputResult = InputResult.HANDLED
            override fun onPrevTrigger(): InputResult = InputResult.HANDLED
            override fun onNextTrigger(): InputResult = InputResult.HANDLED
            override fun onLeftStickClick(): InputResult = InputResult.HANDLED
            override fun onRightStickClick(): InputResult = InputResult.HANDLED
            override fun onLongConfirm(): InputResult = InputResult.HANDLED
            override fun onLongSelect(): InputResult = InputResult.HANDLED
        }
    }

    ModalInputEffect(active = menu != null, handler = inputHandler)

    val content = menu ?: return
    Modal(
        title = content.title,
        modifier = modifier,
        subtitle = content.subtitle,
        onDismiss = onDismiss
    ) {
        val listState = rememberLazyListState()
        FocusedScroll(listState = listState, focusedIndex = content.focusedIndex)
        LazyColumn(
            state = listState,
            modifier = Modifier.weight(1f, fill = false)
        ) {
            itemsIndexed(
                items = content.actions,
                key = { _, action -> action.key }
            ) { index, action ->
                OptionItem(
                    icon = action.iconFor(content),
                    label = stringResource(action.labelFor(content)),
                    isFocused = index == content.focusedIndex,
                    isEnabled = !content.isBusy,
                    onClick = {
                        onFocus(index)
                        onConfirm()
                    }
                )
            }
        }
    }
}

private val MediaMenuAction.key: String
    get() = when (this) {
        MediaMenuAction.OpenDetails -> "details"
        MediaMenuAction.StartOver -> "start_over"
        MediaMenuAction.ToggleWatched -> "watched"
        MediaMenuAction.ToggleFavorite -> "favorite"
        MediaMenuAction.Download -> "download"
        MediaMenuAction.RemoveDownloads -> "remove_downloads"
        MediaMenuAction.DownloadSeason -> "download_season"
        MediaMenuAction.RemoveSeasonDownloads -> "remove_season_downloads"
        MediaMenuAction.RefreshSeries -> "refresh"
        MediaMenuAction.RefreshLibrary -> "refresh_library"
        MediaMenuAction.GoToLibrary -> "library"
        MediaMenuAction.EditButtons -> "buttons"
    }

internal fun MediaMenuAction.labelFor(menu: MediaMenuState): Int = when (this) {
    MediaMenuAction.OpenDetails -> R.string.media_menu_details
    MediaMenuAction.StartOver -> R.string.media_menu_start_over
    MediaMenuAction.ToggleWatched -> if (menu.targetPlayed) {
        R.string.media_detail_menu_mark_unwatched
    } else {
        R.string.media_detail_menu_mark_watched
    }
    MediaMenuAction.ToggleFavorite -> if (menu.targetIsFavorite) {
        R.string.media_detail_menu_remove_favorite
    } else {
        R.string.media_detail_menu_favorite
    }
    MediaMenuAction.Download -> when {
        menu.target == MediaMenuTarget.EPISODE -> R.string.media_menu_download_episode
        menu.targetIsSeries -> R.string.media_menu_download_episodes
        else -> R.string.media_detail_menu_download
    }
    MediaMenuAction.RemoveDownloads -> if (menu.target == MediaMenuTarget.EPISODE) {
        R.string.media_menu_remove_episode_download
    } else {
        R.string.media_detail_menu_remove_downloads
    }
    MediaMenuAction.DownloadSeason -> R.string.media_menu_download_season
    MediaMenuAction.RemoveSeasonDownloads -> R.string.media_menu_remove_season_downloads
    MediaMenuAction.RefreshSeries -> if (menu.isBusy) {
        R.string.media_detail_menu_refreshing
    } else {
        R.string.media_detail_menu_refresh_from_server
    }
    MediaMenuAction.RefreshLibrary -> R.string.media_menu_refresh_library
    MediaMenuAction.GoToLibrary -> R.string.media_detail_menu_go_to_library
    MediaMenuAction.EditButtons -> R.string.media_menu_edit_buttons
}

private fun MediaMenuAction.iconFor(menu: MediaMenuState): ImageVector = when (this) {
    MediaMenuAction.OpenDetails -> Icons.Default.Info
    MediaMenuAction.StartOver -> Icons.Default.Replay
    MediaMenuAction.ToggleWatched ->
        if (menu.targetPlayed) Icons.Outlined.CheckCircle else Icons.Outlined.RadioButtonUnchecked
    MediaMenuAction.ToggleFavorite ->
        if (menu.targetIsFavorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder
    MediaMenuAction.Download, MediaMenuAction.DownloadSeason -> Icons.Default.Download
    MediaMenuAction.RemoveDownloads, MediaMenuAction.RemoveSeasonDownloads -> Icons.Default.Delete
    MediaMenuAction.RefreshSeries, MediaMenuAction.RefreshLibrary -> Icons.Default.Refresh
    MediaMenuAction.GoToLibrary -> Icons.Default.VideoLibrary
    MediaMenuAction.EditButtons -> Icons.Outlined.Gamepad
}
