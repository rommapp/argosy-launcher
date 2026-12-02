package com.nendo.argosy.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import com.nendo.argosy.data.preferences.BackdropPreset
import com.nendo.argosy.data.preferences.SurfaceMaterial
import com.nendo.argosy.ui.theme.backdrop.BackdropConfig
import com.nendo.argosy.ui.theme.generated.ComponentDefaults
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SurfaceMaterialsTest {

    private val defaults = ComponentDefaults.SurfaceMaterial
    private val glow = BackdropConfig(enabled = true, preset = BackdropPreset.COVER_GLOW)
    private val dots = BackdropConfig(enabled = true, preset = BackdropPreset.DOTS)
    private val glowOff = BackdropConfig(enabled = false, preset = BackdropPreset.COVER_GLOW)
    private val modernSdk = 34
    private val oldSdk = 30

    private val surface = Color(0xFF1C1E26)
    private val accent = Color(0xFF5060E0)
    private val hairline = Color(0xFF888888)

    @Test
    fun autoIsTranslucentOnlyWhileCoverGlowDraws() {
        assertEquals(ResolvedSurfaceMaterial.TRANSLUCENT, resolveSurfaceMaterial(SurfaceMaterial.AUTO, glow, modernSdk))
        assertEquals(ResolvedSurfaceMaterial.SOLID, resolveSurfaceMaterial(SurfaceMaterial.AUTO, dots, modernSdk))
        assertEquals(ResolvedSurfaceMaterial.SOLID, resolveSurfaceMaterial(SurfaceMaterial.AUTO, glowOff, modernSdk))
        assertEquals(ResolvedSurfaceMaterial.SOLID, resolveSurfaceMaterial(SurfaceMaterial.AUTO, BackdropConfig(), modernSdk))
    }

    @Test
    fun explicitMaterialsIgnoreTheBackdrop() {
        listOf(glow, dots, glowOff).forEach { backdrop ->
            assertEquals(ResolvedSurfaceMaterial.SOLID, resolveSurfaceMaterial(SurfaceMaterial.SOLID, backdrop, modernSdk))
            assertEquals(
                ResolvedSurfaceMaterial.TRANSLUCENT,
                resolveSurfaceMaterial(SurfaceMaterial.TRANSLUCENT, backdrop, modernSdk)
            )
            assertEquals(ResolvedSurfaceMaterial.GLASS, resolveSurfaceMaterial(SurfaceMaterial.GLASS, backdrop, modernSdk))
        }
    }

    @Test
    fun glassFallsBackToTranslucentBelowTheBlurSdk() {
        assertEquals(
            ResolvedSurfaceMaterial.TRANSLUCENT,
            resolveSurfaceMaterial(SurfaceMaterial.GLASS, dots, oldSdk)
        )
        assertEquals(
            ResolvedSurfaceMaterial.GLASS,
            resolveSurfaceMaterial(SurfaceMaterial.GLASS, dots, defaults.glassMinSdk)
        )
        assertEquals(ResolvedSurfaceMaterial.SOLID, resolveSurfaceMaterial(SurfaceMaterial.SOLID, dots, oldSdk))
    }

    @Test
    fun strengthMapsTheSliderRangeOntoZeroToOne() {
        assertEquals(0f, surfaceMaterialStrength(defaults.strengthMin), TOLERANCE)
        assertEquals(1f, surfaceMaterialStrength(defaults.strengthMax), TOLERANCE)
        assertEquals(0f, surfaceMaterialStrength(defaults.strengthMin - 50), TOLERANCE)
        assertEquals(1f, surfaceMaterialStrength(defaults.strengthMax + 50), TOLERANCE)
        assertTrue(surfaceMaterialStrength(40) < surfaceMaterialStrength(60))
    }

    @Test
    fun solidPaintsTodaysLook() {
        val solid = SurfaceMaterials(ResolvedSurfaceMaterial.SOLID, 0.5f)
        assertEquals(surface, paint(SurfaceRole.PANEL, solid, surface).fill)
        assertEquals(surface, paint(SurfaceRole.HEADER, solid, surface).fill)
        assertEquals(surface, paint(SurfaceRole.CANVAS, solid, surface).fill)
        assertColorClose(surface.copy(alpha = defaults.rowSolidAlpha), paint(SurfaceRole.ROW, solid, surface).fill)
        assertColorClose(
            surface.copy(alpha = ComponentDefaults.FrostedSurface.fillAlpha),
            paint(SurfaceRole.CHROME, solid, surface).fill
        )
        assertColorClose(
            accent.copy(alpha = defaults.focusSolidAlpha).compositeOver(surface),
            surfacePaint(SurfaceRole.FOCUS, solid, accent, under = surface).fill
        )
    }

    @Test
    fun solidSamplesTheBackdropOnlyForChromeAndDrawsNoEdge() {
        val solid = SurfaceMaterials(ResolvedSurfaceMaterial.SOLID, 0.5f)
        SurfaceRole.entries.forEach { role ->
            val painted = paint(role, solid, surface)
            assertEquals(role.name, role == SurfaceRole.CHROME, painted.samplesBackdrop)
            assertEquals(role.name, Color.Transparent, painted.edge)
        }
    }

    @Test
    fun translucentLetsTheBackdropThroughEverywhereButTheCanvas() {
        val translucent = SurfaceMaterials(ResolvedSurfaceMaterial.TRANSLUCENT, 0.5f)
        SurfaceRole.entries.forEach { role ->
            val painted = paint(role, translucent, surface)
            if (role == SurfaceRole.CANVAS) {
                assertEquals(1f, painted.fill.alpha, TOLERANCE)
            } else {
                assertTrue("$role alpha ${painted.fill.alpha}", painted.fill.alpha < 1f)
            }
            assertEquals(role.name, role == SurfaceRole.CHROME, painted.samplesBackdrop)
            assertEquals(role.name, Color.Transparent, painted.edge)
        }
    }

    @Test
    fun translucentFocusIsTheAccentAloneWithoutTheOpaqueSurface() {
        val translucent = SurfaceMaterials(ResolvedSurfaceMaterial.TRANSLUCENT, 0f)
        val focus = surfacePaint(SurfaceRole.FOCUS, translucent, accent, under = surface).fill
        assertEquals(defaults.focusMinAlpha, focus.alpha, TOLERANCE)
        assertEquals(accent.red, focus.red, TOLERANCE)
        assertEquals(accent.blue, focus.blue, TOLERANCE)
    }

    @Test
    fun strengthRaisesEveryTranslucentAlpha() {
        val roles = SurfaceRole.entries.filter { it != SurfaceRole.CANVAS }
        roles.forEach { role ->
            val weak = paint(role, SurfaceMaterials(ResolvedSurfaceMaterial.TRANSLUCENT, 0f), surface).fill.alpha
            val strong = paint(role, SurfaceMaterials(ResolvedSurfaceMaterial.TRANSLUCENT, 1f), surface).fill.alpha
            assertTrue("$role $weak !< $strong", weak < strong)
        }
    }

    @Test
    fun glassFrostsPanelsHeadersAndChromeWithAnEdge() {
        val glass = SurfaceMaterials(ResolvedSurfaceMaterial.GLASS, 0.5f)
        val translucent = SurfaceMaterials(ResolvedSurfaceMaterial.TRANSLUCENT, 0.5f)
        listOf(SurfaceRole.PANEL, SurfaceRole.HEADER, SurfaceRole.CHROME).forEach { role ->
            val frosted = paint(role, glass, surface)
            assertTrue(role.name, frosted.samplesBackdrop)
            assertEquals(defaults.glassEdgeAlpha, frosted.edge.alpha, TOLERANCE)
            assertTrue(role.name, frosted.fill.alpha < paint(role, translucent, surface).fill.alpha)
            assertColorClose(paint(role, translucent, surface).fill, frosted.unsampledFill)
        }
        listOf(SurfaceRole.ROW, SurfaceRole.FOCUS, SurfaceRole.CANVAS).forEach { role ->
            val flat = paint(role, glass, surface)
            assertFalse(role.name, flat.samplesBackdrop)
            assertEquals(role.name, Color.Transparent, flat.edge)
        }
    }

    @Test
    fun aBaseAlphaCarriesIntoEveryMaterial() {
        val raised = surface.copy(alpha = defaults.raisedPanelSolidAlpha)
        val solid = SurfaceMaterials(ResolvedSurfaceMaterial.SOLID, 0.5f)
        val translucent = SurfaceMaterials(ResolvedSurfaceMaterial.TRANSLUCENT, 1f)
        assertEquals(defaults.raisedPanelSolidAlpha, paint(SurfaceRole.PANEL, solid, raised).fill.alpha, TOLERANCE)
        assertEquals(
            defaults.raisedPanelSolidAlpha * defaults.panelMaxAlpha,
            paint(SurfaceRole.PANEL, translucent, raised).fill.alpha,
            TOLERANCE
        )
    }

    @Test
    fun scrimsStayDimmingButLightenOffSolid() {
        val solid = SurfaceMaterials(ResolvedSurfaceMaterial.SOLID, 0.5f)
        val translucent = SurfaceMaterials(ResolvedSurfaceMaterial.TRANSLUCENT, 0.5f)
        assertEquals(defaults.scrimAlphaDark, surfaceScrim(solid, isDark = true, nested = false).alpha, TOLERANCE)
        assertEquals(defaults.nestedScrimAlphaLight, surfaceScrim(solid, isDark = false, nested = true).alpha, TOLERANCE)
        assertEquals(
            defaults.scrimAlphaDark * defaults.translucentScrimRatio,
            surfaceScrim(translucent, isDark = true, nested = false).alpha,
            TOLERANCE
        )
        assertTrue(surfaceScrim(translucent, isDark = true, nested = false).alpha > 0f)
        assertEquals(Color.Black.red, surfaceScrim(solid, isDark = true, nested = false).red, TOLERANCE)
    }

    @Test
    fun storedMaterialAndStrengthReachTheThemeState() {
        val state = com.nendo.argosy.data.preferences.UserPreferences(
            surfaceMaterial = SurfaceMaterial.GLASS,
            surfaceMaterialStrength = 70
        ).toThemeState()
        assertEquals(SurfaceMaterial.GLASS, state.surfaceMaterial)
        assertEquals(70, state.surfaceMaterialStrength)
        assertEquals(SurfaceMaterial.AUTO, com.nendo.argosy.data.preferences.UserPreferences().toThemeState().surfaceMaterial)
    }

    private fun paint(role: SurfaceRole, materials: SurfaceMaterials, base: Color): SurfacePaint {
        val roleBase = if (role == SurfaceRole.FOCUS) accent else base
        return surfacePaint(role, materials, roleBase, under = surface, hairline = hairline)
    }

    private fun assertColorClose(expected: Color, actual: Color) {
        assertEquals(expected.red, actual.red, TOLERANCE)
        assertEquals(expected.green, actual.green, TOLERANCE)
        assertEquals(expected.blue, actual.blue, TOLERANCE)
        assertEquals(expected.alpha, actual.alpha, TOLERANCE)
    }

    private companion object {
        const val TOLERANCE = 0.01f
    }
}
