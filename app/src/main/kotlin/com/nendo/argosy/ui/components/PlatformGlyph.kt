package com.nendo.argosy.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import coil.compose.AsyncImage

@Composable
fun PlatformGlyph(platformSlug: String, size: Dp) {
    val context = LocalContext.current
    val glyph = remember(platformSlug) { PlatformIconAssets.resolveAssetUri(context, platformSlug) }
    Box(modifier = Modifier.size(size), contentAlignment = Alignment.Center) {
        if (glyph != null) {
            AsyncImage(
                model = glyph,
                contentDescription = null,
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize()
            )
        }
    }
}
