package com.nendo.argosy.ui.common

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.nendo.argosy.data.preferences.NoticeCorner
import com.nendo.argosy.ui.theme.Dimens

private data class ChromeClaim(val corners: Set<NoticeCorner>, val boundsInWindow: Rect)

/**
 * The fixed chrome a launcher surface draws at its top corners, measured where it lays out.
 * Chrome claims corners through [reservesOverlayChrome]; [OverlayCornerLayer] reads the claims.
 */
@Stable
class LauncherChrome {
    private val claims = mutableStateMapOf<Any, ChromeClaim>()

    internal fun claim(owner: Any, corners: Set<NoticeCorner>, boundsInWindow: Rect) {
        val next = ChromeClaim(corners, boundsInWindow)
        if (claims[owner] != next) claims[owner] = next
    }

    internal fun release(owner: Any) {
        claims.remove(owner)
    }

    internal fun bottomInWindowPx(corner: NoticeCorner): Float? =
        claims.values.filter { corner in it.corners }.maxOfOrNull { it.boundsInWindow.bottom }

    internal fun leftInWindowPx(corner: NoticeCorner, topInWindowPx: Float, bottomInWindowPx: Float): Float? =
        claims.values
            .filter { corner in it.corners }
            .map { it.boundsInWindow }
            .filter { it.top < bottomInWindowPx && it.bottom > topInWindowPx }
            .minOfOrNull { it.left }
}

val LocalLauncherChrome = staticCompositionLocalOf<LauncherChrome?> { null }

/**
 * Marks this element as fixed chrome holding [corners] while it stays in composition: overlays
 * placed in those corners by an [OverlayCornerLayer] under the same [LocalLauncherChrome] sit
 * below it.
 */
@Composable
fun Modifier.reservesOverlayChrome(corners: Set<NoticeCorner>): Modifier {
    val chrome = LocalLauncherChrome.current
    val owner = remember { Any() }
    DisposableEffect(chrome, owner, corners) {
        onDispose { chrome?.release(owner) }
    }
    if (chrome == null || corners.isEmpty()) return this
    return onGloballyPositioned { coordinates ->
        chrome.claim(owner, corners, coordinates.boundsInWindow())
    }
}

/**
 * A full-size layer that places [requests] with [placeOverlays]: top corners clear the chrome
 * claimed under [LocalLauncherChrome] plus a gap, bottom corners clear [bottomReserve].
 */
@Composable
fun OverlayCornerLayer(
    requests: List<OverlayRequest>,
    modifier: Modifier = Modifier,
    bottomReserve: Dp = 0.dp,
    content: @Composable BoxScope.(placements: Map<OverlayKind, OverlayPlacement>) -> Unit
) {
    val chrome = LocalLauncherChrome.current
    val density = LocalDensity.current
    val gap = Dimens.spacingSm
    var hostTopPx by remember { mutableFloatStateOf(0f) }
    fun topClearanceDp(corner: NoticeCorner): Float {
        val chromeBottom = chrome?.bottomInWindowPx(corner) ?: return 0f
        val below = chromeBottom - hostTopPx
        return if (below <= 0f) 0f else with(density) { below.toDp() + gap }.value
    }
    val reserve = ChromeReserve(
        topStartDp = topClearanceDp(NoticeCorner.TOP_START),
        topEndDp = topClearanceDp(NoticeCorner.TOP_END),
        bottomDp = bottomReserve.value
    )
    val placements = remember(requests, reserve) { placeOverlays(requests, reserve) }
    Box(
        modifier = modifier
            .fillMaxSize()
            .onGloballyPositioned { coordinates -> hostTopPx = coordinates.boundsInWindow().top }
    ) {
        content(placements)
    }
}

val NoticeCorner.overlayAlignment: Alignment
    get() = when (this) {
        NoticeCorner.TOP_START -> Alignment.TopStart
        NoticeCorner.TOP_END -> Alignment.TopEnd
        NoticeCorner.BOTTOM_START -> Alignment.BottomStart
        NoticeCorner.BOTTOM_END -> Alignment.BottomEnd
    }

/**
 * Padding that holds an overlay [OverlayPlacement.clearanceDp] off its corner's edge.
 */
fun OverlayPlacement.edgeClearance(): PaddingValues =
    if (corner.isTop) PaddingValues(top = clearanceDp.dp) else PaddingValues(bottom = clearanceDp.dp)
