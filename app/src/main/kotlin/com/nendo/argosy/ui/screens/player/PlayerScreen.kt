package com.nendo.argosy.ui.screens.player

import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.nendo.argosy.R
import com.nendo.argosy.ui.primitives.ArgosyConfirmModal
import com.nendo.argosy.ui.primitives.FocusIndicators
import com.nendo.argosy.ui.primitives.argosyFocusIndicators
import com.nendo.argosy.ui.theme.Dimens
import com.nendo.argosy.ui.theme.LocalArgosyTheme
import com.nendo.argosy.ui.util.clickableNoFocus

private const val CHROME_SCRIM_ALPHA = 0.75f

/**
 * The player window: picture underneath, chrome on top, lists over both.
 *
 * The picture is a plain surface with the stock controls switched off. The launcher decides
 * selection itself everywhere else and this screen is no exception; a second set of controls with
 * its own focus behaviour underneath ours is how a d-pad ends up moving two things at once.
 */
@OptIn(UnstableApi::class)
@Composable
fun PlayerScreen(viewModel: PlayerViewModel) {
    val state by viewModel.uiState.collectAsState()
    val player by viewModel.player.collectAsState()
    val theme = LocalArgosyTheme.current

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .then(
                if (state.controlsLocked) {
                    Modifier.pointerInput(Unit) {
                        detectTapGestures(onDoubleTap = { viewModel.unlockControls() })
                    }
                } else {
                    Modifier.clickableNoFocus { viewModel.chrome.toggle() }
                }
            )
    ) {
        AndroidView(
            factory = { context ->
                PlayerView(context).apply {
                    useController = false
                    setShutterBackgroundColor(android.graphics.Color.BLACK)
                }
            },
            update = { view ->
                view.player = player
                view.resizeMode = if (state.videoScale == PlayerVideoScale.FILL) {
                    AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                } else {
                    AspectRatioFrameLayout.RESIZE_MODE_FIT
                }
            },
            modifier = Modifier.fillMaxSize()
        )

        if (state.isLoading || state.isBuffering) {
            CircularProgressIndicator(
                color = theme.accent,
                modifier = Modifier
                    .align(Alignment.Center)
                    .size(Dimens.iconXl)
            )
        }

        AnimatedVisibility(
            visible = state.isChromeVisible && state.errorMessage == null,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.fillMaxSize()
        ) {
            PlayerChrome(state = state, viewModel = viewModel)
        }

        state.errorMessage?.let { message ->
            PlayerErrorPanel(
                message = message,
                onRetry = { viewModel.retry() },
                onClose = { viewModel.requestExit() },
                modifier = Modifier.align(Alignment.Center)
            )
        }

        val countdown = state.autoplayCountdownSeconds
        val next = state.nextEpisode
        if (countdown != null && next != null) {
            PlayerAutoplayPanel(
                label = next.label,
                secondsRemaining = countdown,
                onPlayNow = { viewModel.confirmAutoplay() },
                onCancel = { viewModel.cancelAutoplay() },
                modifier = Modifier.align(Alignment.Center)
            )
        }

        PlayerOverlayHost(
            state = state,
            onSelect = { index ->
                viewModel.chrome.setOverlayIndex(index)
                viewModel.confirmOverlaySelection()
            },
            onQualityWheelSelect = { wheel, value ->
                viewModel.quality.focusWheel(wheel)
                viewModel.quality.setWheelValue(wheel, value)
            },
            onQualityApply = { viewModel.quality.applyDraft() },
            onDismiss = { viewModel.chrome.closeOverlay() }
        )

        ArgosyConfirmModal(
            visible = state.showExitConfirm,
            title = stringResource(R.string.media_player_exit_title),
            message = stringResource(R.string.media_player_exit_message),
            confirmLabel = stringResource(R.string.media_player_exit_confirm),
            cancelLabel = stringResource(R.string.media_player_exit_cancel),
            onConfirm = { viewModel.confirmExit() },
            onDismiss = { viewModel.dismissExitConfirm() },
            focusedIndex = state.exitConfirmIndex
        )
    }
}

@Composable
private fun PlayerChrome(state: PlayerUiState, viewModel: PlayerViewModel) {
    val theme = LocalArgosyTheme.current
    val trickplayTile = remember(state.previewPositionMs, state.trickplay, state.itemId) {
        if (state.isScrubbing) viewModel.trickplayTile(state.previewPositionMs) else null
    }

    Column(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(Color.Black.copy(alpha = CHROME_SCRIM_ALPHA))
                .padding(Dimens.playerChromePadding)
        ) {
            Text(
                text = state.title,
                style = MaterialTheme.typography.titleLarge,
                color = theme.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (state.subtitle.isNotBlank()) {
                Text(
                    text = state.subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = theme.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            state.playbackNotice?.let { notice ->
                Text(
                    text = notice,
                    style = MaterialTheme.typography.bodySmall,
                    color = theme.textFaint,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        Box(modifier = Modifier.weight(1f))

        PlayerTransportBar(
            state = state,
            trickplayTile = trickplayTile,
            onSeekToFraction = { viewModel.scrubToFraction(it) },
            onFocusScrubber = { viewModel.chrome.setFocusRow(PlayerRow.SCRUBBER) },
            onControlClick = { index ->
                viewModel.chrome.setControlIndex(index)
                viewModel.activateControl(state.controls.getOrNull(index))
            }
        )
    }
}

@Composable
private fun PlayerErrorPanel(
    message: String,
    onRetry: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    val theme = LocalArgosyTheme.current
    val shape = RoundedCornerShape(Dimens.radiusContainer)
    Column(
        modifier = modifier
            .width(Dimens.modalWidth)
            .clip(shape)
            .background(theme.surfaceOverlay)
            .padding(Dimens.spacingLg),
        verticalArrangement = Arrangement.spacedBy(Dimens.spacingMd)
    ) {
        Text(
            text = message,
            style = MaterialTheme.typography.bodyMedium,
            color = theme.textPrimary
        )
        Row(horizontalArrangement = Arrangement.spacedBy(Dimens.spacingSm)) {
            PanelButton(
                label = stringResource(R.string.media_player_error_retry),
                focused = true,
                onClick = onRetry
            )
            PanelButton(
                label = stringResource(R.string.media_player_error_close),
                focused = false,
                onClick = onClose
            )
        }
    }
}

/**
 * The offer of the next episode, with the seconds left to refuse it.
 *
 * Confirm takes it now and Back declines, which is what the pad already does here, so the two
 * buttons exist for touch rather than as the only way through.
 */
@Composable
private fun PlayerAutoplayPanel(
    label: String,
    secondsRemaining: Int,
    onPlayNow: () -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier
) {
    val theme = LocalArgosyTheme.current
    val shape = RoundedCornerShape(Dimens.radiusContainer)
    Column(
        modifier = modifier
            .width(Dimens.modalWidth)
            .clip(shape)
            .background(theme.surfaceOverlay)
            .padding(Dimens.spacingLg),
        verticalArrangement = Arrangement.spacedBy(Dimens.spacingMd)
    ) {
        Text(
            text = pluralStringResource(
                R.plurals.media_player_autoplay_countdown,
                secondsRemaining,
                secondsRemaining
            ),
            style = MaterialTheme.typography.labelMedium,
            color = theme.textSecondary
        )
        Text(
            text = label,
            style = MaterialTheme.typography.titleMedium,
            color = theme.textPrimary
        )
        Row(horizontalArrangement = Arrangement.spacedBy(Dimens.spacingSm)) {
            PanelButton(
                label = stringResource(R.string.media_player_autoplay_play_now),
                focused = true,
                onClick = onPlayNow
            )
            PanelButton(
                label = stringResource(R.string.media_player_autoplay_stop),
                focused = false,
                onClick = onCancel
            )
        }
    }
}

@Composable
private fun PanelButton(label: String, focused: Boolean, onClick: () -> Unit) {
    val theme = LocalArgosyTheme.current
    val shape = RoundedCornerShape(Dimens.radiusControl)
    Text(
        text = label,
        style = MaterialTheme.typography.labelLarge,
        color = if (focused) theme.accentInk else theme.textSecondary,
        modifier = Modifier
            .argosyFocusIndicators(focused = focused, indicators = FocusIndicators.Button, shape = shape)
            .clip(shape)
            .background(theme.surfaceRaised)
            .clickableNoFocus(onClick = onClick)
            .padding(horizontal = Dimens.buttonPaddingH, vertical = Dimens.buttonPaddingV)
    )
}
