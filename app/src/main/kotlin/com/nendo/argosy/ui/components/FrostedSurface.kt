package com.nendo.argosy.ui.components

import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import com.nendo.argosy.ui.theme.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.RenderEffect
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.text.TextStyle
import com.nendo.argosy.ui.retro.pixelChipGround
import com.nendo.argosy.ui.retro.pixelPanelGround
import com.nendo.argosy.ui.retro.pixelWindowGround
import com.nendo.argosy.ui.theme.Dimens
import com.nendo.argosy.ui.theme.LocalArgosyTheme
import com.nendo.argosy.ui.theme.LocalSurfaceMaterials
import com.nendo.argosy.ui.theme.Motion
import com.nendo.argosy.ui.theme.PixelLook
import com.nendo.argosy.ui.theme.SurfacePaint
import com.nendo.argosy.ui.theme.SurfaceRole
import com.nendo.argosy.ui.theme.generated.ColorTokens
import com.nendo.argosy.ui.theme.generated.ComponentDefaults
import com.nendo.argosy.ui.theme.forOverlay
import com.nendo.argosy.ui.theme.LOWEST_OVERLAY_DEPTH
import com.nendo.argosy.ui.theme.noticeBandPaint
import com.nendo.argosy.ui.theme.overlayPanelEdge
import com.nendo.argosy.ui.theme.overlayPanelPaint
import com.nendo.argosy.ui.theme.surfaceDim
import com.nendo.argosy.ui.theme.surfacePaint

@Stable
class FrostedBackdrop internal constructor(
    internal val source: GraphicsLayer,
    internal val blurred: GraphicsLayer
) {
    internal var position by mutableStateOf(Offset.Zero)
    internal var ready by mutableStateOf(false)
    internal var sampleUpscale by mutableStateOf(Offset(1f, 1f))
    internal var refresh by mutableIntStateOf(0)
    internal var recordedRefresh = 0
}

val LocalFrostedBackdrop = staticCompositionLocalOf<FrostedBackdrop?> { null }

internal class GlassStandIn(val bounds: Rect, val frame: (Int, Int) -> android.graphics.Bitmap?) {
    var cached: android.graphics.Bitmap? = null
    var cachedAt = -1

    fun frameFor(refresh: Int, width: Int, height: Int): android.graphics.Bitmap? {
        if (cachedAt != refresh) {
            cached = frame(width, height) ?: cached
            cachedAt = refresh
        }
        return cached
    }
}

internal object GlassSampleStandIns {
    val entries = androidx.compose.runtime.mutableStateMapOf<Any, GlassStandIn>()
}

/**
 * Keeps this element's live drawing out of every glass sample and puts [frame], a still copy at
 * the requested pixel size, in its place. A TextureView drawn into a blurred sample drops frames
 * on screen, so a playing video samples through a copy of its current frame.
 */
@Composable
fun Modifier.glassSampleStandIn(frame: (Int, Int) -> android.graphics.Bitmap?): Modifier {
    val key = remember { Any() }
    val currentFrame by androidx.compose.runtime.rememberUpdatedState(frame)
    DisposableEffect(key) {
        onDispose { GlassSampleStandIns.entries.remove(key) }
    }
    return onGloballyPositioned { coordinates ->
        val bounds = coordinates.boundsInRoot()
        if (GlassSampleStandIns.entries[key]?.bounds != bounds) {
            GlassSampleStandIns.entries[key] = GlassStandIn(bounds) { w, h -> currentFrame(w, h) }
        }
    }
}

/**
 * A backdrop whose sample is blurred by the overlay panel radius and saturated by [saturation],
 * which applies on Android 12 and up.
 */
@Composable
fun rememberFrostedBackdrop(saturation: Float = 1f): FrostedBackdrop {
    val source = rememberGraphicsLayer()
    val blurred = rememberGraphicsLayer()
    val radius = with(LocalDensity.current) {
        glassSampleRadius(
            ComponentDefaults.Overlay.panelBlurDp.dp.toPx(),
            ComponentDefaults.SurfaceMaterial.glassSampleDownscale
        )
    }
    blurred.renderEffect = remember(radius, saturation) {
        if (saturation != 1f && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            SaturatedBlur.effect(radius, saturation)
        } else {
            BlurEffect(radius, radius, TileMode.Clamp)
        }
    }
    return remember(source, blurred) { FrostedBackdrop(source, blurred) }
}

@RequiresApi(Build.VERSION_CODES.S)
private object SaturatedBlur {
    fun effect(radius: Float, saturation: Float): RenderEffect {
        val blur = android.graphics.RenderEffect.createBlurEffect(
            radius,
            radius,
            android.graphics.Shader.TileMode.CLAMP
        )
        val saturate = android.graphics.ColorMatrixColorFilter(
            android.graphics.ColorMatrix().apply { setSaturation(saturation) }
        )
        return android.graphics.RenderEffect.createColorFilterEffect(saturate, blur).asComposeRenderEffect()
    }
}

/**
 * Gives [content] a frosted backdrop of its own. Every navigation destination that records its
 * backdrop needs one: two destinations drawn together during a transition must not record into
 * one layer, or one screen draws the other's content as its background.
 */
@Composable
fun OwnFrostedBackdrop(content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalFrostedBackdrop provides rememberFrostedBackdrop(), content = content)
}

/**
 * Records this content as the backdrop that frosted surfaces under [LocalFrostedBackdrop] blur,
 * sampled at [ComponentDefaults.SurfaceMaterial.glassSampleDownscale] times fewer pixels per side.
 * The content must not contain a surface reading the same [backdrop]. Inert below Android 12,
 * where frosted surfaces draw their fill alone.
 */
@Composable
fun Modifier.frostedBackdropSource(backdrop: FrostedBackdrop): Modifier {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return this
    val view = LocalView.current
    DisposableEffect(backdrop) {
        onDispose { backdrop.ready = false }
    }
    var rootOrigin = Offset.Zero
    return onGloballyPositioned {
        val location = IntArray(2)
        view.getLocationOnScreen(location)
        rootOrigin = it.positionInRoot()
        backdrop.position = rootOrigin + Offset(location[0].toFloat(), location[1].toFloat())
    }
        .drawWithContent {
            backdrop.recordedRefresh = backdrop.refresh
            backdrop.source.record { this@drawWithContent.drawContent() }
            if (size.width > 0f && size.height > 0f) {
                val sample = glassSampleSize(
                    size.width,
                    size.height,
                    ComponentDefaults.SurfaceMaterial.glassSampleDownscale
                )
                val shrinkX = sample.width / size.width
                val shrinkY = sample.height / size.height
                val standIns = GlassSampleStandIns.entries.values.toList()
                val refresh = backdrop.refresh
                backdrop.blurred.record(size = sample) {
                    scale(shrinkX, shrinkY, pivot = Offset.Zero) {
                        if (standIns.isEmpty()) {
                            drawLayer(backdrop.source)
                            return@scale
                        }
                        val holes = androidx.compose.ui.graphics.Path()
                        standIns.forEach { holes.addRect(it.bounds.translate(-rootOrigin)) }
                        clipPath(holes, androidx.compose.ui.graphics.ClipOp.Difference) { drawLayer(backdrop.source) }
                        standIns.forEach { standIn ->
                            val bounds = standIn.bounds.translate(-rootOrigin)
                            val width = (bounds.width * shrinkX).toInt().coerceAtLeast(1)
                            val height = (bounds.height * shrinkY).toInt().coerceAtLeast(1)
                            val frame = standIn.frameFor(refresh, width, height) ?: return@forEach
                            drawImage(
                                image = frame.asImageBitmap(),
                                dstOffset = androidx.compose.ui.unit.IntOffset(bounds.left.toInt(), bounds.top.toInt()),
                                dstSize = androidx.compose.ui.unit.IntSize(bounds.width.toInt(), bounds.height.toInt()),
                            )
                        }
                    }
                }
                backdrop.sampleUpscale = Offset(1f / shrinkX, 1f / shrinkY)
                backdrop.ready = true
            }
            drawLayer(backdrop.source)
        }
}

@Composable
fun frostedSurfaceColor(): Color = if (LocalArgosyTheme.current.isDark) {
    ColorTokens.Domain.FrostedSurface.dark
} else {
    ColorTokens.Domain.FrostedSurface.light
}

val minimumTouchTarget: Dp
    get() = ComponentDefaults.FrostedSurface.minimumTouchTargetDp.dp

val frostedVisualChromeHeight: Dp
    get() = ComponentDefaults.FrostedSurface.chromeHeightDp.dp

@Composable
internal fun chromeTextStyle(style: TextStyle, baseline: TextStyle, fontSize: TextUnit): TextStyle {
    if (PixelLook.isOn) return style
    val scale = fontSize.value / baseline.fontSize.value
    return style.copy(fontSize = style.fontSize * scale, lineHeight = style.lineHeight * scale)
}

@Composable
fun materialBase(role: SurfaceRole): Color = when (role) {
    SurfaceRole.CANVAS, SurfaceRole.HEADER -> MaterialTheme.colorScheme.background
    SurfaceRole.PANEL, SurfaceRole.ROW -> MaterialTheme.colorScheme.surface
    SurfaceRole.FOCUS -> LocalArgosyTheme.current.accent
    SurfaceRole.CHROME -> frostedSurfaceColor()
}

@Composable
fun materialPaint(role: SurfaceRole, base: Color = materialBase(role)): SurfacePaint =
    surfacePaint(
        role = role,
        materials = LocalSurfaceMaterials.current,
        base = base,
        under = MaterialTheme.colorScheme.surface
    )

@Composable
fun materialColor(role: SurfaceRole, base: Color = materialBase(role)): Color = materialPaint(role, base).fill

@Composable
fun materialDim(solidScrim: Color): Color = surfaceDim(LocalSurfaceMaterials.current, solidScrim)

/**
 * Paints this element as a [role] surface of [shape] in the current material. [base] is the
 * element's solid look; [mask] cuts the painted area to the painter's opaque pixels. A sampled
 * backdrop is drawn under the [LocalBackdropShade] of every [Scrim] enclosing this element.
 */
@Composable
fun Modifier.surfaceMaterial(
    role: SurfaceRole,
    shape: Shape = RectangleShape,
    base: Color = materialBase(role),
    mask: Painter? = null
): Modifier = paintSurface(
    materialPaint(role, base),
    shape,
    mask,
    LocalBackdropShade.current,
    LocalFrostedBackdrop.current
)

/**
 * The combined dimming every enclosing [Scrim] lays over the screen backdrop. A glass surface
 * draws it over its blurred sample so it matches the dimmed scene around it.
 */
val LocalBackdropShade = compositionLocalOf { Color.Transparent }

/**
 * Dimming that full-screen overlays lay beneath a layer drawn above them without enclosing it,
 * such as notices over the launch overlay. Each overlay [publish]es its current dim under its own
 * key; the layer above draws [combined] as its [LocalBackdropShade].
 */
@Stable
class OverlayShade {
    private val shades = androidx.compose.runtime.mutableStateMapOf<Any, Color>()

    val combined: Color
        get() = shades.values.fold(Color.Transparent) { under, shade -> shade.compositeOver(under) }

    fun publish(key: Any, shade: Color) {
        if (shade.alpha > 0f) shades[key] = shade else shades.remove(key)
    }

    fun withdraw(key: Any) {
        shades.remove(key)
    }
}

/**
 * Publishes [shade] into [overlayShade] while this is composed.
 */
@Composable
fun PublishOverlayShade(overlayShade: OverlayShade, shade: Color) {
    val key = remember { Any() }
    androidx.compose.runtime.SideEffect { overlayShade.publish(key, shade) }
    DisposableEffect(overlayShade) { onDispose { overlayShade.withdraw(key) } }
}

/**
 * The only way to dim the screen beneath an overlay: paints [color] over everything behind it
 * and adds it to [LocalBackdropShade] for the overlay's content. [depth] is the overlay's depth
 * among the shown overlays, which the content reads as [LocalOverlayDepth]. Left out, a scrim in
 * another scrim's content shares its depth and any other joins the overlay stack while composed.
 */
@Composable
fun Scrim(
    color: Color,
    modifier: Modifier = Modifier,
    contentAlignment: Alignment = Alignment.TopStart,
    depth: Int = if (LocalWithinScrim.current) LocalOverlayDepth.current else rememberOverlayDepth(),
    content: @Composable BoxScope.() -> Unit
) {
    val shade = color.compositeOver(LocalBackdropShade.current)
    val materials = LocalSurfaceMaterials.current.forOverlay(depth)
    Box(modifier = modifier.background(color).marksGlass(false), contentAlignment = contentAlignment) {
        CompositionLocalProvider(
            LocalBackdropShade provides shade,
            LocalSurfaceMaterials provides materials,
            LocalOverlayDepth provides depth,
            LocalWithinScrim provides true
        ) { content() }
    }
}

private val LocalWithinScrim = compositionLocalOf { false }

@Composable
fun overlayPanelColor(): Color = if (LocalArgosyTheme.current.isDark) {
    ColorTokens.Domain.OverlayPanel.dark
} else {
    ColorTokens.Domain.OverlayPanel.light
}

/**
 * Paints this element as an overlay panel of [shape] with the paint of [overlayPanelPaint] for
 * [depth]. Only a [lifted] panel, a modal, is painted as stacked; a [framed] one, a modal or a
 * drawer, takes the hairline outline. [shade] is the dimming drawn
 * over the glass sample; for a panel inside an overlay it leaves out that overlay's own dim.
 */
@Composable
fun Modifier.overlayPanel(
    shape: Shape,
    depth: Int = LocalOverlayDepth.current,
    lifted: Boolean = false,
    framed: Boolean = lifted,
    shade: Color = LocalBackdropShade.current
): Modifier {
    val glass = LocalOverlayGlass.current
    val theme = LocalArgosyTheme.current
    if (PixelLook.isOn) return if (framed) pixelWindowGround() else pixelPanelGround()
    val materials = LocalSurfaceMaterials.current
    val paintDepth = if (lifted) depth else LOWEST_OVERLAY_DEPTH
    val paint = overlayPanelPaint(
        base = overlayPanelColor(),
        stackedBase = theme.surfaceRaised,
        edge = overlayPanelEdge(theme.hairlineHigh, paintDepth, framed),
        canBlur = overlayCanBlur(Build.VERSION.SDK_INT, hasScreenSample = glass != null),
        depth = paintDepth,
        chosen = materials.chosen,
        strength = materials.strength
    )
    if (glass != null && paint.samplesBackdrop) SamplesOverlayGlass(glass)
    return paintSurface(
        paint,
        shape,
        mask = null,
        shade = shade,
        backdrop = glass?.backdrop
    )
}

/**
 * Paints this element as the ground of a notice, with the paint of [noticeBandPaint].
 */
@Composable
fun Modifier.noticeBandGround(shape: Shape): Modifier = if (PixelLook.isOn) pixelWindowGround() else paintSurface(
    noticeBandPaint(overlayPanelColor(), LocalArgosyTheme.current.hairlineHigh, LocalSurfaceMaterials.current.material),
    shape,
    mask = null,
    shade = LocalBackdropShade.current,
    backdrop = LocalFrostedBackdrop.current
)

@Composable
fun Modifier.frostedSurface(
    shape: Shape = CircleShape,
    color: Color = frostedSurfaceColor(),
    mask: Painter? = null
): Modifier = surfaceMaterial(SurfaceRole.CHROME, shape, color, mask)

@Composable
private fun Modifier.paintSurface(
    paint: SurfacePaint,
    shape: Shape,
    mask: Painter?,
    shade: Color,
    backdrop: FrostedBackdrop?
): Modifier {
    if (PixelLook.isOn && mask == null) {
        val theme = LocalArgosyTheme.current
        val fill = if (paint.samplesBackdrop) theme.surfaceBase else paint.fill.copy(alpha = 1f)
        return pixelChipGround(fill, theme.hairlineHigh)
    }
    if (!paint.samplesBackdrop && mask == null) return background(paint.fill, shape).surfaceEdge(paint.edge, shape)
    return frostedFill(shape, paint, mask, shade, backdrop.takeIf { paint.samplesBackdrop })
        .surfaceEdge(paint.edge, shape)
}

private fun Modifier.surfaceEdge(edge: Color, shape: Shape): Modifier =
    if (edge.alpha > 0f) border(Dimens.borderThin, edge, shape) else this

@Composable
private fun Modifier.frostedFill(
    shape: Shape,
    paint: SurfacePaint,
    mask: Painter?,
    shade: Color,
    backdrop: FrostedBackdrop?
): Modifier {
    val view = LocalView.current
    var position by remember { mutableStateOf(Offset.Zero) }
    var onGlass by remember { mutableStateOf(false) }
    val reportGlass = remember { { value: Boolean -> onGlass = value } }
    val maskPaint = remember { Paint().apply { blendMode = BlendMode.DstIn } }
    return readsGlass(reportGlass)
        .onGloballyPositioned {
            val location = IntArray(2)
            view.getLocationOnScreen(location)
            position = it.positionInRoot() + Offset(location[0].toFloat(), location[1].toFloat())
        }
        .clip(shape)
        .then(if (mask != null) Modifier.graphicsLayer {
            compositingStrategy = CompositingStrategy.Offscreen
        } else Modifier)
        .drawWithContent {
            val sampled = !onGlass && backdrop != null && backdrop.ready && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
            if (sampled && backdrop != null) {
                val offset = backdrop.position - position
                val upscale = backdrop.sampleUpscale
                translate(offset.x, offset.y) {
                    scale(upscale.x, upscale.y, pivot = Offset.Zero) { drawLayer(backdrop.blurred) }
                }
                if (shade.alpha > 0f) drawRect(shade)
            }
            drawRect(if (sampled || onGlass) paint.fill else paint.unsampledFill)
            if (mask != null) {
                drawIntoCanvas { canvas ->
                    canvas.saveLayer(Rect(Offset.Zero, size), maskPaint)
                    with(mask) { draw(size, colorFilter = ColorFilter.tint(Color.White)) }
                    canvas.restore()
                }
            }
            drawContent()
        }
        .then(if (backdrop != null) Modifier.marksGlass(true) else Modifier)
}

internal fun contrastingFrostedContent(color: Color): Color {
    val fill = color.copy(alpha = ComponentDefaults.FrostedSurface.fillAlpha)
    val darkContrast = (fill.compositeOver(Color.Black).luminance() + 0.05f) / 0.05f
    val lightContrast = 1.05f / (fill.compositeOver(Color.White).luminance() + 0.05f)
    return if (darkContrast >= lightContrast) Color.Black else Color.White
}
