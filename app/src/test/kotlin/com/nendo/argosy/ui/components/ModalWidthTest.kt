package com.nendo.argosy.ui.components

import androidx.compose.ui.unit.dp
import com.nendo.argosy.ui.primitives.OverlayPlacement
import com.nendo.argosy.ui.primitives.OverlayTier
import com.nendo.argosy.ui.primitives.overlayModalWidth
import com.nendo.argosy.ui.primitives.overlayPlacement
import org.junit.Assert.assertEquals
import org.junit.Test

class ModalWidthTest {

    @Test
    fun `a pane narrower than the minimum width gets a modal that fits inside it`() {
        assertEquals(248.4.dp.value, overlayModalWidth(400.dp, 276.dp).value, 0.01f)
    }

    @Test
    fun `a wide pane keeps the scaled width`() {
        assertEquals(400.dp, overlayModalWidth(400.dp, 1280.dp))
    }

    @Test
    fun `a small scaled width is raised to the minimum when the pane has room`() {
        assertEquals(280.dp, overlayModalWidth(200.dp, 1280.dp))
    }

    @Test
    fun `a scaled width wider than the pane is capped at nine tenths of it`() {
        assertEquals(450.dp.value, overlayModalWidth(800.dp, 500.dp).value, 0.01f)
    }

    @Test
    fun `a list is a modal at every width`() {
        assertEquals(OverlayPlacement.Modal, overlayPlacement(OverlayTier.List, 900.dp, 960.dp))
    }

    @Test
    fun `rich content within two fifths of the width is a drawer`() {
        assertEquals(OverlayPlacement.Drawer, overlayPlacement(OverlayTier.Rich, 500.dp, 1280.dp))
    }

    @Test
    fun `rich content wider than two fifths of the width takes the screen`() {
        assertEquals(OverlayPlacement.Takeover, overlayPlacement(OverlayTier.Rich, 420.dp, 960.dp))
        assertEquals(OverlayPlacement.Takeover, overlayPlacement(OverlayTier.Rich, 520.dp, 1280.dp))
    }

    @Test
    fun `a system drawer stays a drawer past two fifths of the width`() {
        assertEquals(OverlayPlacement.Drawer, overlayPlacement(OverlayTier.Drawer, 420.dp, 960.dp))
        assertEquals(OverlayPlacement.Drawer, overlayPlacement(OverlayTier.Drawer, 520.dp, 1280.dp))
    }

    @Test
    fun `a takeover takes the screen whatever width it wants`() {
        assertEquals(OverlayPlacement.Takeover, overlayPlacement(OverlayTier.Takeover, 100.dp, 1280.dp))
    }
}
