package com.nendo.argosy.ui.retro

import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.offset
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.IntOffset
import com.nendo.argosy.ui.common.backdropPath
import com.nendo.argosy.ui.common.rememberResolvedArt
import com.nendo.argosy.ui.components.launch.LaunchArtBackdrop
import com.nendo.argosy.ui.components.launchStatusPhase
import com.nendo.argosy.ui.theme.reducedMotion
import kotlin.math.roundToInt

private const val FADE_STEPS = 4

/**
 * How long the bars and cards take to move off the screen when a game starts.
 */
const val RETRO_LEAVE_MS = 260

/**
 * How far a page has cleared the screen for a starting game, from 0 to 1. It comes back after the
 * picture is whole again. With reduced motion it stays at 0.
 */
@Composable
fun rememberRetroLeave(): () -> Float {
    val leaves = launchStatusPhase() != null && !reducedMotion()
    val gone = animateFloatAsState(
        targetValue = if (leaves) 1f else 0f,
        animationSpec = if (leaves) {
            tween(RETRO_LEAVE_MS, easing = FastOutLinearInEasing)
        } else {
            tween(RETRO_LEAVE_MS, delayMillis = pixelMosaicMs(), easing = LinearOutSlowInEasing)
        },
        label = "retro-leave"
    )
    return remember(gone) { { gone.value } }
}

/**
 * The launch screen's picture of [gameId] behind a page that is [leave] of the way out.
 */
@Composable
fun RetroLaunchScene(gameId: Long?, leave: () -> Float) {
    val leaving by remember(leave) { derivedStateOf { leave() > 0f } }
    if (!leaving || gameId == null) return
    LaunchArtBackdrop(rememberResolvedArt(gameId)?.backdropPath, Modifier.graphicsLayer { alpha = leave() })
}

/**
 * [y] grid pixels down, read as the layout is placed.
 */
fun Modifier.pixelDown(y: () -> Int): Modifier = offset { IntOffset(0, y() * density.roundToInt()) }

/**
 * Fades this out in a few flat steps as [gone] goes from 0 to 1.
 */
fun Modifier.fadesInSteps(gone: () -> Float): Modifier =
    graphicsLayer { alpha = 1f - (gone() * FADE_STEPS).roundToInt() / FADE_STEPS.toFloat() }
