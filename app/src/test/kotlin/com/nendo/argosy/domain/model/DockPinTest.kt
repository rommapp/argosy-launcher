package com.nendo.argosy.domain.model

import org.junit.Assert.assertEquals
import org.junit.Test

class DockPinTest {

    @Test
    fun `the control pin keeps the dock on the control screen`() {
        assertEquals(DockPlacement.CONTROL, DockPin.CONTROL.placement(presentationUp = true, hasPresentationScreen = true))
        assertEquals(DockPlacement.CONTROL, DockPin.CONTROL.placement(presentationUp = true, hasPresentationScreen = false))
    }

    @Test
    fun `the presentation pin draws there while the presentation surface is up`() {
        assertEquals(
            DockPlacement.PRESENTATION,
            DockPin.PRESENTATION.placement(presentationUp = true, hasPresentationScreen = true)
        )
    }

    @Test
    fun `no screen draws the dock while the presentation surface is down`() {
        DockPin.entries.forEach { pin ->
            listOf(true, false).forEach { hasScreen ->
                assertEquals(DockPlacement.HIDDEN, pin.placement(presentationUp = false, hasPresentationScreen = hasScreen))
            }
        }
    }

    @Test
    fun `the presentation pin falls back to the control screen with no presentation screen`() {
        assertEquals(
            DockPlacement.CONTROL,
            DockPin.PRESENTATION.placement(presentationUp = true, hasPresentationScreen = false)
        )
    }

    @Test
    fun `every pin survives its token`() {
        DockPin.entries.forEach { pin -> assertEquals(pin, DockPin.fromToken(pin.token)) }
    }

    @Test
    fun `an unreadable token reads as the control pin`() {
        assertEquals(DockPin.CONTROL, DockPin.fromToken(null))
        assertEquals(DockPin.CONTROL, DockPin.fromToken(""))
        assertEquals(DockPin.CONTROL, DockPin.fromToken("screen:local:top"))
    }
}
