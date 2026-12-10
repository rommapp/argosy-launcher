package com.nendo.argosy.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.Dp
import coil.compose.AsyncImage
import com.nendo.argosy.ui.common.DownloadShownState
import com.nendo.argosy.ui.common.fillMoves
import com.nendo.argosy.ui.common.fillsCover
import com.nendo.argosy.ui.theme.generated.ComponentDefaults
import com.nendo.argosy.ui.theme.generated.MotionTokens
import com.nendo.argosy.ui.theme.loopingFloat
import com.nendo.argosy.ui.theme.motionSpec
import kotlin.math.sin

private const val TWO_PI = (2.0 * Math.PI).toFloat()

/**
 * A cover in a download's shown [state] under its [DownloadStateBadge]. A state with a part-finished
 * copy draws the water fill at [progress], flat when stalled or paused; a download that needs
 * attention keeps the cover in full colour.
 */
@Composable
fun DownloadProgressCover(
    imageData: Any,
    state: DownloadShownState,
    progress: Float,
    badgeSize: Dp,
    modifier: Modifier = Modifier
) {
    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        val cover: @Composable () -> Unit = {
            AsyncImage(
                model = imageData,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        }
        if (state.fillsCover) {
            DownloadWaterFill(
                progress = progress,
                paused = !state.fillMoves,
                waveAmplitudePx = { ComponentDefaults.DownloadCover.waveAmplitudeDp.toFloat() },
                modifier = Modifier.fillMaxSize()
            ) {
                cover()
            }
        } else {
            cover()
        }
        DownloadStateBadge(state = state, progress = progress, badgeSize = badgeSize)
    }
}

/**
 * [content] drawn as a download fill: full colour below a rising waterline at [progress], greyscale
 * above it. [waveAmplitudePx] receives the drawn height and returns the wave's amplitude in pixels;
 * [paused] flattens the surface.
 */
@Composable
fun DownloadWaterFill(
    progress: Float,
    paused: Boolean,
    waveAmplitudePx: (heightPx: Float) -> Float,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit
) {
    val animatedProgress by animateFloatAsState(
        targetValue = progress,
        animationSpec = motionSpec(tween(durationMillis = MotionTokens.Tween.waterLevelMs, easing = LinearEasing)),
        label = "water_level"
    )
    val transition = rememberInfiniteTransition(label = "water")

    val phase1 by transition.loopingFloat(
        initialValue = 0f,
        targetValue = TWO_PI,
        animationSpec = infiniteRepeatable(
            animation = tween(MotionTokens.Tween.wavePhaseAMs, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "phase1"
    )
    val phase2 by transition.loopingFloat(
        initialValue = TWO_PI,
        targetValue = 0f,
        animationSpec = infiniteRepeatable(
            animation = tween(MotionTokens.Tween.wavePhaseBMs, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "phase2"
    )
    val ampScale1 by transition.loopingFloat(
        initialValue = 0.4f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(MotionTokens.Tween.waveSwellAMs, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "amp1"
    )
    val ampScale2 by transition.loopingFloat(
        initialValue = 0.8f,
        targetValue = 0.2f,
        animationSpec = infiniteRepeatable(
            animation = tween(MotionTokens.Tween.waveSwellBMs, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "amp2"
    )

    val grayscale = remember {
        Paint().apply { colorFilter = ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(0f) }) }
    }
    val freq1 = 1.5f * TWO_PI
    val freq2 = 2.3f * TWO_PI

    fun wavePath(
        width: Float,
        height: Float,
        waterY: Float,
        startY: Float,
        endY: Float
    ): Path {
        val baseAmp = if (paused) 0f else waveAmplitudePx(height)
        val amp1 = baseAmp * ampScale1
        val amp2 = baseAmp * 0.4f * ampScale2
        return Path().apply {
            moveTo(0f, startY)
            lineTo(0f, waterY)
            val steps = (width / 2f).toInt().coerceAtLeast(1)
            for (i in 0..steps) {
                val x = width * i / steps
                val t = x / width
                val y = waterY +
                    amp1 * sin(phase1 + t * freq1) +
                    amp2 * sin(phase2 + t * freq2)
                lineTo(x, y)
            }
            lineTo(width, endY)
            close()
        }
    }

    Box(
        modifier = modifier.drawWithContent {
            val waterY = size.height * (1f - animatedProgress)
            clipPath(wavePath(size.width, size.height, waterY, size.height, size.height)) {
                this@drawWithContent.drawContent()
            }
            clipPath(wavePath(size.width, size.height, waterY, 0f, 0f)) {
                drawIntoCanvas { it.saveLayer(Rect(Offset.Zero, size), grayscale) }
                this@drawWithContent.drawContent()
                drawIntoCanvas { it.restore() }
            }
        },
        content = content
    )
}
