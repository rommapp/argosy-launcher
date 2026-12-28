package com.nendo.argosy.ui.screens.home.carousel

import com.nendo.argosy.ui.theme.generated.ComponentDefaults
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CarouselGeometryTest {

    private val tokens = ComponentDefaults.HomeCarousel
    private val wide = carousel(1280f, 720f)
    private val narrow = carousel(960f, 720f)

    private fun carousel(
        width: Float,
        height: Float,
        bottomInset: Float = 0f,
        showsData: Boolean = true,
        coverAspect: Float = 0.75f,
        overlayInset: Float = 0f
    ) = carouselGeometry(width, height, bottomInset, showsData, coverAspect, overlayInset)

    @Test
    fun `the section list keeps its width with no status pill`() {
        assertEquals(500f, carouselSectionWidth(500f, 20f, obstacleLeft = null, gap = 10f), 0.01f)
    }

    @Test
    fun `the section list ends a gap short of the status pill`() {
        assertEquals(370f, carouselSectionWidth(500f, 20f, obstacleLeft = 400f, gap = 10f), 0.01f)
    }

    @Test
    fun `a status pill past the section list leaves it whole`() {
        assertEquals(500f, carouselSectionWidth(500f, 20f, obstacleLeft = 900f, gap = 10f), 0.01f)
    }

    @Test
    fun `a status pill over the section start leaves no width`() {
        assertEquals(0f, carouselSectionWidth(500f, 20f, obstacleLeft = 15f, gap = 10f), 0.01f)
    }

    @Test
    fun `the covers keep the token sizes on the reference canvas`() {
        assertEquals(tokens.coverFocusedHeightDp.toFloat(), wide.focusedCoverHeight, 0.01f)
        assertEquals(tokens.coverRestingHeightDp.toFloat(), wide.restingCoverHeight, 0.01f)
        assertEquals(720f - tokens.coverFloorDp, wide.coverFloor, 0.01f)
    }

    @Test
    fun `4 by 3 keeps every height and gives up width only`() {
        assertEquals(wide.focusedCoverHeight, narrow.focusedCoverHeight, 0.01f)
        assertEquals(wide.restingCoverHeight, narrow.restingCoverHeight, 0.01f)
        assertEquals(wide.coverFloor, narrow.coverFloor, 0.01f)
        assertEquals(wide.dataTop, narrow.dataTop, 0.01f)
        assertEquals(wide.sectionTop, narrow.sectionTop, 0.01f)
        assertTrue(narrow.dataWidth < wide.dataWidth)
        assertTrue(narrow.sectionWidth < wide.sectionWidth)
    }

    @Test
    fun `the data column ends one edge margin short of the right side at both ratios`() {
        listOf(1280f to wide, 960f to narrow).forEach { (width, geometry) ->
            assertEquals(width - geometry.edge, geometry.dataLeft + geometry.dataWidth, 0.01f)
            assertEquals(width * tokens.dataWidthRatio, geometry.dataWidth + geometry.edge, 0.01f)
        }
    }

    @Test
    fun `a bottom inset lifts the cover floor by the same amount`() {
        val lifted = carousel(1280f, 720f, bottomInset = 48f)

        assertEquals(wide.coverFloor - 48f, lifted.coverFloor, 0.01f)
        assertEquals(wide.focusedCoverHeight, lifted.focusedCoverHeight, 0.01f)
    }

    @Test
    fun `a bar taller than the floor margin lifts the covers clear of it`() {
        val bar = tokens.coverFloorDp + 20f
        val cleared = carousel(1280f, 720f, overlayInset = bar)

        assertEquals(720f - bar - tokens.coverNavBarClearDp, cleared.coverFloor, 0.01f)
        assertEquals(wide.focusedCoverHeight, cleared.focusedCoverHeight, 0.01f)
    }

    @Test
    fun `a bar shorter than the floor margin, or none, leaves the covers where they rest`() {
        val low = carousel(1280f, 720f, overlayInset = 10f)
        val none = carousel(1280f, 720f, overlayInset = 0f)

        assertEquals(wide.coverFloor, low.coverFloor, 0.01f)
        assertEquals(wide.coverFloor, none.coverFloor, 0.01f)
    }

    @Test
    fun `a short surface shrinks the covers so they stay below the section list`() {
        val short = carousel(800f, 300f)

        assertTrue(short.focusedCoverHeight < tokens.coverFocusedHeightDp)
        assertTrue(short.coverRowTop >= short.sectionTop + short.sectionHeight)
    }

    private val bigScales = listOf(
        "4.5in 1280x960 Large" to (653f to 490f),
        "4.5in 1280x960 Extra Large" to (571f to 429f),
        "5in 1280x720 Large" to (791f to 444f),
        "5in 1280x720 Extra Large" to (692f to 389f),
        "3.92in 1240x1080 Large" to (536f to 467f),
        "3.92in 1240x1080 Extra Large" to (469f to 409f),
        "6in 1920x1080 Large" to (914f to 514f),
        "6in 1920x1080 Extra Large" to (800f to 450f)
    )

    @Test
    fun `at Large and Extra Large the title has room for three lines beside the focused cover`() {
        bigScales.forEach { (name, size) ->
            listOf(0.667f, 0.75f, 1f).forEach { aspect ->
                val geometry = carousel(size.first, size.second, coverAspect = aspect)
                val coverRight = geometry.edge + geometry.focusedCoverHeight * aspect
                val room = geometry.coverFloor - geometry.restingCoverHeight - geometry.dataTop - tokens.blockGapDp

                assertTrue("$name at $aspect starts clear of the cover", geometry.dataLeft >= coverRight)
                assertTrue("$name at $aspect is ${geometry.dataWidth} wide", geometry.dataWidth >= 165f)
                assertTrue("$name at $aspect has $room tall", room >= 28f * 3)
            }
        }
    }

    @Test
    fun `at Default the layout is the reference one on every screen with all scales`() {
        listOf(914f to 686f, 1107f to 622f, 751f to 654f, 1280f to 720f).forEach { (width, height) ->
            val geometry = carousel(width, height)

            assertFalse("$width x $height", homeTitleComesFirst(width, height))
            assertEquals(tokens.dataTopDp.toFloat(), geometry.dataTop, 0f)
            assertEquals(width * tokens.dataWidthRatio - tokens.edgeDp, geometry.dataWidth, 0.01f)
            assertEquals(wide.restingScale, geometry.restingScale, 0.001f)
        }
    }

    @Test
    fun `the control screen drops the data column and grows the covers`() {
        val control = carousel(1280f, 720f, showsData = false)

        assertFalse(control.showsData)
        assertEquals(0f, control.dataWidth, 0f)
        assertTrue(control.focusedCoverHeight > wide.focusedCoverHeight)
        assertEquals(720f * tokens.controlCoverHeightRatio, control.focusedCoverHeight, 0.01f)
        assertTrue(control.nameLineBottom > 0f)
        assertEquals(0f, wide.nameLineBottom, 0f)
    }

    @Test
    fun `the focused cover sits on the left edge whichever index holds focus`() {
        listOf(0, 3, 17).forEach { focused ->
            assertEquals(40f, carouselCoverLeft(focused, focused, 40f, 192f, 119f, 14f), 0f)
        }
    }

    @Test
    fun `later covers start past the focused width at the resting pitch`() {
        assertEquals(40f + 192f + 14f, carouselCoverLeft(4, 3, 40f, 192f, 119f, 14f), 0.01f)
        assertEquals(40f + 192f + 14f + 119f + 14f, carouselCoverLeft(5, 3, 40f, 192f, 119f, 14f), 0.01f)
    }

    @Test
    fun `earlier covers run off past the left edge`() {
        assertEquals(40f - 133f, carouselCoverLeft(2, 3, 40f, 192f, 119f, 14f), 0.01f)
        assertTrue(carouselCoverLeft(0, 3, 40f, 192f, 119f, 14f) < 0f)
    }

    @Test
    fun `the push is what separates a slot at the resting pitch from the drawn position`() {
        val focused = 3
        (focused..focused + 4).forEach { index ->
            val slot = 40f + (index - focused) * 133f
            val push = carouselNeighbourPush(index, focused, 192f, 119f)

            assertEquals(carouselCoverLeft(index, focused, 40f, 192f, 119f, 14f), slot + push, 0.01f)
        }
        assertEquals(0f, carouselNeighbourPush(2, focused, 192f, 119f), 0f)
    }

    @Test
    fun `covers before the focused one are gone and later ones rest dimmed`() {
        assertEquals(1f, carouselCoverAlpha(3, 3), 0f)
        assertEquals(0f, carouselCoverAlpha(2, 3), 0f)
        assertEquals(tokens.coverRestingAlpha, carouselCoverAlpha(4, 3), 0f)
    }

    @Test
    fun `a short move scrolls by steps and a long one jumps`() {
        assertEquals(1, carouselScrollSteps(firstVisibleIndex = 3, target = 4))
        assertEquals(-2, carouselScrollSteps(firstVisibleIndex = 3, target = 1))
        assertEquals(0, carouselScrollSteps(firstVisibleIndex = 3, target = 3))
        assertNull(carouselScrollSteps(firstVisibleIndex = 0, target = tokens.coverMaxAnimatedSteps + 1))
    }

    @Test
    fun `a drag to the left steps to later covers one pitch at a time`() {
        assertEquals(0, carouselDragSteps(dragged = -100f, pitch = 133f))
        assertEquals(1, carouselDragSteps(dragged = -140f, pitch = 133f))
        assertEquals(2, carouselDragSteps(dragged = -270f, pitch = 133f))
        assertEquals(-1, carouselDragSteps(dragged = 140f, pitch = 133f))
        assertEquals(0, carouselDragSteps(dragged = -140f, pitch = 0f))
    }
}
