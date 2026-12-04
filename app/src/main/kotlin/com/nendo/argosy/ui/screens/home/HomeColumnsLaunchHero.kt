package com.nendo.argosy.ui.screens.home

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import coil.transition.Transition
import com.nendo.argosy.data.model.HeroFocusSpec
import com.nendo.argosy.ui.components.LaunchProgressEntryPoint
import com.nendo.argosy.ui.components.launch.LaunchHeroBackdrop
import com.nendo.argosy.ui.components.launch.LaunchHeroOrigin
import com.nendo.argosy.ui.components.launch.LaunchHeroOrigins
import com.nendo.argosy.ui.components.launch.LaunchHeroTakeover
import com.nendo.argosy.ui.theme.LocalArgosyTheme
import dagger.hilt.android.EntryPointAccessors
import kotlin.math.roundToInt

@Composable
internal fun OfferColumnsLaunchHero(enabled: Boolean, item: HomeRowItem?, columnBounds: Rect?) {
    val context = LocalContext.current
    val origins = rememberLaunchHeroOrigins()
    val displayId = ContextCompat.getDisplayOrDefault(context).displayId
    val game = (item as? HomeRowItem.Game)?.game?.takeIf { enabled }
    val art = game?.let { rememberHomeBackgroundArt(it) }
    val offer = if (game != null && art != null && columnBounds != null) {
        LaunchHeroOrigin(game.id, displayId, columnBounds, art.path, art.isScreenshot)
    } else {
        null
    }
    LaunchedEffect(offer, displayId) {
        if (offer != null) origins.offer(offer) else origins.withdraw(displayId)
    }
    DisposableEffect(origins, displayId) {
        onDispose { origins.withdraw(displayId) }
    }
}

@Composable
internal fun columnsLaunchTakeover(enabled: Boolean): LaunchHeroTakeover? {
    val context = LocalContext.current
    val origins = rememberLaunchHeroOrigins()
    val displayId = ContextCompat.getDisplayOrDefault(context).displayId
    val takeover by origins.takeover.collectAsState()
    return takeover?.takeIf { enabled && it.origin.displayId == displayId }
}

@Composable
internal fun ColumnsLaunchTakeoverArt(
    takeover: LaunchHeroTakeover?,
    heroSpec: HeroFocusSpec?,
    progress: ColumnsTakeoverProgress
) {
    val current = takeover?.origin?.let { origin -> heroSpec?.let { ColumnsTakeoverArt(origin, it) } }
    var last by remember { mutableStateOf<ColumnsTakeoverArt?>(null) }
    SideEffect { current?.let { last = it } }
    val growing by remember(progress) { derivedStateOf { progress.fraction > 0f } }
    LaunchedEffect(growing, current) {
        if (!growing && current == null) last = null
    }
    val art = current ?: last?.takeIf { growing } ?: return
    val surface = LocalArgosyTheme.current.surfaceBase
    LaunchHeroBackdrop(bounds = art.origin.bounds, expansion = { progress.box }) {
        Box(Modifier.matchParentSize().background(surface)) {
            HomeHeroArt(
                path = art.origin.artPath,
                isScreenshot = art.origin.artIsScreenshot,
                requestSizePx = art.origin.bounds.height.roundToInt(),
                frame = HomeHeroFrame(art.heroSpec, FOCUSED_WIDTH_PROGRESS),
                transition = Transition.Factory.NONE
            )
        }
    }
}

private data class ColumnsTakeoverArt(val origin: LaunchHeroOrigin, val heroSpec: HeroFocusSpec)

private const val FOCUSED_WIDTH_PROGRESS = 1f

@Composable
private fun rememberLaunchHeroOrigins(): LaunchHeroOrigins {
    val context = LocalContext.current
    return remember(context) {
        EntryPointAccessors.fromApplication(context.applicationContext, LaunchProgressEntryPoint::class.java)
            .launchHeroOrigins()
    }
}
