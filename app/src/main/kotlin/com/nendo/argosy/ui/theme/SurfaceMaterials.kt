package com.nendo.argosy.ui.theme

import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import com.nendo.argosy.data.preferences.BackdropPreset
import com.nendo.argosy.data.preferences.SurfaceMaterial
import com.nendo.argosy.ui.theme.backdrop.BackdropConfig
import com.nendo.argosy.ui.theme.generated.ComponentDefaults

private val Defaults = ComponentDefaults.SurfaceMaterial

enum class SurfaceRole { CANVAS, PANEL, ROW, FOCUS, HEADER, CHROME }

enum class ResolvedSurfaceMaterial { SOLID, TRANSLUCENT, GLASS }

/**
 * What one surface draws: [fill] over a blurred sample of the screen backdrop when
 * [samplesBackdrop] holds and a sample is recorded, [unsampledFill] when none is, outlined by
 * [edge] when it is not transparent.
 */
data class SurfacePaint(
    val fill: Color,
    val samplesBackdrop: Boolean,
    val unsampledFill: Color = fill,
    val edge: Color = Color.Transparent
)

/**
 * The surface look in force. [chosen] is the material the player picked, which [material] alone
 * cannot say: Auto also resolves to solid or translucent.
 */
data class SurfaceMaterials(
    val material: ResolvedSurfaceMaterial = ResolvedSurfaceMaterial.SOLID,
    val strength: Float = surfaceMaterialStrength(Defaults.strengthDefault),
    val isDark: Boolean = true,
    val chosen: SurfaceMaterial = SurfaceMaterial.AUTO
) {
    val solidChosen: Boolean get() = chosen == SurfaceMaterial.SOLID
}

val LocalSurfaceMaterials = staticCompositionLocalOf { SurfaceMaterials() }

/**
 * The depth of an overlay shown over the screen alone. Each overlay that opens over another is
 * one deeper.
 */
const val LOWEST_OVERLAY_DEPTH = 1

fun isStackedOverlay(depth: Int): Boolean = depth > LOWEST_OVERLAY_DEPTH

/**
 * The materials for the content of an overlay at [depth]. A stacked overlay paints solid, so the
 * overlay beneath never shows through it.
 */
fun SurfaceMaterials.forOverlay(depth: Int): SurfaceMaterials =
    if (isStackedOverlay(depth)) copy(material = ResolvedSurfaceMaterial.SOLID) else this

fun resolveSurfaceMaterial(
    stored: SurfaceMaterial,
    backdrop: BackdropConfig,
    sdkInt: Int
): ResolvedSurfaceMaterial {
    val chosen = when (stored) {
        SurfaceMaterial.AUTO ->
            if (backdrop.enabled && backdrop.preset == BackdropPreset.COVER_GLOW) {
                ResolvedSurfaceMaterial.TRANSLUCENT
            } else {
                ResolvedSurfaceMaterial.SOLID
            }
        SurfaceMaterial.SOLID -> ResolvedSurfaceMaterial.SOLID
        SurfaceMaterial.TRANSLUCENT -> ResolvedSurfaceMaterial.TRANSLUCENT
        SurfaceMaterial.GLASS -> ResolvedSurfaceMaterial.GLASS
    }
    val glassUnsupported = chosen == ResolvedSurfaceMaterial.GLASS && sdkInt < Defaults.glassMinSdk
    return if (glassUnsupported) ResolvedSurfaceMaterial.TRANSLUCENT else chosen
}

fun surfaceMaterialStrength(percent: Int): Float {
    val span = (Defaults.strengthMax - Defaults.strengthMin).coerceAtLeast(1)
    return ((percent - Defaults.strengthMin).toFloat() / span).coerceIn(0f, 1f)
}

/**
 * The paint for a [role] surface whose solid look is [base]. [under] is what a FOCUS fill sits on
 * in the solid material. CANVAS stays [base] in every material, CHROME samples the backdrop in
 * every material, and a light PANEL or ROW off SOLID never drops below the light ground floor.
 */
fun surfacePaint(
    role: SurfaceRole,
    materials: SurfaceMaterials,
    base: Color,
    under: Color = Color.Transparent
): SurfacePaint {
    val material = materials.material
    if (role == SurfaceRole.CANVAS) return SurfacePaint(base, samplesBackdrop = false)
    if (material == ResolvedSurfaceMaterial.SOLID) {
        val fill = if (role == SurfaceRole.FOCUS) {
            base.copy(alpha = Defaults.focusSolidAlpha).compositeOver(under)
        } else {
            base.copy(alpha = base.alpha * role.solidAlpha)
        }
        return SurfacePaint(fill, samplesBackdrop = role == SurfaceRole.CHROME)
    }
    val glass = material == ResolvedSurfaceMaterial.GLASS && role.frostsAsGlass
    val floor = if (!materials.isDark && role.floorsInLight) Defaults.lightGroundFloorAlpha else 0f
    val translucentRatio = role.translucentAlpha(materials.strength).coerceAtLeast(floor)
    val translucent = base.copy(alpha = (base.alpha * translucentRatio).coerceIn(0f, 1f))
    val fill = if (glass) {
        val glassRatio = (translucentRatio * Defaults.glassFillRatio).coerceAtLeast(floor)
        base.copy(alpha = (base.alpha * glassRatio).coerceIn(0f, 1f))
    } else {
        translucent
    }
    return SurfacePaint(
        fill = fill,
        samplesBackdrop = glass || role == SurfaceRole.CHROME,
        unsampledFill = translucent
    )
}

/**
 * An overlay panel of [base] in the [chosen] material at [strength]: Translucent never blurs, Glass
 * and Auto blur where [canBlur]. A stacked panel that does not blur is the opaque [stackedBase].
 */
fun overlayPanelPaint(
    base: Color,
    stackedBase: Color,
    edge: Color,
    canBlur: Boolean,
    depth: Int,
    chosen: SurfaceMaterial,
    strength: Float = surfaceMaterialStrength(Defaults.strengthDefault)
): SurfacePaint {
    val overlay = ComponentDefaults.Overlay
    val blurs = canBlur && chosen != SurfaceMaterial.SOLID && chosen != SurfaceMaterial.TRANSLUCENT
    if (isStackedOverlay(depth) && !blurs) {
        return SurfacePaint(stackedBase.copy(alpha = 1f), samplesBackdrop = false, edge = edge)
    }
    if (chosen == SurfaceMaterial.SOLID) return SurfacePaint(base, samplesBackdrop = false, edge = edge)
    if (chosen == SurfaceMaterial.TRANSLUCENT) {
        val alpha = lerpAlpha(overlay.panelTranslucentMinAlpha, overlay.panelTranslucentMaxAlpha, strength)
        return SurfacePaint(base.copy(alpha = base.alpha * alpha), samplesBackdrop = false, edge = edge)
    }
    val unblurred = base.copy(alpha = base.alpha * overlay.panelUnblurredFillAlpha)
    if (!blurs) return SurfacePaint(unblurred, samplesBackdrop = false, edge = edge)
    val glassAlpha = lerpAlpha(overlay.panelGlassMinAlpha, overlay.panelGlassMaxAlpha, strength)
    return SurfacePaint(
        fill = base.copy(alpha = base.alpha * glassAlpha),
        samplesBackdrop = true,
        unsampledFill = unblurred,
        edge = edge
    )
}

/**
 * The ground of a notice, which lies over a screen it does not dim: [base] is opaque in every
 * material but Glass, which lets a trace of the blurred screen through at any strength.
 */
fun noticeBandPaint(base: Color, edge: Color, material: ResolvedSurfaceMaterial): SurfacePaint {
    val solid = base.copy(alpha = 1f)
    val blurs = material == ResolvedSurfaceMaterial.GLASS
    return SurfacePaint(
        fill = if (blurs) solid.copy(alpha = ComponentDefaults.NoticeBand.glassAlpha) else solid,
        samplesBackdrop = blurs,
        unsampledFill = solid,
        edge = edge
    )
}

private fun lerpAlpha(low: Float, high: Float, strength: Float): Float =
    low + (high - low) * strength.coerceIn(0f, 1f)

/**
 * The outline of an overlay panel: [hairline] on one that is [lifted] off the dim, a modal, and
 * on any stacked panel, none on a drawer or takeover over the screen alone.
 */
fun overlayPanelEdge(hairline: Color, depth: Int, lifted: Boolean): Color =
    if (lifted || isStackedOverlay(depth)) hairline else Color.Transparent

/**
 * The drop shadow colour under a lifted overlay panel at [depth], stronger on a stacked one.
 */
fun overlayShadow(isDark: Boolean, depth: Int): Color {
    val overlay = ComponentDefaults.Overlay
    val stacked = isStackedOverlay(depth)
    val alpha = when {
        isDark && stacked -> overlay.shadowDarkStackedAlpha
        isDark -> overlay.shadowDarkAlpha
        stacked -> overlay.shadowLightStackedAlpha
        else -> overlay.shadowLightAlpha
    }
    return Color.Black.copy(alpha = alpha)
}

/**
 * The dim an overlay at [depth] lays over everything beneath it, the overlays under it included.
 */
fun overlayDim(isDark: Boolean, depth: Int): Color {
    val alpha = if (isStackedOverlay(depth)) {
        ComponentDefaults.Overlay.dimStackedAlpha
    } else {
        ComponentDefaults.Overlay.dimAlpha
    }
    return (if (isDark) Color.Black else Color.White).copy(alpha = alpha)
}

fun surfaceDim(materials: SurfaceMaterials, solidScrim: Color): Color {
    val ratio = if (materials.material == ResolvedSurfaceMaterial.SOLID) 1f else Defaults.translucentScrimRatio
    return solidScrim.copy(alpha = solidScrim.alpha * ratio)
}

private val SurfaceRole.solidAlpha: Float
    get() = when (this) {
        SurfaceRole.ROW -> Defaults.rowSolidAlpha
        SurfaceRole.CHROME -> ComponentDefaults.FrostedSurface.fillAlpha
        SurfaceRole.CANVAS, SurfaceRole.PANEL, SurfaceRole.FOCUS, SurfaceRole.HEADER -> 1f
    }

private val SurfaceRole.frostsAsGlass: Boolean
    get() = this == SurfaceRole.PANEL || this == SurfaceRole.HEADER || this == SurfaceRole.CHROME

private val SurfaceRole.floorsInLight: Boolean
    get() = this == SurfaceRole.PANEL || this == SurfaceRole.ROW

private fun SurfaceRole.translucentAlpha(strength: Float): Float {
    val (low, high) = when (this) {
        SurfaceRole.PANEL -> Defaults.panelMinAlpha to Defaults.panelMaxAlpha
        SurfaceRole.ROW -> Defaults.rowMinAlpha to Defaults.rowMaxAlpha
        SurfaceRole.FOCUS -> Defaults.focusMinAlpha to Defaults.focusMaxAlpha
        SurfaceRole.HEADER -> Defaults.headerMinAlpha to Defaults.headerMaxAlpha
        SurfaceRole.CHROME -> Defaults.chromeMinAlpha to Defaults.chromeMaxAlpha
        SurfaceRole.CANVAS -> 1f to 1f
    }
    return low + (high - low) * strength.coerceIn(0f, 1f)
}
