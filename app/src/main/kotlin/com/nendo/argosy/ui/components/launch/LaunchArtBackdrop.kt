package com.nendo.argosy.ui.components.launch

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.nendo.argosy.ui.common.rememberFileImageModel
import com.nendo.argosy.ui.theme.LocalArgosyTheme
import com.nendo.argosy.ui.theme.generated.ComponentDefaults

/**
 * The backdrop of a launch, over the launcher and past it: [artPath], the game's art, filling the
 * screen under the hero scrim, or the plain theme backdrop when the game has none.
 */
@Composable
fun LaunchArtBackdrop(artPath: String?, modifier: Modifier = Modifier) {
    val background = MaterialTheme.colorScheme.background
    val context = LocalContext.current
    Box(modifier = modifier.fillMaxSize().background(background)) {
        val art = rememberFileImageModel(artPath)
        if (art != null) {
            AsyncImage(
                model = remember(context, art) { ImageRequest.Builder(context).data(art).crossfade(false).build() },
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
            val scrimAlpha = if (LocalArgosyTheme.current.isDark) {
                ComponentDefaults.LaunchOverlay.heroScrimAlphaDark
            } else {
                ComponentDefaults.LaunchOverlay.heroScrimAlphaLight
            }
            Box(Modifier.fillMaxSize().background(background.copy(alpha = scrimAlpha)))
        }
    }
}
