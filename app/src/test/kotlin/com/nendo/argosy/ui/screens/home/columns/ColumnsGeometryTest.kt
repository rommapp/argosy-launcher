package com.nendo.argosy.ui.screens.home.columns

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ColumnsGeometryTest {

    private val wide = columnsGeometry(WIDE_WIDTH)

    @Test
    fun `a 16 by 9 canvas keeps the drawn widths`() {
        assertEquals(692f, wide.focusedWidth, EPSILON)
        assertEquals(115f, wide.columnWidth, EPSILON)
        assertEquals(10f, wide.gap, EPSILON)
    }

    @Test
    fun `a 4 by 3 canvas caps the focused window at its share and keeps side columns whole`() {
        val narrow = columnsGeometry(FOUR_BY_THREE_WIDTH)

        assertEquals(FOUR_BY_THREE_WIDTH * 0.6f, narrow.focusedWidth, EPSILON)
        assertEquals(wide.columnWidth, narrow.columnWidth, EPSILON)
        assertEquals(7, wide.slotCount)
        assertEquals(5, narrow.slotCount)
    }

    @Test
    fun `side columns shrink only once the focused window falls below the shrink width`() {
        val atShrink = columnsGeometry(461f / 0.6f)
        val phone = columnsGeometry(400f)

        assertEquals(115f, atShrink.columnWidth, EPSILON)
        assertEquals(240f, phone.focusedWidth, EPSILON)
        assertEquals(phone.focusedWidth * 115f / 461f, phone.columnWidth, EPSILON)
        assertTrue(phone.slotCount >= 3)
    }

    @Test
    fun `the focused window is centred on the surface`() {
        val start = wide.startOf(0f)

        assertEquals((WIDE_WIDTH - wide.focusedWidth) / 2f, start, EPSILON)
        assertEquals(WIDE_WIDTH / 2f, start + wide.widthAt(0f) / 2f, EPSILON)
    }

    @Test
    fun `neighbours sit one gap from the focused window on both sides`() {
        val before = wide.startOf(-1f) + wide.widthAt(-1f)
        val after = wide.startOf(1f)

        assertEquals(wide.startOf(0f) - wide.gap, before, EPSILON)
        assertEquals(wide.startOf(0f) + wide.focusedWidth + wide.gap, after, EPSILON)
    }

    @Test
    fun `columns further out step by a side width and a gap`() {
        assertEquals(wide.columnWidth + wide.gap, wide.startOf(3f) - wide.startOf(2f), EPSILON)
        assertEquals(wide.columnWidth + wide.gap, wide.startOf(-2f) - wide.startOf(-3f), EPSILON)
    }

    @Test
    fun `a column grows from side width to focused width as it nears the centre`() {
        assertEquals(wide.columnWidth, wide.widthAt(1f), EPSILON)
        assertEquals(wide.columnWidth, wide.widthAt(-2.5f), EPSILON)
        assertEquals((wide.columnWidth + wide.focusedWidth) / 2f, wide.widthAt(0.5f), EPSILON)
        assertEquals((wide.columnWidth + wide.focusedWidth) / 2f, wide.widthAt(-0.5f), EPSILON)
        assertEquals(wide.focusedWidth, wide.widthAt(0f), EPSILON)
    }

    @Test
    fun `two columns trading focus never overlap`() {
        (0..STEPS).map { it / STEPS.toFloat() }.forEach { travelled ->
            val leavingEnd = wide.startOf(-travelled) + wide.widthAt(-travelled)
            val arrivingStart = wide.startOf(1f - travelled)
            assertEquals("gap at $travelled", wide.gap, arrivingStart - leavingEnd, EPSILON)
        }
    }

    @Test
    fun `the focused window does not travel while it opens`() {
        assertEquals(0f, wide.pushTravel(0), EPSILON)
    }

    @Test
    fun `the column before the focused one ends one gap past the leading edge`() {
        val end = wide.startOf(-1f) + wide.widthAt(-1f) + wide.pushTravel(-1)

        assertEquals(-wide.gap, end, EPSILON)
    }

    @Test
    fun `the column after the focused one starts one gap past the trailing edge`() {
        val start = wide.startOf(1f) + wide.pushTravel(1)

        assertEquals(WIDE_WIDTH + wide.gap, start, EPSILON)
    }

    @Test
    fun `columns further out travel with their neighbour`() {
        assertEquals(wide.pushTravel(-1), wide.pushTravel(-3), EPSILON)
        assertEquals(wide.pushTravel(1), wide.pushTravel(3), EPSILON)
    }

    @Test
    fun `the opened window runs from its slot to the whole surface`() {
        assertEquals(wide.focusedWidth, wide.openWidth(0f), EPSILON)
        assertEquals(wide.startOf(0f), wide.openStart(0f), EPSILON)
        assertEquals(WIDE_WIDTH, wide.openWidth(1f), EPSILON)
        assertEquals(0f, wide.openStart(1f), EPSILON)
    }

    @Test
    fun `the opening window stays centred`() {
        (0..STEPS).map { it / STEPS.toFloat() }.forEach { open ->
            assertEquals("centre at $open", WIDE_WIDTH / 2f, wide.openStart(open) + wide.openWidth(open) / 2f, EPSILON)
        }
    }

    @Test
    fun `art exactly as wide as the screen sits on it once focused`() {
        assertEquals(0f, artLeft(imageWidth = WIDE_WIDTH, narrowBias = -1f, wideBias = 1f, progress = 1f), EPSILON)
    }

    @Test
    fun `centred art stays centred at every width`() {
        listOf(0f, 0.5f, 1f).forEach { progress ->
            assertEquals(
                (WIDE_WIDTH - ULTRAWIDE_ART) / 2f,
                artLeft(imageWidth = ULTRAWIDE_ART, narrowBias = 0f, wideBias = 0f, progress = progress),
                EPSILON
            )
        }
    }

    @Test
    fun `a side column centres the subject framed for it`() {
        val window = HEIGHT * NARROW_ASPECT
        val leading = artLeft(imageWidth = ULTRAWIDE_ART, narrowBias = -1f, wideBias = 0f, progress = 0f)
        val trailing = artLeft(imageWidth = ULTRAWIDE_ART, narrowBias = 1f, wideBias = 0f, progress = 0f)

        assertEquals(WIDE_WIDTH / 2f - window / 2f, leading, EPSILON)
        assertEquals(WIDE_WIDTH / 2f - (ULTRAWIDE_ART - window / 2f), trailing, EPSILON)
    }

    @Test
    fun `focused art moves toward its subject only as far as it still covers the screen`() {
        val leading = artLeft(imageWidth = ULTRAWIDE_ART, narrowBias = 0f, wideBias = -1f, progress = 1f)
        val trailing = artLeft(imageWidth = ULTRAWIDE_ART, narrowBias = 0f, wideBias = 1f, progress = 1f)

        assertEquals(0f, leading, EPSILON)
        assertEquals(WIDE_WIDTH - ULTRAWIDE_ART, trailing, EPSILON)
    }

    @Test
    fun `the window never shows past the art while a column grows`() {
        listOf(-1f, 0f, 1f).forEach { narrowBias ->
            listOf(-1f, 0f, 1f).forEach { wideBias ->
                (0..STEPS).map { it / STEPS.toFloat() }.forEach { progress ->
                    val left = artLeft(ULTRAWIDE_ART, narrowBias, wideBias, progress)
                    val half = (wide.columnWidth + (wide.focusedWidth - wide.columnWidth) * progress) / 2f
                    val label = "narrow $narrowBias wide $wideBias at $progress"
                    assertTrue(label, left <= WIDE_WIDTH / 2f - half + EPSILON)
                    assertTrue(label, left + ULTRAWIDE_ART >= WIDE_WIDTH / 2f + half - EPSILON)
                }
            }
        }
    }

    @Test
    fun `art shifted toward its subject ends centred once the window fills the screen`() {
        val centered = (WIDE_WIDTH - ULTRAWIDE_ART) / 2f
        listOf(-1f, 0f, 1f).forEach { wideBias ->
            val framed = artLeft(ULTRAWIDE_ART, narrowBias = 0f, wideBias = wideBias, progress = 1f)

            assertEquals(framed, heroArtLeftOpening(framed, ULTRAWIDE_ART, WIDE_WIDTH, open = 0f), EPSILON)
            assertEquals(centered, heroArtLeftOpening(framed, ULTRAWIDE_ART, WIDE_WIDTH, open = 1f), EPSILON)
        }
    }

    @Test
    fun `opening art covers the screen the whole way to centre`() {
        listOf(-1f, 1f).forEach { wideBias ->
            val framed = artLeft(ULTRAWIDE_ART, narrowBias = 0f, wideBias = wideBias, progress = 1f)
            (0..STEPS).map { it / STEPS.toFloat() }.forEach { open ->
                val left = heroArtLeftOpening(framed, ULTRAWIDE_ART, WIDE_WIDTH, open)
                assertTrue("wide $wideBias at $open", left <= EPSILON)
                assertTrue("wide $wideBias at $open", left + ULTRAWIDE_ART >= WIDE_WIDTH - EPSILON)
            }
        }
    }

    @Test
    fun `art the player placed reaches its edges without uncovering the window, open or not`() {
        listOf(-1f, 0f, 1f).forEach { bias ->
            val framed = placedArtLeft(WIDE_WIDTH, HEIGHT, WIDE_WIDTH, WIDE_ASPECT, bias)
            val window = minOf(HEIGHT * WIDE_ASPECT, WIDE_WIDTH)
            assertEquals(-bias * (WIDE_WIDTH - window) / 2f, framed, EPSILON)
            (0..STEPS).map { it / STEPS.toFloat() }.forEach { open ->
                val half = (window + (WIDE_WIDTH - window) * open) / 2f
                val left = heroArtLeftOpening(framed, WIDE_WIDTH, WIDE_WIDTH, open)
                assertTrue("bias $bias at $open", left <= WIDE_WIDTH / 2f - half + EPSILON)
                assertTrue("bias $bias at $open", left + WIDE_WIDTH >= WIDE_WIDTH / 2f + half - EPSILON)
            }
        }
    }

    @Test
    fun `row marks show for two games up to the mark limit`() {
        assertFalse(showsRowMarks(0))
        assertFalse(showsRowMarks(1))
        assertTrue(showsRowMarks(2))
        assertTrue(showsRowMarks(10))
        assertFalse(showsRowMarks(11))
    }

    private fun artLeft(imageWidth: Float, narrowBias: Float, wideBias: Float, progress: Float): Float = heroArtLeft(
        imageWidth = imageWidth,
        imageHeight = HEIGHT,
        boxWidth = WIDE_WIDTH,
        narrowAspect = NARROW_ASPECT,
        wideAspect = WIDE_ASPECT,
        narrowBias = narrowBias,
        wideBias = wideBias,
        widthProgress = progress
    )

    @Test
    fun `the band drops its play data where the title would be squeezed`() {
        listOf(571f to 429f, 692f to 389f, 536f to 467f, 469f to 409f, 653f to 490f).forEach { (width, height) ->
            assertNull("$width x $height", bandPlayWidth(width, height))
        }
        listOf(914f to 514f, 800f to 450f, 791f to 444f).forEach { (width, height) ->
            assertNotNull("$width x $height", bandPlayWidth(width, height))
        }
    }

    @Test
    fun `at Default the band keeps its play data on every screen with all scales`() {
        listOf(914f to 686f, 1107f to 622f, 751f to 654f, 1280f to 720f).forEach { (width, height) ->
            assertEquals(width * 0.33f, bandPlayWidth(width, height)!!, EPSILON)
        }
    }

    private companion object {
        const val EPSILON = 0.01f
        const val STEPS = 20
        const val WIDE_WIDTH = 1280f
        const val FOUR_BY_THREE_WIDTH = 960f
        const val HEIGHT = 720f
        const val ULTRAWIDE_ART = 1920f
        const val NARROW_ASPECT = 115f / 720f
        const val WIDE_ASPECT = 461f / 720f
    }
}
