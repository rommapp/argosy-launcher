package com.nendo.argosy.ui.screens.media.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.nendo.argosy.ui.common.alwaysCrossfade
import com.nendo.argosy.ui.screens.media.FULL_PERCENT
import com.nendo.argosy.ui.screens.media.MediaBackdropSettings
import com.nendo.argosy.ui.theme.generated.ComponentDefaults

/**
 * A title's own artwork behind a media screen, unblurred, at the saturation and opacity the
 * player set for artwork backgrounds. The caller lays its scrim over it. Draws nothing without an
 * image.
 */
@Composable
fun MediaBackdrop(
    imageUrl: String,
    settings: MediaBackdropSettings,
    modifier: Modifier = Modifier
) {
    if (imageUrl.isBlank()) return
    val context = LocalContext.current
    val saturationMatrix = remember(settings.saturation) {
        ColorMatrix().apply { setToSaturation(settings.saturation.toFloat() / FULL_PERCENT) }
    }
    val crossfade = alwaysCrossfade(ComponentDefaults.MediaBackdrop.crossfadeMs)
    val request = remember(imageUrl, context, crossfade) {
        ImageRequest.Builder(context)
            .data(imageUrl)
            .transitionFactory(crossfade)
            .build()
    }
    AsyncImage(
        model = request,
        contentDescription = null,
        contentScale = ContentScale.Crop,
        colorFilter = ColorFilter.colorMatrix(saturationMatrix),
        alpha = settings.opacity.toFloat() / FULL_PERCENT,
        modifier = modifier
    )
}
