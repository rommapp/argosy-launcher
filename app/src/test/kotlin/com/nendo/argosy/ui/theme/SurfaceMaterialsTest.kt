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

    private val lowest = LOWEST_OVERLAY_DEPTH
    private val stackedDepths = listOf(LOWEST_OVERLAY_DEPTH + 1, LOWEST_OVERLAY_DEPTH + 2)
    private val hairline = Color.White.copy(alpha = 0.12f)

    private fun panelPaint(
        isDark: Boolean = true,
        canBlur: Boolean = true,
        depth: Int = lowest,
        solid: Boolean = false,
        lifted: Boolean = false,
        chosen: SurfaceMaterial = if (solid) SurfaceMaterial.SOLID else SurfaceMaterial.AUTO,
        strength: Float = surfaceMaterialStrength(ComponentDefaults.SurfaceMaterial.strengthDefault)
    ): SurfacePaint {
        val theme = argosyThemeTokens(isDark)
        val base = if (isDark) ColorTokens.Domain.OverlayPanel.dark else ColorTokens.Domain.OverlayPanel.light
        return overlayPanelPaint(
            base = base,
            stackedBase = theme.surfaceRaised,
            edge = overlayPanelEdge(theme.hairlineHigh, depth, lifted),
            canBlur = canBlur,
            depth = depth,
            chosen = chosen,
            strength = strength
        )
    }

    @Test
    fun `translucent overlay panels never blur and glass ones do, both following the strength`() {
        val overlay = ComponentDefaults.Overlay
        listOf(true, false).forEach { canBlur ->
            val weak = panelPaint(canBlur = canBlur, chosen = SurfaceMaterial.TRANSLUCENT, strength = 0f)
            val strong = panelPaint(canBlur = canBlur, chosen = SurfaceMaterial.TRANSLUCENT, strength = 1f)

            assertFalse(weak.samplesBackdrop)
            assertEquals(overlay.panelTranslucentMinAlpha, weak.fill.alpha, TOLERANCE)
            assertEquals(overlay.panelTranslucentMaxAlpha, strong.fill.alpha, TOLERANCE)
        }
        listOf(SurfaceMaterial.GLASS, SurfaceMaterial.AUTO).forEach { chosen ->
            val weak = panelPaint(chosen = chosen, strength = 0f)
            val strong = panelPaint(chosen = chosen, strength = 1f)

            assertTrue(weak.samplesBackdrop)
            assertEquals(overlay.panelGlassMinAlpha, weak.fill.alpha, TOLERANCE)
            assertEquals(overlay.panelGlassMaxAlpha, strong.fill.alpha, TOLERANCE)
        }
    }

    @Test
    fun `text on the screen never reads through a notice in any material`() {
        listOf(ColorTokens.Domain.OverlayPanel.dark, ColorTokens.Domain.OverlayPanel.light).forEach { base ->
            ResolvedSurfaceMaterial.entries.forEach { material ->
                val paint = noticeBandPaint(base, hairline, material)

                assertEquals("$material", 1f, paint.unsampledFill.alpha, TOLERANCE)
                if (!paint.samplesBackdrop) assertEquals("$material", 1f, paint.fill.alpha, TOLERANCE)
                assertTrue("$material", paint.fill.alpha >= ComponentDefaults.NoticeBand.glassAlpha - TOLERANCE)
            }
        }
    }

    @Test
    fun `a stacked translucent panel is opaque so the overlay under it never shows through`() {
        val stacked = panelPaint(depth = lowest + 1, chosen = SurfaceMaterial.TRANSLUCENT)

        assertFalse(stacked.samplesBackdrop)
        assertEquals(1f, stacked.fill.alpha, TOLERANCE)
    }

    @Test
    fun `only depths above the lowest are stacked`() {
        assertFalse(isStackedOverlay(lowest))
        assertFalse(isStackedOverlay(lowest - 1))
        stackedDepths.forEach { assertTrue("$it", isStackedOverlay(it)) }
    }

    @Test
    fun `a stacked overlay paints its content solid and keeps the rest of its materials`() {
        val glass = SurfaceMaterials(ResolvedSurfaceMaterial.GLASS, strength = 0.3f, isDark = false)

        val stacked = glass.forOverlay(depth = lowest + 1)

        assertEquals(ResolvedSurfaceMaterial.SOLID, stacked.material)
        assertEquals(glass.strength, stacked.strength)
        assertEquals(glass.isDark, stacked.isDark)
        assertEquals(glass, glass.forOverlay(depth = lowest))
    }

    @Test
    fun `an overlay panel is glass where the device blurs and near opaque where it cannot`() {
        val overlay = ComponentDefaults.Overlay

        val glass = panelPaint(canBlur = true)
        val unblurred = panelPaint(canBlur = false)

        assertTrue(glass.samplesBackdrop)
        assertEquals(overlay.panelFillAlpha, glass.fill.alpha, TOLERANCE)
        assertEquals(overlay.panelUnblurredFillAlpha, glass.unsampledFill.alpha, TOLERANCE)
        assertFalse(unblurred.samplesBackdrop)
        assertEquals(overlay.panelUnblurredFillAlpha, unblurred.fill.alpha, TOLERANCE)
    }

    @Test
    fun `the solid material makes an overlay panel opaque whether or not the device blurs`() {
        listOf(true, false).forEach { canBlur ->
            val solid = panelPaint(canBlur = canBlur, solid = true)

            assertFalse(solid.samplesBackdrop)
            assertEquals(1f, solid.fill.alpha, TOLERANCE)
            assertEquals(1f, solid.unsampledFill.alpha, TOLERANCE)
            assertColorClose(ColorTokens.Domain.OverlayPanel.dark, solid.fill)
        }
    }

    @Test
    fun `auto resolving to solid does not count as the player choosing solid`() {
        assertFalse(SurfaceMaterials(ResolvedSurfaceMaterial.SOLID).solidChosen)
        assertTrue(
            SurfaceMaterials(ResolvedSurfaceMaterial.SOLID, chosen = SurfaceMaterial.SOLID)
                .forOverlay(depth = lowest + 1)
                .solidChosen
        )
    }

    @Test
    fun `a stacked overlay panel is glass where it can blur and the opaque raised surface where it cannot`() {
        listOf(true, false).forEach { isDark ->
            val raised = argosyThemeTokens(isDark).surfaceRaised
            stackedDepths.forEach { depth ->
                assertTrue(panelPaint(isDark, canBlur = true, depth = depth, solid = false).samplesBackdrop)
                listOf(true to true, false to true, false to false).forEach { (canBlur, solid) ->
                    run {
                        val stacked = panelPaint(isDark, canBlur, depth, solid)

                        assertFalse(stacked.samplesBackdrop)
                        assertColorClose(raised.copy(alpha = 1f), stacked.fill)
                        assertColorClose(raised.copy(alpha = 1f), stacked.unsampledFill)
                    }
                }
            }
        }
    }

    @Test
    fun `a stacked panel differs from the panel under it in both themes`() {
        listOf(true, false).forEach { isDark ->
            val under = panelPaint(isDark, solid = true).fill
            val over = panelPaint(isDark, depth = lowest + 1, solid = true).fill

            assertTrue("isDark=$isDark", contrastRatio(under, over) > STACKED_STEP_MIN_CONTRAST)
        }
        assertTrue(panelPaint(isDark = true, depth = lowest + 1, solid = true).fill.luminance() >
            panelPaint(isDark = true, solid = true).fill.luminance())
    }

    @Test
    fun `a panel is outlined when it is a modal or stacked and bare as a lone drawer`() {
        assertEquals(Color.Transparent, overlayPanelEdge(hairline, lowest, lifted = false))
        assertEquals(hairline, overlayPanelEdge(hairline, lowest, lifted = true))
        stackedDepths.forEach { depth ->
            assertEquals(hairline, overlayPanelEdge(hairline, depth, lifted = false))
            assertEquals(hairline, overlayPanelEdge(hairline, depth, lifted = true))
        }
    }

    @Test
    fun `the outline reaches the paint in every fallback`() {
        listOf(true, false).forEach { canBlur ->
            listOf(true, false).forEach { solid ->
                listOf(lowest, lowest + 1).forEach { depth ->
                    val lifted = panelPaint(canBlur = canBlur, depth = depth, solid = solid, lifted = true)

                    assertEquals(argosyThemeTokens(isDark = true).hairlineHigh, lifted.edge)
                }
            }
        }
        assertEquals(Color.Transparent, panelPaint().edge)
    }

    @Test
    fun `the dim of a stacked overlay is the stacked token in the theme's dim colour`() {
        val overlay = ComponentDefaults.Overlay

        assertEquals(overlay.dimAlpha, overlayDim(isDark = true, depth = lowest).alpha, TOLERANCE)
        stackedDepths.forEach { depth ->
            assertEquals(overlay.dimStackedAlpha, overlayDim(isDark = true, depth = depth).alpha, TOLERANCE)
            assertEquals(overlay.dimStackedAlpha, overlayDim(isDark = false, depth = depth).alpha, TOLERANCE)
        }
        assertEquals(Color.Black.red, overlayDim(isDark = true, depth = lowest + 1).red, TOLERANCE)
        assertEquals(Color.White.red, overlayDim(isDark = false, depth = lowest).red, TOLERANCE)
        assertEquals(Color.White.red, overlayDim(isDark = false, depth = lowest + 1).red, TOLERANCE)
    }

    @Test
    fun `the drop shadow is stronger on a stacked panel and lighter in the light theme`() {
        listOf(true, false).forEach { isDark ->
            val modal = overlayShadow(isDark, lowest)
            val stacked = overlayShadow(isDark, lowest + 1)

            assertTrue(modal.alpha > 0f)
            assertTrue(stacked.alpha > modal.alpha)
            assertEquals(stacked, overlayShadow(isDark, lowest + 2))
            assertEquals(Color.Black.red, modal.red, TOLERANCE)
        }
        assertTrue(overlayShadow(isDark = false, depth = lowest).alpha < overlayShadow(isDark = true, depth = lowest).alpha)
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
            display = com.nendo.argosy.data.preferences.DisplayPreferences(
                surfaceMaterial = SurfaceMaterial.GLASS,
                surfaceMaterialStrength = 70
            )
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
        const val STACKED_STEP_MIN_CONTRAST = 1.05f
    }
}
