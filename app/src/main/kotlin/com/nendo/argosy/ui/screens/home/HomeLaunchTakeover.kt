package com.nendo.argosy.ui.screens.home

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import com.nendo.argosy.ui.components.LaunchProgressEntryPoint
import com.nendo.argosy.ui.components.launch.LaunchHeroOrigin
import com.nendo.argosy.ui.components.launch.LaunchHeroOrigins
import com.nendo.argosy.ui.components.launch.LaunchHeroTakeover
import com.nendo.argosy.ui.theme.Motion
import com.nendo.argosy.ui.theme.motionSpec
import dagger.hilt.android.EntryPointAccessors
import kotlinx.coroutines.flow.collectLatest

@Composable
internal fun OfferHomeLaunchHero(enabled: Boolean, item: HomeRowItem?, bounds: Rect?, fromColumn: Boolean) {
    val context = LocalContext.current
    val origins = rememberLaunchHeroOrigins()
    val displayId = ContextCompat.getDisplayOrDefault(context).displayId
    val game = (item as? HomeRowItem.Game)?.game?.takeIf { enabled }
    val art = game?.let { if (fromColumn) rememberHomeColumnArt(it) else rememberHomeBackgroundArt(it) }
    val offer = if (game != null && art != null && bounds != null) {
        LaunchHeroOrigin(game.id, displayId, bounds, art.path, art.isScreenshot)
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
internal fun homeLaunchTakeover(enabled: Boolean): LaunchHeroTakeover? {
    val context = LocalContext.current
    val origins = rememberLaunchHeroOrigins()
    val displayId = ContextCompat.getDisplayOrDefault(context).displayId
    val takeover by origins.takeover.collectAsState()
    return takeover?.takeIf { enabled && it.origin.displayId == displayId }
}

internal data class HomeTakeoverMove(val target: Float, val snaps: Boolean)

internal fun homeTakeoverMove(
    videoExpanded: Boolean,
    launch: LaunchHeroTakeover?,
    previousLaunch: LaunchHeroTakeover?
): HomeTakeoverMove {
    val expanded = videoExpanded || launch != null
    return HomeTakeoverMove(
        target = if (expanded) 1f else 0f,
        snaps = !expanded && previousLaunch?.handedOff == true
    )
}

internal fun homeTakeoverBox(fraction: Float): Float = Motion.argosyEase.transform(fraction)

internal fun homeTakeoverPush(fraction: Float): Float = Motion.emphasizedDecelerate.transform(fraction)

@Stable
internal class HomeTakeoverProgress(private val linear: State<Float>) {
    val fraction: Float get() = linear.value
    val box: Float get() = homeTakeoverBox(linear.value)
    val push: Float get() = homeTakeoverPush(linear.value)
}

@Composable
internal fun rememberHomeTakeoverProgress(videoExpanded: Boolean, launch: LaunchHeroTakeover?): HomeTakeoverProgress {
    val progress = remember { Animatable(0f) }
    val spec by rememberUpdatedState(motionSpec(tween<Float>(Motion.durationMedium, easing = LinearEasing)))
    val currentVideoExpanded by rememberUpdatedState(videoExpanded)
    val currentLaunch by rememberUpdatedState(launch)
    LaunchedEffect(progress) {
        var previousLaunch: LaunchHeroTakeover? = null
        snapshotFlow { currentVideoExpanded to currentLaunch }.collectLatest { (video, launchNow) ->
            val move = homeTakeoverMove(video, launchNow, previousLaunch)
            previousLaunch = launchNow
            if (move.snaps) progress.snapTo(move.target) else progress.animateTo(move.target, spec)
        }
    }
    val linear = progress.asState()
    return remember(linear) { HomeTakeoverProgress(linear) }
}

@Composable
private fun rememberLaunchHeroOrigins(): LaunchHeroOrigins {
    val context = LocalContext.current
    return remember(context) {
        EntryPointAccessors.fromApplication(context.applicationContext, LaunchProgressEntryPoint::class.java)
            .launchHeroOrigins()
    }
}
