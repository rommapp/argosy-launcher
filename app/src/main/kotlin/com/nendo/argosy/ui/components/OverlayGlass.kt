package com.nendo.argosy.ui.components

import android.os.Build
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalContext
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.currentCompositionLocalContext
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.PopupProperties
import com.nendo.argosy.ui.theme.CanvasPopup
import com.nendo.argosy.ui.theme.PixelLook
import com.nendo.argosy.ui.theme.generated.ComponentDefaults
import com.nendo.argosy.ui.theme.gripReserveBottomInset

/**
 * How far each open overlay has faded its dim in, from 0 to 1, each under its own key.
 * [strongest] drives the slight blur of the screen beside the panels.
 */
@Stable
class OverlayDimLevels {
    private val levels = mutableStateMapOf<Any, Float>()

    val strongest: Float
        get() = levels.values.maxOrNull() ?: 0f

    fun publish(key: Any, level: Float) {
        if (level > 0f) levels[key] = level.coerceAtMost(1f) else levels.remove(key)
    }

    fun withdraw(key: Any) {
        levels.remove(key)
    }
}

/**
 * The screen behind a host's overlays: a heavily blurred, saturated sample of the whole host
 * content that overlay panels draw under their fill, and the dim levels of the open overlays.
 */
@Stable
class OverlayGlass internal constructor(internal val backdrop: FrostedBackdrop) {
    val dimLevels = OverlayDimLevels()

    private var samplers by mutableIntStateOf(0)

    internal val isSampled: Boolean
        get() = samplers > 0

    internal fun addSampler() {
        samplers++
        refreshSample()
    }

    internal fun removeSampler() {
        samplers--
    }

    internal fun refreshSample() {
        backdrop.refresh++
    }
}

@Composable
internal fun SamplesOverlayGlass(glass: OverlayGlass) {
    DisposableEffect(glass) {
        glass.addSampler()
        onDispose { glass.removeSampler() }
    }
}

/**
 * The glass overlay panels sample. Null where a panel must not sample: inside the recorded
 * content itself, and in an overlay window over a running game.
 */
val LocalOverlayGlass = staticCompositionLocalOf<OverlayGlass?> { null }

/**
 * The glass of the enclosing [OverlayGlassHost], for a Popup or Dialog window opened from inside
 * its content. That window is not part of the recording and samples it as [LocalOverlayGlass].
 */
val LocalHostOverlayGlass = staticCompositionLocalOf<OverlayGlass?> { null }

@Stable
class OverlayPortal internal constructor() {
    internal val entries = mutableStateListOf<OverlayPortalEntry<*>>()
}

internal class OverlayPortalEntry<T>(
    args: T,
    locals: CompositionLocalContext,
    content: @Composable (T) -> Unit
) {
    var args: T by mutableStateOf(args)
    var locals: CompositionLocalContext by mutableStateOf(locals)
    var content: @Composable (T) -> Unit by mutableStateOf(content)

    @Composable
    fun Draw(glass: OverlayGlass?) {
        val shown = args
        val draw = content
        CompositionLocalProvider(locals) {
            CompositionLocalProvider(LocalOverlayGlass provides glass) { draw(shown) }
        }
    }
}

val LocalOverlayPortal = staticCompositionLocalOf<OverlayPortal?> { null }

/**
 * The layer over a whole window that [InFullWindowLayer] draws in. A window root provides it and
 * draws it with [FullWindowLayer] as the last thing in its full-size box.
 */
val LocalFullWindowLayer = staticCompositionLocalOf<OverlayPortal?> { null }

@Composable
fun rememberFullWindowLayer(): OverlayPortal = remember { OverlayPortal() }

@Composable
fun FullWindowLayer(layer: OverlayPortal) {
    OverlayPortalLayer(layer, LocalOverlayGlass.current)
}

/**
 * Draws [content] over the whole window from anywhere inside it, a list row included. With a
 * [LocalFullWindowLayer] it draws there, edge to edge and zero padding. Without one it opens a
 * Popup window, which Android sizes inside the system bar areas even while the bars are hidden,
 * and [content] gets the grip reserve as its bottom padding.
 */
@Composable
fun InFullWindowLayer(content: @Composable (PaddingValues) -> Unit) {
    val layer = LocalFullWindowLayer.current
    if (layer == null) {
        CanvasPopup(properties = PopupProperties(focusable = false)) {
            content(PaddingValues(bottom = gripReserveBottomInset()))
        }
        return
    }
    CompositionLocalProvider(LocalOverlayPortal provides layer) {
        InOverlayPortal(content) { drawn ->
            CompositionLocalProvider(LocalOverlayPortal provides null) { drawn(PaddingValues()) }
        }
    }
}

@Composable
fun rememberOverlayGlass(): OverlayGlass {
    val backdrop = rememberFrostedBackdrop(saturation = ComponentDefaults.Overlay.panelSaturation)
    return remember(backdrop) { OverlayGlass(backdrop) }
}

/**
 * Hosts [content] as the screen behind overlays. It records [content] into [glass], blurs it
 * slightly while an overlay dims it, and draws every overlay opened inside [content] above it.
 * Overlays composed outside this host sample [glass] through [LocalOverlayGlass].
 */
@Composable
fun OverlayGlassHost(
    glass: OverlayGlass,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    val portal = remember { OverlayPortal() }
    KeepsSampleFresh(glass)
    Box(modifier = modifier) {
        CompositionLocalProvider(
            LocalOverlayPortal provides portal,
            LocalOverlayGlass provides null,
            LocalHostOverlayGlass provides glass
        ) {
            Box(modifier = Modifier.fillMaxSize().overlayGlassSource(glass)) { content() }
        }
        OverlayPortalLayer(portal, glass)
    }
}

@Composable
private fun KeepsSampleFresh(glass: OverlayGlass) {
    val sampled = glass.isSampled
    LaunchedEffect(glass, sampled) {
        if (!sampled) return@LaunchedEffect
        val interval = glassFrameIntervalMs(ComponentDefaults.SurfaceMaterial.glassMaxBlurHz)
        var refreshedAt = withFrameMillis { it }
        while (true) {
            val now = withFrameMillis { it }
            if (admitsGlassFrame(refreshedAt, now, interval)) {
                refreshedAt = now
                glass.refreshSample()
            }
        }
    }
}

@Composable
private fun OverlayPortalLayer(portal: OverlayPortal, glass: OverlayGlass?) {
    portal.entries.forEach { entry ->
        key(entry) { entry.Draw(glass) }
    }
}

@Composable
fun <T> InOverlayPortal(args: T, content: @Composable (T) -> Unit) {
    val portal = LocalOverlayPortal.current
    if (portal == null) {
        content(args)
        return
    }
    val locals = currentCompositionLocalContext
    val entry = remember(portal) { OverlayPortalEntry(args, locals, content) }
    entry.args = args
    entry.locals = locals
    entry.content = content
    DisposableEffect(portal, entry) {
        portal.entries.add(entry)
        onDispose { portal.entries.remove(entry) }
    }
}

/**
 * Publishes [level], the faded-in share of an overlay's dim, to the glass this overlay sits over.
 */
@Composable
fun PublishOverlayDim(level: Float) {
    val levels = LocalOverlayGlass.current?.dimLevels ?: return
    val key = remember { Any() }
    SideEffect { levels.publish(key, level) }
    DisposableEffect(levels) { onDispose { levels.withdraw(key) } }
}

@Composable
private fun Modifier.overlayGlassSource(glass: OverlayGlass): Modifier {
    if (Build.VERSION.SDK_INT < ComponentDefaults.SurfaceMaterial.glassMinSdk || PixelLook.isOn) return this
    return graphicsLayer {
        val radius = ComponentDefaults.Overlay.dimBlurDp.dp.toPx() * glass.dimLevels.strongest
        renderEffect = if (radius > 0f) BlurEffect(radius, radius, TileMode.Clamp) else null
    }.frostedBackdropSource(glass.backdrop)
}

internal fun overlayCanBlur(sdkInt: Int, hasScreenSample: Boolean): Boolean =
    hasScreenSample && sdkInt >= ComponentDefaults.SurfaceMaterial.glassMinSdk
