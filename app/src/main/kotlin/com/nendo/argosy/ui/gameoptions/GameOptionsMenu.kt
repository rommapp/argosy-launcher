package com.nendo.argosy.ui.gameoptions

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.CallSplit
import androidx.compose.material.icons.automirrored.filled.PlaylistAdd
import androidx.compose.material.icons.filled.Album
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Checklist
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.DriveFileRenameOutline
import androidx.compose.material.icons.filled.Texture
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.InstallMobile
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.LinkOff
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.RemoveCircleOutline
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.Tag
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.Tv
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.outlined.Monitor
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.text.style.TextOverflow
import com.nendo.argosy.R
import com.nendo.argosy.core.input.SoundType
import com.nendo.argosy.data.preferences.MenuWrapMode
import com.nendo.argosy.ui.components.FocusedScroll
import com.nendo.argosy.ui.input.InputHandler
import com.nendo.argosy.ui.input.InputResult
import com.nendo.argosy.ui.input.ModalInputEffect
import com.nendo.argosy.ui.primitives.GroupHeader
import com.nendo.argosy.ui.primitives.OptionItem
import com.nendo.argosy.ui.primitives.Overlay
import com.nendo.argosy.ui.primitives.OverlayTier
import com.nendo.argosy.ui.theme.Dimens
import com.nendo.argosy.ui.theme.LocalArgosyTheme
import com.nendo.argosy.ui.theme.LocalArgosyType
import com.nendo.argosy.ui.util.scrollEdgeFade

private data class GameOptionsShown(val title: String, val rows: List<GameOptionRow>)

/**
 * The Options menu of one game, on every host. It is open while [controller] holds a focus index
 * and [rows] is not empty, and takes gamepad input for as long. [onAction] runs a row from a tap
 * or Confirm and returns the sound result of Confirm. [onAdjust] steps an adjustable row.
 */
@Composable
fun GameOptionsMenu(
    controller: GameOptionsController,
    title: String,
    rows: List<GameOptionRow>,
    onAction: (GameOptionRow) -> InputResult,
    onDismiss: () -> Unit,
    wrapMode: () -> MenuWrapMode = { MenuWrapMode.HARD_STOP },
    onAdjust: (GameOptionRow, Int) -> Unit = { _, _ -> }
) {
    val focusIndex by controller.focusIndex.collectAsState()
    val open = focusIndex != null && rows.isNotEmpty()
    val currentRows by rememberUpdatedState(rows)
    val currentOnAction by rememberUpdatedState(onAction)
    val currentOnDismiss by rememberUpdatedState(onDismiss)
    val currentOnAdjust by rememberUpdatedState(onAdjust)
    val currentWrapMode by rememberUpdatedState(wrapMode)

    val inputHandler = remember(controller) {
        object : InputHandler {
            override fun onUp(): InputResult = moved(controller.move(-1, currentRows, currentWrapMode()))

            override fun onDown(): InputResult = moved(controller.move(1, currentRows, currentWrapMode()))

            override fun onLeft(): InputResult = adjust(-1)

            override fun onRight(): InputResult = adjust(1)

            override fun onConfirm(): InputResult {
                val row = controller.focusedRow(currentRows)
                if (row == null || !row.isEnabled) return InputResult.handled(SoundType.SILENT)
                return currentOnAction(row)
            }

            override fun onBack(): InputResult {
                currentOnDismiss()
                return InputResult.HANDLED
            }

            override fun onMenu(): InputResult {
                currentOnDismiss()
                return InputResult.UNHANDLED
            }

            override fun onSelect(): InputResult {
                currentOnDismiss()
                return InputResult.HANDLED
            }

            override fun onSecondaryAction(): InputResult = InputResult.HANDLED
            override fun onContextMenu(): InputResult = InputResult.HANDLED
            override fun onPrevSection(): InputResult = InputResult.HANDLED
            override fun onNextSection(): InputResult = InputResult.HANDLED
            override fun onPrevTrigger(): InputResult = InputResult.HANDLED
            override fun onNextTrigger(): InputResult = InputResult.HANDLED
            override fun onLeftStickClick(): InputResult = InputResult.HANDLED
            override fun onRightStickClick(): InputResult = InputResult.HANDLED
            override fun onRightStickUp(): InputResult = InputResult.HANDLED
            override fun onRightStickDown(): InputResult = InputResult.HANDLED
            override fun onRightStickLeft(): InputResult = InputResult.HANDLED
            override fun onRightStickRight(): InputResult = InputResult.HANDLED
            override fun onLongConfirm(): InputResult = InputResult.HANDLED
            override fun onLongSelect(): InputResult = InputResult.HANDLED

            private fun moved(moved: Boolean): InputResult =
                if (moved) InputResult.HANDLED else InputResult.handled(SoundType.BOUNDARY)

            private fun adjust(delta: Int): InputResult {
                val row = controller.focusedRow(currentRows)
                if (row != null && row.isAdjustable && row.isEnabled) currentOnAdjust(row, delta)
                return InputResult.HANDLED
            }
        }
    }
    ModalInputEffect(active = open, handler = inputHandler, onInputLost = { currentOnDismiss() })

    var lastShown by remember { mutableStateOf<GameOptionsShown?>(null) }
    LaunchedEffect(open, title, rows) {
        if (open) lastShown = GameOptionsShown(title, rows)
    }
    val shown = if (open) GameOptionsShown(title, rows) else lastShown
    val shownFocus = focusIndex ?: -1

    val listState = rememberLazyListState()
    FocusedScroll(
        listState = listState,
        focusedIndex = if (open) gameOptionsListIndex(rows, shownFocus) else -1
    )

    Overlay(
        onDismiss = onDismiss,
        visible = open,
        tier = OverlayTier.List,
        maxWidth = Dimens.modalWidth
    ) {
        if (shown == null) return@Overlay
        Column(modifier = Modifier.padding(Dimens.spacingLg)) {
            Text(
                text = shown.title,
                style = LocalArgosyType.current.body,
                color = LocalArgosyTheme.current.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = Dimens.spacingSm)
            )
            Spacer(modifier = Modifier.height(Dimens.spacingSm))
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .weight(1f, fill = false)
                    .scrollEdgeFade(listState)
            ) {
                shown.rows.forEachIndexed { index, row ->
                    if (startsGroup(shown.rows, index)) {
                        item(key = "group:${row.group.name}", contentType = "group") {
                            GroupHeader(
                                title = stringResource(row.group.titleRes),
                                ruled = true,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = Dimens.spacingSm, bottom = Dimens.spacingXs)
                            )
                        }
                    }
                    item(key = row.key, contentType = "row") {
                        OptionItem(
                            label = row.label.resolve(),
                            subtext = row.disabledReasonRes?.let { stringResource(it) },
                            icon = row.icon.imageVector(),
                            value = row.value?.resolve(),
                            isFocused = index == shownFocus,
                            isDangerous = row.isDanger,
                            isEnabled = row.isEnabled,
                            onClick = {
                                controller.focus(index)
                                onAction(row)
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun GameOptionText.resolve(): String {
    val argument: Any? = number ?: text ?: textRes?.let { stringResource(it) }
    return when {
        res == null -> argument?.toString().orEmpty()
        argument == null -> stringResource(res)
        else -> stringResource(res, argument)
    }
}

@Composable
private fun GameOptionIcon.imageVector(): ImageVector = when (this) {
    GameOptionIcon.PLAY -> Icons.Default.PlayArrow
    GameOptionIcon.INSTALL -> Icons.Default.InstallMobile
    GameOptionIcon.DOWNLOAD -> Icons.Default.Download
    GameOptionIcon.STREAM -> ImageVector.vectorResource(R.drawable.ic_stream_play_network)
    GameOptionIcon.DISPLAY -> Icons.Default.Tv
    GameOptionIcon.MOVE_DISPLAY -> Icons.Outlined.Monitor
    GameOptionIcon.CLOSE -> Icons.Default.Close
    GameOptionIcon.DETAILS -> Icons.Default.Info
    GameOptionIcon.DISC -> Icons.Default.Album
    GameOptionIcon.VARIANT_FILE -> Icons.AutoMirrored.Filled.CallSplit
    GameOptionIcon.START_OPTIONS -> Icons.Default.Tune
    GameOptionIcon.SYNC_SAVES -> Icons.Default.CloudSync
    GameOptionIcon.FRIENDS -> Icons.Default.Group
    GameOptionIcon.PER_GAME_SETTINGS -> Icons.Default.Settings
    GameOptionIcon.SAVES -> Icons.Default.Save
    GameOptionIcon.CLOUD_BACKUP -> Icons.Default.Cloud
    GameOptionIcon.FAVORITE_ON -> Icons.Default.Favorite
    GameOptionIcon.FAVORITE_OFF -> Icons.Default.FavoriteBorder
    GameOptionIcon.RATINGS -> Icons.Default.Star
    GameOptionIcon.COLLECTION -> Icons.AutoMirrored.Filled.PlaylistAdd
    GameOptionIcon.HOME_GRID -> Icons.Default.GridView
    GameOptionIcon.ACTIVE_VARIANT -> Icons.Default.Layers
    GameOptionIcon.ARTWORK -> Icons.Default.Image
    GameOptionIcon.PATTERN -> Icons.Default.Texture
    GameOptionIcon.RENAME ->Icons.Default.DriveFileRenameOutline
    GameOptionIcon.MUSIC -> Icons.Default.LibraryMusic
    GameOptionIcon.LAUNCHER -> Icons.Default.SwapHoriz
    GameOptionIcon.SPEEDRUN -> Icons.Default.Timer
    GameOptionIcon.NOT_INTERESTED -> Icons.Default.Block
    GameOptionIcon.TITLE_ID -> Icons.Default.Tag
    GameOptionIcon.FILES -> Icons.Default.Checklist
    GameOptionIcon.REFRESH -> Icons.Default.Refresh
    GameOptionIcon.RESYNC -> Icons.Default.Sync
    GameOptionIcon.MATCH -> Icons.Default.Search
    GameOptionIcon.DELETE -> Icons.Default.DeleteOutline
    GameOptionIcon.UNLINK -> Icons.Default.LinkOff
    GameOptionIcon.REMOVE_ORIGINAL -> Icons.Default.DeleteSweep
    GameOptionIcon.REMOVE_FROM_HOME -> Icons.Default.Home
    GameOptionIcon.REMOVE_FROM_LIBRARY -> Icons.Default.RemoveCircleOutline
    GameOptionIcon.REMOVE_FROM_COLLECTION -> Icons.Default.RemoveCircleOutline
    GameOptionIcon.HIDE -> Icons.Default.VisibilityOff
    GameOptionIcon.SHOW -> Icons.Default.Visibility
    GameOptionIcon.EDIT_HOME -> Icons.Default.Edit
    GameOptionIcon.FILTER -> Icons.Default.FilterList
    GameOptionIcon.VIEW_SETTINGS -> Icons.Default.Tune
}
