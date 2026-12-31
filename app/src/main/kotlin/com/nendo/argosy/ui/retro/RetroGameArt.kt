package com.nendo.argosy.ui.retro

import android.graphics.RenderEffect
import android.graphics.RuntimeShader
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.graphicsLayer
import com.nendo.argosy.domain.model.RetroBackdropKind
import com.nendo.argosy.ui.common.backdropPath
import com.nendo.argosy.ui.common.rememberResolvedArt
import com.nendo.argosy.ui.components.launch.LaunchArtBackdrop
import com.nendo.argosy.ui.theme.PixelLook
import com.nendo.argosy.ui.theme.motionDuration
import com.nendo.argosy.ui.theme.reducedMotion
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

private const val BLOCK_STEPS = 8
private const val BLOCK_GROWTH = 3
private const val ART_MS = 360
private const val SETTLES_AFTER_MS = 220L

/**
 * The art of [gameId] over the whole page, following the cursor once it rests. Each new picture
 * comes in as blocks that get smaller.
 */
@Composable
fun RetroGameArt(gameId: Long?) {
    var settled by remember { mutableStateOf(gameId) }
    LaunchedEffect(gameId) {
        delay(SETTLES_AFTER_MS)
        settled = gameId
    }
    val path = settled?.let { rememberResolvedArt(it) }?.backdropPath
    val changeMs = motionDuration(ART_MS)
    AnimatedContent(
        targetState = path,
        modifier = Modifier.fillMaxSize(),
        transitionSpec = {
            val leaving = if (targetState == null) fadeOut(tween(changeMs)) else ExitTransition.KeepUntilTransitionsFinished
            fadeIn(tween(changeMs)) togetherWith leaving
        },
        label = "retro-game-art"
    ) { shown ->
        val blocks by transition.animateFloat({ tween(changeMs, easing = LinearEasing) }, label = "retro-art-blocks") {
            if (it == EnterExitState.PreEnter) 1f else 0f
        }
        if (shown != null) LaunchArtBackdrop(shown, Modifier.inBlocks(blocks))
    }
}

/**
 * The launch screen's picture of [gameId], coming in as blocks behind a page that is [leave] of the
 * way out. A page that already has the game's art behind it keeps that.
 */
@Composable
fun RetroLaunchScene(gameId: Long?, leave: () -> Float) {
    val leaving by remember(leave) { derivedStateOf { leave() > 0f } }
    if (!leaving || gameId == null || PixelLook.config.backdrop == RetroBackdropKind.GAME_ART) return
    LaunchArtBackdrop(
        rememberResolvedArt(gameId)?.backdropPath,
        Modifier.graphicsLayer { alpha = (leave() * 2).coerceAtMost(1f) }.inBlocks(1 - leave())
    )
}

/**
 * Draws this in blocks, the largest at 1 and none at 0. Android 12 and older, and reduced motion,
 * leave it whole.
 */
@Composable
fun Modifier.inBlocks(amount: Float): Modifier {
    val step = (amount * BLOCK_STEPS).roundToInt()
    if (step == 0 || reducedMotion() || Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return this
    return drawnInBlocks(step)
}

@RequiresApi(Build.VERSION_CODES.TIRAMISU)
@Composable
private fun Modifier.drawnInBlocks(step: Int): Modifier {
    val shader = remember { RuntimeShader(BLOCKS) }
    return graphicsLayer {
        val pixel = pixelStep(size.width.roundToInt(), size.height.roundToInt())
        shader.setFloatUniform("block", (pixel * (1 + step * BLOCK_GROWTH)).toFloat())
        renderEffect = RenderEffect.createRuntimeShaderEffect(shader, "content").asComposeRenderEffect()
    }
}

private const val BLOCKS = """
uniform shader content;
uniform float block;
half4 main(float2 at) {
    return content.eval((floor(at / block) + 0.5) * block);
}
"""
