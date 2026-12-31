package com.nendo.argosy.ui.retro

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.offset
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.IntOffset
import com.nendo.argosy.ui.components.launchStatusPhase
import com.nendo.argosy.ui.theme.reducedMotion
import kotlin.math.roundToInt

private const val FADE_STEPS = 4
private const val LEAVE_MS = 420

/**
 * How long the launch screen waits for the page under it to clear.
 */
val LocalLaunchDelayMs = compositionLocalOf { 0 }

/**
 * How long the page at [route] takes to clear the screen for a starting game, or 0 for one that stays.
 */
@Composable
fun retroLeaveMs(route: String?): Int = if (isRetroPage(route) && !reducedMotion()) LEAVE_MS else 0

/**
 * How far a page has cleared the screen for a starting game, from 0 to 1. With reduced motion it
 * stays at 0.
 */
@Composable
fun rememberRetroLeave(): () -> Float {
    val leaves = launchStatusPhase() != null && !reducedMotion()
    val gone = animateFloatAsState(
        targetValue = if (leaves) 1f else 0f,
        animationSpec = tween(LEAVE_MS, easing = FastOutSlowInEasing),
        label = "retro-leave"
    )
    return remember(gone) { { gone.value } }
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
