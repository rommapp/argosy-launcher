package com.nendo.argosy.ui.screensaver

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.nendo.argosy.data.cache.BitmapHeroPixelSource
import com.nendo.argosy.ui.common.rememberFileImageModel
import com.nendo.argosy.ui.theme.LocalArgosyTheme
import com.nendo.argosy.ui.theme.LocalBoxArtStyle
import com.nendo.argosy.ui.theme.PixelLook
import com.nendo.argosy.ui.theme.generated.ComponentDefaults
import com.nendo.argosy.ui.theme.loopingFloat
import com.nendo.argosy.ui.theme.reducedMotion
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

private val Tokens = ComponentDefaults.Screensaver
private const val READ_SIDE = 128

/**
 * The whole screensaver for [scene], in the look the app is in. [onShown] gets each game as it appears.
 */
@Composable
fun ScreensaverPicture(scene: ScreensaverScene, modifier: Modifier = Modifier, onShown: (gameId: Long) -> Unit = {}) {
    if (PixelLook.isOn) {
        ClassicScreensaver(scene.slide, onShown, modifier)
        return
    }
    BoxWithConstraints(modifier.fillMaxSize().clipToBounds().background(Color.Black)) {
        val placed = rememberPlacedSlide(scene.slide, maxWidth / maxHeight, onShown)
        if (scene.covers.isNotEmpty()) {
            CoverWall(scene.covers, columns = (maxWidth.value / Tokens.wallColumnWidthDp).toInt().coerceAtLeast(2))
            Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = Tokens.wallShadeAlpha)))
        } else {
            Crossfade(
                targetState = placed?.slide?.art,
                animationSpec = tween(Tokens.pictureFadeMs, easing = LinearEasing),
                label = "screensaver-art"
            ) { art -> if (art != null) DriftingArt(art, constraints.maxWidth) }
        }
        if (placed != null) ScreensaverGroup(placed, scene.settings.showsTitle, scene.settings.showsClock)
    }
}

@Composable
private fun rememberPlacedSlide(slide: ScreensaverSlide, aspect: Float, onShown: (gameId: Long) -> Unit): PlacedSlide? {
    var placed by remember { mutableStateOf<PlacedSlide?>(null) }
    LaunchedEffect(slide, aspect) {
        val last = placed?.corner
        val corner = slide.art?.let { calmCornerOf(it, aspect, last) }
            ?: if (last == ScreenCorner.BOTTOM_LEFT) ScreenCorner.BOTTOM_RIGHT else ScreenCorner.BOTTOM_LEFT
        placed = PlacedSlide(slide, corner)
        onShown(slide.game.id)
    }
    return placed
}

private suspend fun calmCornerOf(path: String, aspect: Float, last: ScreenCorner?): ScreenCorner? = withContext(Dispatchers.IO) {
    BitmapHeroPixelSource.pixels(File(path), READ_SIDE)
        ?.let { calmestCorner(cornerBusyness(it.pixels, it.width, it.height, aspect), last) }
}

@Composable
private fun DriftingArt(path: String, widthPx: Int) {
    val context = LocalContext.current
    val model = rememberFileImageModel(path) ?: return
    val request = remember(context, model, widthPx) { ImageRequest.Builder(context).data(model).size(widthPx, widthPx).build() }
    val still = reducedMotion()
    val drift by rememberInfiniteTransition(label = "screensaver-drift").loopingFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(Tokens.driftMs, easing = LinearEasing), RepeatMode.Reverse),
        label = "screensaver-drift"
    )
    AsyncImage(
        model = request,
        contentDescription = null,
        contentScale = ContentScale.Crop,
        modifier = Modifier.fillMaxSize().graphicsLayer {
            val share = if (still) 0.5f else drift
            val scale = Tokens.driftScaleFrom + (Tokens.driftScaleTo - Tokens.driftScaleFrom) * share
            scaleX = scale
            scaleY = scale
            translationX = size.width * Tokens.driftTravelRatio * (share - 0.5f)
            translationY = size.height * Tokens.driftTravelRatio * (share - 0.5f)
        }
    )
}

@Composable
private fun CoverWall(covers: List<String>, columns: Int) {
    val still = reducedMotion()
    val progress by rememberInfiniteTransition(label = "screensaver-wall").loopingFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(Tokens.wallLoopMs, easing = LinearEasing)),
        label = "screensaver-wall"
    )
    val perColumn = (covers.size / columns).coerceAtLeast(1)
    Row(
        modifier = Modifier.fillMaxSize().graphicsLayer {
            rotationZ = Tokens.wallTiltDegrees.toFloat()
            scaleX = Tokens.wallScale
            scaleY = Tokens.wallScale
        },
        horizontalArrangement = Arrangement.spacedBy(Tokens.wallGapDp.dp)
    ) {
        repeat(columns) { column ->
            val own = List(perColumn) { covers[(column + it * columns) % covers.size] }
            Box(Modifier.weight(1f)) {
                Column(
                    modifier = Modifier
                        .wrapContentHeight(Alignment.Top, unbounded = true)
                        .graphicsLayer {
                            val share = if (still) 0f else progress
                            translationY = -size.height / 2 * if (column % 2 == 0) share else 1f - share
                        },
                    verticalArrangement = Arrangement.spacedBy(Tokens.wallGapDp.dp)
                ) {
                    val rounds = WALL_ROUNDS + (WALL_MIN_COVERS / own.size) * 2
                    repeat(rounds) { own.forEach { WallCover(it) } }
                }
            }
        }
    }
}

private const val WALL_ROUNDS = 2
private const val WALL_MIN_COVERS = 6

@Composable
private fun WallCover(path: String) {
    AsyncImage(
        model = rememberFileImageModel(path),
        contentDescription = null,
        contentScale = ContentScale.Crop,
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(Tokens.wallCoverAspect)
            .clip(RoundedCornerShape(LocalBoxArtStyle.current.cornerRadiusDp))
            .background(LocalArgosyTheme.current.surfaceRaised)
    )
}
