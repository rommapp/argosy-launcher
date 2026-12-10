package com.nendo.argosy.ui.components.recap

import androidx.compose.ui.graphics.Color
import com.nendo.argosy.ui.theme.generated.ComponentDefaults
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RecapLayoutTest {

    private val shortEdge = ComponentDefaults.UnlockRecap.shortHeightDp.toFloat()

    @Test
    fun `heights below the short edge are short`() {
        assertTrue(RecapLayout.isShort(shortEdge - 1f))
        assertTrue(RecapLayout.isShort(360f))
    }

    @Test
    fun `the short edge itself and above are not short`() {
        assertFalse(RecapLayout.isShort(shortEdge))
        assertFalse(RecapLayout.isShort(1080f))
    }

    @Test
    fun `a row that fits exactly stays static`() {
        assertTrue(RecapLayout.unlockRowFits(count = 3, tileDp = 80f, gapDp = 16f, widthDp = 272f))
    }

    @Test
    fun `a row one dp too wide overflows`() {
        assertFalse(RecapLayout.unlockRowFits(count = 3, tileDp = 80f, gapDp = 16f, widthDp = 271f))
    }

    @Test
    fun `a single tile and an empty row always fit`() {
        assertTrue(RecapLayout.unlockRowFits(count = 1, tileDp = 80f, gapDp = 16f, widthDp = 80f))
        assertTrue(RecapLayout.unlockRowFits(count = 0, tileDp = 80f, gapDp = 16f, widthDp = 0f))
    }

    @Test
    fun `smaller tiles let more of a row fit`() {
        assertFalse(RecapLayout.unlockRowFits(count = 6, tileDp = 80f, gapDp = 16f, widthDp = 520f))
        assertTrue(RecapLayout.unlockRowFits(count = 6, tileDp = 64f, gapDp = 16f, widthDp = 520f))
    }

    @Test
    fun `a body scroll moves by whole steps in its direction`() {
        assertEquals(300, RecapLayout.bodyScrollTarget(from = 0, direction = 1, steps = 2, stepPx = 150f, maxValue = 1000))
        assertEquals(350, RecapLayout.bodyScrollTarget(from = 500, direction = -1, steps = 1, stepPx = 150f, maxValue = 1000))
    }

    @Test
    fun `a body scroll stops at either end`() {
        assertEquals(1000, RecapLayout.bodyScrollTarget(from = 950, direction = 1, steps = 1, stepPx = 150f, maxValue = 1000))
        assertEquals(0, RecapLayout.bodyScrollTarget(from = 50, direction = -1, steps = 1, stepPx = 150f, maxValue = 1000))
    }

    @Test
    fun `at 16 by 9 the two top lists split the card evenly`() {
        assertEquals(0.5f, RecapLayout.topGamesShare(narrow = false, narrowShare = 0.46f), 0f)
    }

    @Test
    fun `at 4 by 3 top games gives width to the unlock rows and neither list collapses`() {
        assertEquals(0.46f, RecapLayout.topGamesShare(narrow = true, narrowShare = 0.46f), 0f)
        assertEquals(0.25f, RecapLayout.topGamesShare(narrow = true, narrowShare = 0f), 0f)
        assertEquals(0.75f, RecapLayout.topGamesShare(narrow = true, narrowShare = 1f), 0f)
    }

    @Test
    fun `an award line colours its kind wherever the language puts it`() {
        val line = recapAwardsLine(
            listOf(
                RecapAwardLine(text = "Mastered Metroid Fusion", kind = "Mastered", color = Color.Red),
                RecapAwardLine(text = "Metroid Fusion: Beaten", kind = "Beaten", color = Color.Blue)
            ),
            separator = " | "
        )

        assertEquals("Mastered Metroid Fusion | Metroid Fusion: Beaten", line.text)
        assertEquals(listOf(0 to 8, 42 to 48), line.spanStyles.map { it.start to it.end })
        assertEquals(listOf(Color.Red, Color.Blue), line.spanStyles.map { it.item.color })
    }

    @Test
    fun `an award whose kind is not in its text is written plain`() {
        val line = recapAwardsLine(
            listOf(RecapAwardLine(text = "Metroid Fusion", kind = "Mastered", color = Color.Red)),
            separator = " | "
        )

        assertEquals("Metroid Fusion", line.text)
        assertTrue(line.spanStyles.isEmpty())
    }

    @Test
    fun `a body that cannot scroll stays at the top`() {
        assertEquals(0, RecapLayout.bodyScrollTarget(from = 0, direction = 1, steps = 3, stepPx = 150f, maxValue = 0))
    }
}
