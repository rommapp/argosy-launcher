package com.nendo.argosy.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance
import com.nendo.argosy.data.preferences.BackdropPreset
import com.nendo.argosy.data.preferences.SurfaceMaterial
import com.nendo.argosy.ui.theme.backdrop.BackdropConfig
import com.nendo.argosy.ui.theme.generated.ColorTokens
import com.nendo.argosy.ui.theme.generated.ComponentDefaults
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SurfaceMaterialsTest {

    @Test
    fun `an overlay opened over a modal paints solid and keeps the rest of its materials`() {
        val glass = SurfaceMaterials(ResolvedSurfaceMaterial.GLASS, strength = 0.3f, isDark = false)

        val stacked = glass.forOverlay(opensOverModal = true)

        assertEquals(ResolvedSurfaceMaterial.SOLID, stacked.material)
        assertEquals(glass.strength, stacked.strength)
        assertEquals(glass.isDark, stacked.isDark)
        assertEquals(glass, glass.forOverlay(opensOverModal = false))
    }

    @Test
    fun `an overlay panel is glass where the device blurs and near opaque where it cannot`() {
        val overlay = ComponentDefaults.Overlay
        val base = ColorTokens.Domain.OverlayPanel.dark

        val glass = overlayPanelPaint(base, canBlur = true, opensOverModal = false, solid = false)
        val unblurred = overlayPanelPaint(base, canBlur = false, opensOverModal = false, solid = false)

        assertTrue(glass.samplesBackdrop)
        assertEquals(overlay.panelFillAlpha, glass.fill.alpha, TOLERANCE)
        assertEquals(overlay.panelUnblurredFillAlpha, glass.unsampledFill.alpha, TOLERANCE)
        assertFalse(unblurred.samplesBackdrop)
        assertEquals(overlay.panelUnblurredFillAlpha, unblurred.fill.alpha, TOLERANCE)
    }

    @Test
    fun `the solid material makes an overlay panel opaque whether or not the device blurs`() {
        val base = ColorTokens.Domain.OverlayPanel.dark

        listOf(true, false).forEach { canBlur ->
            val solid = overlayPanelPaint(base, canBlur = canBlur, opensOverModal = false, solid = true)

            assertFalse(solid.samplesBackdrop)
            assertEquals(1f, solid.fill.alpha, TOLERANCE)
            assertEquals(1f, solid.unsampledFill.alpha, TOLERANCE)
        }
    }

    @Test
    fun `auto resolving to solid does not count as the player choosing solid`() {
        assertFalse(SurfaceMaterials(ResolvedSurfaceMaterial.SOLID).solidChosen)
        assertTrue(
            SurfaceMaterials(ResolvedSurfaceMaterial.SOLID, solidChosen = true)
                .forOverlay(opensOverModal = true)
                .solidChosen
        )
    }

    @Test
    fun `an overlay panel opened over a modal is opaque and the dim beside it is lighter`() {
        val base = ColorTokens.Domain.OverlayPanel.dark
        val stacked = overlayPanelPaint(base, canBlur = true, opensOverModal = true, solid = false)
        val stackedUnblurred = overlayPanelPaint(base, canBlur = false, opensOverModal = true, solid = false)

        assertFalse(stacked.samplesBackdrop)
        assertEquals(1f, stacked.fill.alpha, TOLERANCE)
        assertEquals(1f, stackedUnblurred.fill.alpha, TOLERANCE)
        assertTrue(
            overlayDim(isDark = true, opensOverModal = true).alpha <
                overlayDim(isDark = true, opensOverModal = false).alpha
        )
        assertEquals(Color.White.red, overlayDim(isDark = false, opensOverModal = false).red, TOLERANCE)
    }

    private val defaults = ComponentDefaults.SurfaceMaterial
    private val glow = BackdropConfig(enabled = true, preset = BackdropPreset.COVER_GLOW)
    private val dots = BackdropConfig(enabled = true, preset = BackdropPreset.DOTS)
    private val glowOff = BackdropConfig(enabled = false, preset = BackdropPreset.COVER_GLOW)
    private val modernSdk = 34
    private val oldSdk = 30

    private val surface = Color(0xFF1C1E26)
    private val accent = Color(0xFF5060E0)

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
    fun solidSamplesTheBackdropOnlyForChrome() {
        val solid = SurfaceMaterials(ResolvedSurfaceMaterial.SOLID, 0.5f)
        SurfaceRole.entries.forEach { role ->
            assertEquals(role.name, role == SurfaceRole.CHROME, paint(role, solid, surface).samplesBackdrop)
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
    fun glassFrostsPanelsHeadersAndChrome() {
        val glass = SurfaceMaterials(ResolvedSurfaceMaterial.GLASS, 0.5f)
        val translucent = SurfaceMaterials(ResolvedSurfaceMaterial.TRANSLUCENT, 0.5f)
        listOf(SurfaceRole.PANEL, SurfaceRole.HEADER, SurfaceRole.CHROME).forEach { role ->
            val frosted = paint(role, glass, surface)
            assertTrue(role.name, frosted.samplesBackdrop)
            assertTrue(role.name, frosted.fill.alpha < paint(role, translucent, surface).fill.alpha)
            assertColorClose(paint(role, translucent, surface).fill, frosted.unsampledFill)
        }
        listOf(SurfaceRole.ROW, SurfaceRole.FOCUS, SurfaceRole.CANVAS).forEach { role ->
            assertFalse(role.name, paint(role, glass, surface).samplesBackdrop)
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
        val scrim = Color.Black.copy(alpha = 0.8f)
        assertEquals(scrim.alpha, surfaceDim(solid, scrim).alpha, TOLERANCE)
        assertEquals(scrim.alpha * defaults.translucentScrimRatio, surfaceDim(translucent, scrim).alpha, TOLERANCE)
        assertTrue(surfaceDim(translucent, scrim).alpha > 0f)
        assertEquals(Color.Black.red, surfaceDim(solid, scrim).red, TOLERANCE)
    }

    @Test
    fun lightPanelsAndRowsOffSolidKeepTheLightGroundOverABlackBackdrop() {
        val lightSurface = ColorTokens.Scheme.Light.base
        listOf(ResolvedSurfaceMaterial.TRANSLUCENT, ResolvedSurfaceMaterial.GLASS).forEach { material ->
            val light = SurfaceMaterials(material, 0f, isDark = false)
            listOf(SurfaceRole.PANEL, SurfaceRole.ROW).forEach { role ->
                val painted = surfacePaint(role, light, lightSurface)
                listOf(painted.fill, painted.unsampledFill).forEach { fill ->
                    assertTrue("$material $role ${fill.alpha}", fill.alpha >= defaults.lightGroundFloorAlpha - TOLERANCE)
                    val ground = fill.compositeOver(Color.Black).luminance()
                    assertTrue("$material $role ground $ground", ground >= LIGHT_GROUND_MIN_LUMINANCE)
                }
            }
        }
    }

    @Test
    fun theLightFloorLeavesDarkSolidAndOtherRolesAlone() {
        val dark = SurfaceMaterials(ResolvedSurfaceMaterial.TRANSLUCENT, 0f, isDark = true)
        val light = SurfaceMaterials(ResolvedSurfaceMaterial.TRANSLUCENT, 0f, isDark = false)
        val lightSolid = SurfaceMaterials(ResolvedSurfaceMaterial.SOLID, 0f, isDark = false)
        assertEquals(defaults.rowMinAlpha, paint(SurfaceRole.ROW, dark, surface).fill.alpha, TOLERANCE)
        assertEquals(defaults.panelMinAlpha, paint(SurfaceRole.PANEL, dark, surface).fill.alpha, TOLERANCE)
        assertEquals(defaults.rowSolidAlpha, paint(SurfaceRole.ROW, lightSolid, surface).fill.alpha, TOLERANCE)
        assertEquals(defaults.headerMinAlpha, paint(SurfaceRole.HEADER, light, surface).fill.alpha, TOLERANCE)
        assertEquals(defaults.chromeMinAlpha, paint(SurfaceRole.CHROME, light, surface).fill.alpha, TOLERANCE)
        assertEquals(defaults.focusMinAlpha, paint(SurfaceRole.FOCUS, light, surface).fill.alpha, TOLERANCE)
    }

    @Test
    fun theLightFloorScalesWithAFaintBase() {
        val light = SurfaceMaterials(ResolvedSurfaceMaterial.TRANSLUCENT, 0f, isDark = false)
        val faint = surface.copy(alpha = 0.5f)
        assertEquals(0.5f * defaults.lightGroundFloorAlpha, paint(SurfaceRole.ROW, light, faint).fill.alpha, TOLERANCE)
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
        return surfacePaint(role, materials, roleBase, under = surface)
    }

    private fun assertColorClose(expected: Color, actual: Color) {
        assertEquals(expected.red, actual.red, TOLERANCE)
        assertEquals(expected.green, actual.green, TOLERANCE)
        assertEquals(expected.blue, actual.blue, TOLERANCE)
        assertEquals(expected.alpha, actual.alpha, TOLERANCE)
    }

    private companion object {
        const val TOLERANCE = 0.01f
        const val LIGHT_GROUND_MIN_LUMINANCE = 0.5f
    }
}
