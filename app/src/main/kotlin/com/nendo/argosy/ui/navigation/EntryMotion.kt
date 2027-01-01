package com.nendo.argosy.ui.navigation

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import com.nendo.argosy.ui.theme.Motion
import com.nendo.argosy.ui.theme.PixelLook

private const val FADE_OUT_SPEED = 2f

/**
 * Brings content in each time [key] changes. It slides in from the end edge when [depth] grows past
 * the depth it was last shown at, and from the start edge when it shrinks. At the same depth, and at
 * every depth in the 16-bit look, it fades in over the last picture of what was there.
 */
@Composable
fun Modifier.depthEntryMotion(key: Any, depth: Int, reduced: Boolean): Modifier {
    val tracker = remember { DepthTracker(key, depth) }
    val motion = remember(key) { entryMotion(tracker, key, depth, reduced, PixelLook.isOn) }
    val progress = remember(key) { Animatable(if (motion == EntryMotion.None) 1f else 0f) }
    val pictures = PagePictures(rememberGraphicsLayer(), rememberGraphicsLayer())
    val isFirst = remember { PictureTurn() }.turnFor(key)
    SideEffect {
        tracker.key = key
        tracker.depth = depth
    }
    LaunchedEffect(progress) {
        val spec = if (motion == EntryMotion.Fade) {
            tween<Float>(Motion.durationContent)
        } else {
            tween(Motion.durationPage, easing = Motion.argosyEase)
        }
        progress.animateTo(1f, spec)
    }
    val edge = if (LocalLayoutDirection.current == LayoutDirection.Rtl) -1f else 1f
    return graphicsLayer {
        translationX = motion.direction * edge * size.width * (1f - progress.value) / DEPTH_OFFSET_DIVISOR
    }.drawWithContent {
        val page = pictures.of(isFirst)
        val last = pictures.of(!isFirst)
        val shown = progress.value
        val fades = motion == EntryMotion.Fade && shown < 1f
        page.record { this@drawWithContent.drawContent() }
        page.alpha = if (fades) shown else 1f
        last.alpha = (1f - shown * FADE_OUT_SPEED).coerceAtLeast(0f)
        if (fades && last.alpha > 0f && last.size == page.size) drawLayer(last)
        drawLayer(page)
    }
}

private class PagePictures(private val first: GraphicsLayer, private val second: GraphicsLayer) {
    fun of(isFirst: Boolean): GraphicsLayer = if (isFirst) first else second
}

private class PictureTurn {
    private var key: Any? = null
    private var isFirst = false

    fun turnFor(next: Any): Boolean {
        if (next != key) {
            key = next
            isFirst = !isFirst
        }
        return isFirst
    }
}

internal class DepthTracker(var key: Any, var depth: Int)

internal enum class EntryMotion(val direction: Int) { None(0), Fade(0), FromEnd(1), FromStart(-1) }

internal fun entryMotion(
    last: DepthTracker,
    key: Any,
    depth: Int,
    reduced: Boolean,
    pixelLook: Boolean
): EntryMotion = when {
    reduced || key == last.key -> EntryMotion.None
    pixelLook || depth == last.depth -> EntryMotion.Fade
    depth > last.depth -> EntryMotion.FromEnd
    else -> EntryMotion.FromStart
}
