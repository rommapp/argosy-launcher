package com.nendo.argosy.ui.screens.home

import android.graphics.Bitmap
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import com.nendo.argosy.ui.common.ExpandingClipShape
import com.nendo.argosy.ui.components.GameVideoPlayer
import com.nendo.argosy.ui.screens.home.delegates.VideoPreviewPhase
import com.nendo.argosy.ui.theme.Dimens
import com.nendo.argosy.ui.theme.Motion
import com.nendo.argosy.ui.theme.reducedMotion
import com.nendo.argosy.ui.theme.generated.ComponentDefaults
import com.nendo.argosy.ui.util.clickableNoFocus
import kotlinx.coroutines.delay

@Composable
internal fun HomeColumnsTakeover(
    uiState: HomeUiState,
    columnBounds: () -> Rect?,
    progress: () -> Float,
    onReady: (String) -> Unit,
    onError: (String) -> Unit,
    onBeginTakeover: (String) -> Unit,
    onShowInfo: (String) -> Unit,
    onFinishRestore: () -> Unit,
    onTap: () -> Unit,
    onLongPress: () -> Unit,
    onCoverLoadFailed: (Long, String) -> Unit,
    onCoverLoaded: (Long, Bitmap) -> Unit,
    modifier: Modifier = Modifier
) {
    val videoClip = uiState.videoPreviewClip ?: return
    val phase = uiState.videoPreviewPhase
    if (phase == VideoPreviewPhase.IDLE) return
    val bounds = columnBounds() ?: return
    val reduced = reducedMotion()
    val expandMs = if (reduced) 0 else Motion.durationMedium
    val beginTakeover by rememberUpdatedState(onBeginTakeover)
    val showInfo by rememberUpdatedState(onShowInfo)
    val finishRestore by rememberUpdatedState(onFinishRestore)
    LaunchedEffect(phase, videoClip.key, reduced) {
        when (phase) {
            VideoPreviewPhase.PLAYING -> {
                if (!reduced) delay(ComponentDefaults.HomeColumns.takeoverBeatMs.toLong())
                beginTakeover(videoClip.key)
            }
            VideoPreviewPhase.EXPANDED -> {
                delay((expandMs + ComponentDefaults.HomeColumns.takeoverInfoDelayMs).toLong())
                showInfo(videoClip.key)
            }
            VideoPreviewPhase.RESTORING -> {
                delay(expandMs.toLong())
                finishRestore()
            }
            VideoPreviewPhase.IDLE, VideoPreviewPhase.LOADING, VideoPreviewPhase.INFO -> Unit
        }
    }
    val videoAlpha by animateFloatAsState(
        targetValue = if (phase == VideoPreviewPhase.PLAYING || phase.isExpanded) 1f else 0f,
        animationSpec = if (reduced) snap<Float>() else tween<Float>(Motion.durationMedium, easing = Motion.argosyEase),
        label = "takeover-video"
    )
    val infoShown by animateFloatAsState(
        targetValue = if (phase == VideoPreviewPhase.INFO) 1f else 0f,
        animationSpec = if (reduced) snap<Float>() else tween<Float>(Motion.durationMedium, easing = Motion.argosyEase),
        label = "takeover-info"
    )
    var origin by remember { mutableStateOf(Offset.Zero) }
    val radiusPx = with(LocalDensity.current) { Dimens.radiusPanel.toPx() }
    Box(modifier.fillMaxSize().onGloballyPositioned { origin = it.positionInRoot() }) {
        Box(
            Modifier
                .fillMaxSize()
                .graphicsLayer {
                    shape = ExpandingClipShape(bounds.translate(-origin), progress(), radiusPx)
                    clip = true
                    alpha = videoAlpha
                }
        ) {
            GameVideoPlayer(
                clip = videoClip,
                muted = uiState.muteVideoPreview,
                onReady = { onReady(videoClip.key) },
                onError = { onError(videoClip.key) },
                modifier = Modifier.fillMaxSize()
            )
            Box(Modifier.matchParentSize().clickableNoFocus(onClick = onTap, onLongClick = onLongPress))
        }
        val column = uiState.columns.focusedColumn
        val item = uiState.columns.focusedItem
        val game = (item as? HomeRowItem.Game)?.game
        if (column != null && item != null && game != null && infoShown > 0f) {
            val friends = uiState.friendsFor(game)
            HomeVideoCaption(
                item = item,
                game = game,
                rowName = homeColumnTitle(column),
                rowFact = homeColumnFact(column, item, friends),
                friends = friends,
                style = uiState.videoOverlayStyle,
                shown = { infoShown },
                onCoverLoadFailed = onCoverLoadFailed,
                onCoverLoaded = onCoverLoaded
            )
        }
    }
}
