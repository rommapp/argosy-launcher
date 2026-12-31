package com.nendo.argosy.libretro.ui

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.SemanticsPropertyKey
import androidx.compose.ui.semantics.SemanticsPropertyReceiver
import androidx.compose.ui.semantics.semantics
import com.nendo.argosy.domain.model.LaunchProgress
import com.nendo.argosy.domain.model.LaunchStep
import com.nendo.argosy.ui.common.ReportCoverGlowFocus
import com.nendo.argosy.ui.components.launch.CalmLaunchContent
import com.nendo.argosy.ui.components.launch.LaunchArtBackdrop
import com.nendo.argosy.ui.theme.PixelLook
import com.nendo.argosy.ui.theme.generated.ComponentDefaults
import com.nendo.argosy.ui.theme.reducedMotion

/**
 * The arrival cover's current opacity, 1 opaque to 0 clear, for tests that step the clock frame
 * by frame.
 */
val ArrivalAlpha = SemanticsPropertyKey<Float>("ArrivalAlpha")

private var SemanticsPropertyReceiver.arrivalAlpha by ArrivalAlpha

/**
 * A full-size cover over the game with the launch content: [gameTitle] and [coverPath] or the cover
 * art of [gameId], over [backdropPath] or the theme backdrop. Opaque until [revealed], then fades
 * out linearly over [ComponentDefaults.LaunchOverlay.arrivalMs], or at once under reduced motion.
 * Takes no input and draws nothing before [contentReady] or once clear.
 */
@Composable
fun GameArrival(
    revealed: Boolean,
    gameId: Long?,
    gameTitle: String?,
    modifier: Modifier = Modifier,
    coverPath: String? = null,
    backdropPath: String? = null,
    contentReady: Boolean = true
) {
    val reduced = reducedMotion()
    val target = if (revealed) 0f else 1f
    val animated by animateFloatAsState(
        targetValue = target,
        animationSpec = tween(
            durationMillis = if (reduced) 0 else ComponentDefaults.LaunchOverlay.arrivalMs,
            easing = LinearEasing
        ),
        label = "gameArrival"
    )
    val alpha = if (reduced) target else animated
    val progress = remember(gameId, gameTitle) { LaunchProgress(gameTitle, LaunchStep.Launching, gameId) }
    if (PixelLook.isOn) ReportCoverGlowFocus(gameId, coverPath)
    Box(
        modifier = modifier
            .fillMaxSize()
            .semantics { arrivalAlpha = alpha }
    ) {
        if (contentReady && alpha > 0f) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer { this.alpha = alpha },
                contentAlignment = Alignment.Center
            ) {
                LaunchArtBackdrop(artPath = backdropPath)
                CalmLaunchContent(progress = progress, onCancel = {}, coverPath = coverPath)
            }
        }
    }
}
