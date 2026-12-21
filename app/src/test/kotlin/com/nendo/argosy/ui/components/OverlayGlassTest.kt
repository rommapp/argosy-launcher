package com.nendo.argosy.ui.components

import androidx.compose.ui.graphics.Color
import com.nendo.argosy.data.preferences.SurfaceMaterial
import com.nendo.argosy.ui.theme.LOWEST_OVERLAY_DEPTH
import com.nendo.argosy.ui.theme.generated.ColorTokens
import com.nendo.argosy.ui.theme.generated.ComponentDefaults
import com.nendo.argosy.ui.theme.overlayPanelPaint
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OverlayGlassTest {

    private val glassSdk = ComponentDefaults.SurfaceMaterial.glassMinSdk
    private val base = ColorTokens.Domain.OverlayPanel.dark
    private val raised = ColorTokens.Scheme.Dark.raised

    @Test
    fun `a panel blurs only with a recorded screen on a device that can blur`() {
        assertTrue(overlayCanBlur(glassSdk, hasScreenSample = true))
        assertTrue(overlayCanBlur(glassSdk + 3, hasScreenSample = true))
        assertFalse(overlayCanBlur(glassSdk - 1, hasScreenSample = true))
        assertFalse(overlayCanBlur(glassSdk, hasScreenSample = false))
    }

    @Test
    fun `a panel in an overlay window over a game draws the near opaque fill`() {
        val overGame = overlayPanelPaint(
            base,
            stackedBase = raised,
            edge = Color.Transparent,
            canBlur = overlayCanBlur(glassSdk, hasScreenSample = false),
            depth = LOWEST_OVERLAY_DEPTH,
            chosen = SurfaceMaterial.AUTO
        )

        assertFalse(overGame.samplesBackdrop)
        assertEquals(ComponentDefaults.Overlay.panelUnblurredFillAlpha, overGame.fill.alpha, TOLERANCE)
    }

    @Test
    fun `a panel below the blur sdk draws the near opaque fill`() {
        val old = overlayPanelPaint(
            base,
            stackedBase = raised,
            edge = Color.Transparent,
            canBlur = overlayCanBlur(glassSdk - 1, hasScreenSample = true),
            depth = LOWEST_OVERLAY_DEPTH,
            chosen = SurfaceMaterial.AUTO
        )

        assertFalse(old.samplesBackdrop)
        assertEquals(ComponentDefaults.Overlay.panelUnblurredFillAlpha, old.fill.alpha, TOLERANCE)
    }

    @Test
    fun `a stacked panel in an overlay window over a game is opaque, not the near opaque fill`() {
        val stacked = overlayPanelPaint(
            base,
            stackedBase = raised,
            edge = Color.Transparent,
            canBlur = overlayCanBlur(glassSdk, hasScreenSample = false),
            depth = LOWEST_OVERLAY_DEPTH + 1,
            chosen = SurfaceMaterial.AUTO
        )

        assertFalse(stacked.samplesBackdrop)
        assertEquals(raised, stacked.fill)
    }

    @Test
    fun `the strongest open overlay sets the dim level`() {
        val levels = OverlayDimLevels()
        val menu = Any()
        val modal = Any()

        assertEquals(0f, levels.strongest, TOLERANCE)
        levels.publish(menu, 0.4f)
        levels.publish(modal, 1f)
        assertEquals(1f, levels.strongest, TOLERANCE)
        levels.withdraw(modal)
        assertEquals(0.4f, levels.strongest, TOLERANCE)
    }

    @Test
    fun `an overlay that has faded out or never dimmed holds no level`() {
        val levels = OverlayDimLevels()
        val menu = Any()

        levels.publish(menu, 0.6f)
        levels.publish(menu, 0f)
        assertEquals(0f, levels.strongest, TOLERANCE)
        levels.publish(menu, 2f)
        assertEquals(1f, levels.strongest, TOLERANCE)
    }

    private companion object {
        const val TOLERANCE = 0.005f
    }
}
