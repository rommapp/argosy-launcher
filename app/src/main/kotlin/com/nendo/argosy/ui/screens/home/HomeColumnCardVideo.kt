package com.nendo.argosy.ui.screens.home

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import com.nendo.argosy.ui.components.GameVideoPlayer
import com.nendo.argosy.ui.theme.Motion
import com.nendo.argosy.ui.util.clickableNoFocus

@Composable
internal fun BoxScope.HomeColumnCardVideo(
    uiState: HomeUiState,
    onReady: (String) -> Unit,
    onError: (String) -> Unit,
    onTap: () -> Unit,
    onLongPress: () -> Unit
) {
    val clip = uiState.videoPreviewClip ?: return
    if (!uiState.isVideoPreviewLoading && !uiState.isVideoPreviewActive) return
    val videoAlpha by animateFloatAsState(
        targetValue = if (uiState.isVideoPreviewActive) 1f else 0f,
        animationSpec = tween(Motion.durationMedium, easing = Motion.argosyEase),
        label = "column-card-video"
    )
    Box(Modifier.matchParentSize().graphicsLayer { alpha = videoAlpha }) {
        GameVideoPlayer(
            clip = clip,
            muted = uiState.muteVideoPreview,
            onReady = { onReady(clip.key) },
            onError = { onError(clip.key) },
            modifier = Modifier.fillMaxSize()
        )
        Box(
            Modifier
                .matchParentSize()
                .background(Color.Black.copy(alpha = uiState.videoWallpaperDim.alpha))
                .clickableNoFocus(onClick = onTap, onLongClick = onLongPress)
        )
    }
}
