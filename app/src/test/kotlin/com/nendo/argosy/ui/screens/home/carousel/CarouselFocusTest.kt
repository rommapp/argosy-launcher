package com.nendo.argosy.ui.screens.home.carousel

import com.nendo.argosy.data.preferences.MenuWrapMode
import com.nendo.argosy.ui.input.InputDispatcher
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test

class CarouselFocusTest {

    @After
    fun clearRepeat() {
        InputDispatcher.currentIsRepeat = false
    }

    private fun step(from: CarouselRowTarget, delta: Int, dock: Boolean, wrap: MenuWrapMode) =
        carouselRowStep(from, delta, dockDrawn = dock, wrapMode = wrap)

    @Test
    fun `up from the covers lands on the section list and down returns under every wrap mode`() {
        MenuWrapMode.entries.forEach { wrap ->
            assertEquals(CarouselRowTarget.SECTIONS, step(CarouselRowTarget.COVERS, -1, dock = false, wrap = wrap))
            assertEquals(CarouselRowTarget.COVERS, step(CarouselRowTarget.SECTIONS, 1, dock = false, wrap = wrap))
        }
    }

    @Test
    fun `with looping off both ends stop`() {
        assertEquals(CarouselRowTarget.NONE, step(CarouselRowTarget.SECTIONS, -1, dock = false, wrap = MenuWrapMode.OFF))
        assertEquals(CarouselRowTarget.NONE, step(CarouselRowTarget.COVERS, 1, dock = false, wrap = MenuWrapMode.OFF))
    }

    @Test
    fun `with looping on down from the covers lands on the section list and up from it on the covers`() {
        assertEquals(CarouselRowTarget.SECTIONS, step(CarouselRowTarget.COVERS, 1, dock = false, wrap = MenuWrapMode.AUTO))
        assertEquals(CarouselRowTarget.COVERS, step(CarouselRowTarget.SECTIONS, -1, dock = false, wrap = MenuWrapMode.AUTO))
    }

    @Test
    fun `a held direction stops at the end where a fresh press loops`() {
        assertEquals(
            CarouselRowTarget.SECTIONS,
            step(CarouselRowTarget.COVERS, 1, dock = false, wrap = MenuWrapMode.HARD_STOP)
        )

        InputDispatcher.currentIsRepeat = true

        assertEquals(
            CarouselRowTarget.NONE,
            step(CarouselRowTarget.COVERS, 1, dock = false, wrap = MenuWrapMode.HARD_STOP)
        )
    }

    @Test
    fun `a drawn dock is the row under the covers and nothing is skipped on the way round`() {
        val wrap = MenuWrapMode.AUTO

        assertEquals(CarouselRowTarget.DOCK, step(CarouselRowTarget.COVERS, 1, dock = true, wrap = wrap))
        assertEquals(CarouselRowTarget.SECTIONS, step(CarouselRowTarget.DOCK, 1, dock = true, wrap = wrap))
        assertEquals(CarouselRowTarget.DOCK, step(CarouselRowTarget.SECTIONS, -1, dock = true, wrap = wrap))
        assertEquals(CarouselRowTarget.COVERS, step(CarouselRowTarget.DOCK, -1, dock = true, wrap = wrap))
    }

    @Test
    fun `the dock ends the rows when looping is off`() {
        assertEquals(CarouselRowTarget.NONE, step(CarouselRowTarget.DOCK, 1, dock = true, wrap = MenuWrapMode.OFF))
    }

    @Test
    fun `a dock that is not drawn is not a row and no move goes nowhere`() {
        assertEquals(CarouselRowTarget.NONE, step(CarouselRowTarget.DOCK, -1, dock = false, wrap = MenuWrapMode.AUTO))
        assertEquals(CarouselRowTarget.NONE, step(CarouselRowTarget.COVERS, 0, dock = false, wrap = MenuWrapMode.AUTO))
    }
}
