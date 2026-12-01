package com.nendo.argosy.ui.screens.home

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.nendo.argosy.data.preferences.VideoWallpaperFrame
import com.nendo.argosy.ui.common.rememberFileImageModel
import com.nendo.argosy.ui.theme.Dimens
import com.nendo.argosy.ui.theme.generated.ComponentDefaults

internal fun framedVideoSize(width: Dp, height: Dp): DpSize {
    val tokens = ComponentDefaults.HomeVideoFrame
    val frameWidth = minOf(width * tokens.widthRatio, height * tokens.heightRatio * tokens.aspectRatio)
    return DpSize(frameWidth, frameWidth / tokens.aspectRatio)
}

@Composable
internal fun HomeFramedVideo(
    game: HomeGameUi?,
    frame: VideoWallpaperFrame,
    modifier: Modifier = Modifier,
    video: @Composable () -> Unit
) {
    val tokens = ComponentDefaults.HomeVideoFrame
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    BoxWithConstraints(modifier) {
        game?.let { FramedArt(it) }
        val shape = RoundedCornerShape(tokens.cornerDp.dp)
        Box(
            Modifier
                .align(Alignment.TopEnd)
                .padding(top = Dimens.spacingXxl, end = Dimens.spacingXxl)
                .size(framedVideoSize(maxWidth, maxHeight))
                .then(if (frame == VideoWallpaperFrame.TILTED) Modifier.tilted(rtl) else Modifier)
                .shadow(tokens.shadowDp.dp, shape)
                .border(tokens.outlineDp.dp, Color.White.copy(alpha = tokens.outlineAlpha), shape)
        ) {
            video()
        }
    }
}

private fun Modifier.tilted(rtl: Boolean): Modifier = graphicsLayer {
    val degrees = ComponentDefaults.HomeVideoFrame.tiltDegrees.toFloat()
    rotationY = if (rtl) degrees else -degrees
    cameraDistance = ComponentDefaults.HomeVideoFrame.tiltCameraDistance * density
}

@Composable
private fun FramedArt(game: HomeGameUi) {
    val tokens = ComponentDefaults.HomeVideoFrame
    val art = rememberHomeBackgroundArt(game) ?: return
    AsyncImage(
        model = rememberFileImageModel(art.path),
        contentDescription = null,
        contentScale = ContentScale.Crop,
        modifier = Modifier
            .fillMaxSize()
            .graphicsLayer {
                scaleX = tokens.artScale
                scaleY = tokens.artScale
            }
            .blur(tokens.artBlurDp.dp)
    )
    Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = tokens.artDimAlpha)))
}
