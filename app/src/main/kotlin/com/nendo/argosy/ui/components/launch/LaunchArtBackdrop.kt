package com.nendo.argosy.ui.components.launch

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import coil.compose.AsyncImage
import com.nendo.argosy.ui.common.rememberFileImageModel
import com.nendo.argosy.ui.theme.LocalLauncherTheme
import com.nendo.argosy.ui.theme.generated.ComponentDefaults

/**
 * The backdrop a launch carries past the launcher: [artPath], the art the launch grew from its
 * offering surface, filling the screen under the hero scrim, or the plain theme backdrop when the
 * launch grew no art.
 */
@Composable
fun LaunchArtBackdrop(artPath: String?, modifier: Modifier = Modifier) {
    val background = MaterialTheme.colorScheme.background
    Box(modifier = modifier.fillMaxSize().background(background)) {
        val art = rememberFileImageModel(artPath)
        if (art != null) {
            AsyncImage(
                model = art,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
            val scrimAlpha = if (LocalLauncherTheme.current.isDarkTheme) {
                ComponentDefaults.LaunchOverlay.heroScrimAlphaDark
            } else {
                ComponentDefaults.LaunchOverlay.heroScrimAlphaLight
            }
            Box(Modifier.fillMaxSize().background(background.copy(alpha = scrimAlpha)))
        }
    }
}
