package com.nendo.argosy.ui.components

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

private const val NARROW_TILE = 600f
private const val WIDE_TILE = 1600f
private const val SQUARE_TILE = 200f
private const val CARD = 150f
private const val SLIVER = 15f
private const val TEXT_RESERVE = 384f
private const val EXIT_SLIDE = 0.5f
private const val GAMES = 30
private const val CARDS = GAMES + 1
private const val LAST = CARDS - 1
private const val EPSILON = 0.01f

class LibraryStackLayoutTest {

    private val spec = LibraryStackSpec(
        sliver = SLIVER,
        textReserve = TEXT_RESERVE,
        pileSlivers = 3,
        fanSlivers = 5,
        fanMaxCoverRatio = 2.2f
    )

    private fun geometry(tile: Float, card: Float = CARD) = libraryStackGeometry(tile, card, spec)

    private fun placed(focus: Int, tile: Float = NARROW_TILE, cards: Int = CARDS) =
        libraryStackPlacements(focus, cards, geometry(tile), EXIT_SLIDE)

    private fun List<LibraryStackPlacement>.front() = single { it.depth == 0 }

    private fun List<LibraryStackPlacement>.visible() = filter { it.alpha > 0f }

    @Test
    fun `a stack has one card past its games and none when it has no games`() {
        assertEquals(0, libraryStackCardCount(0))
        assertEquals(6, libraryStackCardCount(5))
    }

    @Test
    fun `an index is clamped to the cards, never wrapped`() {
        assertEquals(0, clampLibraryStackIndex(-1, 6))
        assertEquals(5, clampLibraryStackIndex(6, 6))
        assertEquals(3, clampLibraryStackIndex(3, 6))
        assertEquals(0, clampLibraryStackIndex(4, 0))
    }

    @Test
    fun `a jump moves a full span in the direction pressed`() {
        assertEquals(15, libraryStackJumpTarget(5, 1, CARDS, span = 10))
        assertEquals(5, libraryStackJumpTarget(15, -1, CARDS, span = 10))
        assertEquals(15, libraryStackJumpTarget(5, 3, CARDS, span = 10))
    }

    @Test
    fun `a jump stops at the first card and at the trailing card`() {
        assertEquals(0, libraryStackJumpTarget(4, -1, CARDS, span = 10))
        assertEquals(LAST, libraryStackJumpTarget(LAST - 3, 1, CARDS, span = 10))
        assertEquals(LAST, libraryStackJumpTarget(LAST, 1, CARDS, span = 10))
        assertEquals(0, libraryStackJumpTarget(0, -1, CARDS, span = 10))
    }

    @Test
    fun `a jump on an empty stack or without a direction stays put`() {
        assertEquals(0, libraryStackJumpTarget(3, 1, 0, span = 10))
        assertEquals(7, libraryStackJumpTarget(7, 0, CARDS, span = 10))
    }

    @Test
    fun `the drawn stack walks one card at a time toward its target, either way`() {
        assertEquals(4, libraryStackStepToward(3, 13))
        assertEquals(12, libraryStackStepToward(13, 3))
        assertEquals(5, libraryStackStepToward(5, 5))
        val walk = generateSequence(0) { shown -> libraryStackStepToward(shown, 10).takeIf { shown != 10 } }.toList()
        assertEquals((0..10).toList(), walk)
    }

    @Test
    fun `the front game is the game at the position, and none on the trailing card`() {
        val ids = listOf(5L, 6L)
        assertEquals(6L, libraryStackFrontGameId(ids, 1))
        assertNull(libraryStackFrontGameId(ids, 2))
        assertNull(libraryStackFrontGameId(ids, 9))
        assertNull(libraryStackFrontGameId(emptyList(), 0))
    }

    @Test
    fun `a cover takes the full tile height in the box art shape`() {
        val card = libraryStackCardSize(NARROW_TILE, 240f, 0.75f)
        assertEquals(240f, card.height, EPSILON)
        assertEquals(180f, card.width, EPSILON)
    }

    @Test
    fun `a cover too wide for a narrow tile is narrowed to it, keeping its shape`() {
        val card = libraryStackCardSize(150f, 300f, 0.75f)
        assertEquals(150f, card.width, EPSILON)
        assertEquals(200f, card.height, EPSILON)
    }

    @Test
    fun `the current cover is centred wherever focus is`() {
        listOf(0, 1, 15, LAST - 1, LAST).forEach { focus ->
            assertEquals(NARROW_TILE / 2f, placed(focus).front().centerX, EPSILON)
        }
    }

    @Test
    fun `earlier covers pile against the left edge and later ones against the right`() {
        val shown = placed(15).visible()
        assertEquals(CARD / 2f, shown.minOf { it.centerX }, EPSILON)
        assertEquals(NARROW_TILE - CARD / 2f, shown.maxOf { it.centerX }, EPSILON)
        assertTrue(shown.filter { it.index < 15 }.all { it.centerX < NARROW_TILE / 2f })
        assertTrue(shown.filter { it.index > 15 }.all { it.centerX > NARROW_TILE / 2f })
    }

    @Test
    fun `a pile shows its nearest cover and one sliver for each cover behind it`() {
        val earlier = placed(15).visible().filter { it.index < 15 }.sortedByDescending { it.index }
        assertEquals(listOf(14, 13, 12, 11), earlier.map { it.index })
        earlier.zipWithNext().forEach { (near, far) ->
            assertEquals(SLIVER, near.centerX - far.centerX, EPSILON)
        }
        assertEquals(3 * SLIVER + CARD / 2f, earlier.first().centerX, EPSILON)
    }

    @Test
    fun `a pile is the same width for a short list and a long one`() {
        val short = placed(5, cards = 11).visible()
        val long = placed(250, cards = 501).visible()
        assertEquals(short.minOf { it.centerX }, long.minOf { it.centerX }, EPSILON)
        assertEquals(short.maxOf { it.centerX }, long.maxOf { it.centerX }, EPSILON)
        assertEquals(short.size, long.size)
    }

    @Test
    fun `the first cover has no earlier pile and the trailing card no later one`() {
        assertTrue(placed(0).none { it.index < 0 })
        assertTrue(placed(0).all { it.centerX >= NARROW_TILE / 2f - EPSILON })
        assertTrue(placed(LAST).none { it.index > LAST })
        assertTrue(placed(LAST).all { it.centerX <= NARROW_TILE / 2f + EPSILON })
    }

    @Test
    fun `the cover past a full pile is transparent and a little farther out`() {
        val placements = placed(15)
        val leavingLeft = placements.single { it.index == 10 }
        val leavingRight = placements.single { it.index == 20 }
        assertEquals(0f, leavingLeft.alpha, EPSILON)
        assertEquals(0f, leavingRight.alpha, EPSILON)
        assertEquals(CARD / 2f - SLIVER * 0.5f, leavingLeft.centerX, EPSILON)
        assertEquals(NARROW_TILE - CARD / 2f + SLIVER * 0.5f, leavingRight.centerX, EPSILON)
        assertEquals((10..20).toList(), placements.map { it.index })
    }

    @Test
    fun `every visible cover is opaque and nearer covers sit in front`() {
        val placements = placed(15)
        placements.visible().forEach { assertEquals(1f, it.alpha, EPSILON) }
        placements.forEach { assertEquals(kotlin.math.abs(it.index - 15), it.depth) }
    }

    @Test
    fun `a row without width to spare keeps tight piles`() {
        val tight = geometry(NARROW_TILE)
        assertEquals(3, tight.slivers)
        assertEquals(SLIVER, tight.sliver, EPSILON)
    }

    @Test
    fun `a wide row fans each pile to five covers, capped by the cover width`() {
        val fanned = geometry(WIDE_TILE)
        assertEquals(5, fanned.slivers)
        assertEquals(CARD * 2.2f, fanned.pileDepth, EPSILON)
        val middling = geometry(1200f)
        assertEquals(5, middling.slivers)
        assertEquals((1200f - 3f * CARD - TEXT_RESERVE) / 2f, middling.pileDepth, EPSILON)
    }

    @Test
    fun `a square row tucks its piles behind the current cover`() {
        val square = geometry(SQUARE_TILE)
        assertEquals((SQUARE_TILE - CARD) / 2f, square.pileDepth, EPSILON)
        assertEquals(0f, square.gapWidth, EPSILON)
        val shown = libraryStackPlacements(5, CARDS, square, EXIT_SLIDE).visible()
        assertEquals(CARD / 2f, shown.minOf { it.centerX }, EPSILON)
        assertEquals(SQUARE_TILE - CARD / 2f, shown.maxOf { it.centerX }, EPSILON)
    }

    @Test
    fun `the gap is the clear width between a pile and the current cover`() {
        val fanned = geometry(WIDE_TILE)
        val expected = (WIDE_TILE - CARD) / 2f - CARD * 2.2f - CARD
        assertEquals(expected, fanned.gapWidth, EPSILON)
        assertEquals(TEXT_RESERVE / 2f, geometry(1200f).gapWidth, EPSILON)
    }

    @Test
    fun `gap text needs its width, names before facts`() {
        assertEquals(LibraryStackText.NONE, libraryStackText(63f, namesMin = 64f, factsMin = 154f))
        assertEquals(LibraryStackText.NAMES, libraryStackText(64f, namesMin = 64f, factsMin = 154f))
        assertEquals(LibraryStackText.NAMES, libraryStackText(153f, namesMin = 64f, factsMin = 154f))
        assertEquals(LibraryStackText.FACTS, libraryStackText(154f, namesMin = 64f, factsMin = 154f))
    }

    @Test
    fun `a gap narrower than its widest line shows no text`() {
        assertEquals(
            LibraryStackText.NONE,
            libraryStackText(70f, namesMin = 64f, factsMin = 154f, namesLine = 71f, factsLine = 86f)
        )
        assertEquals(
            LibraryStackText.NAMES,
            libraryStackText(71f, namesMin = 64f, factsMin = 154f, namesLine = 71f, factsLine = 86f)
        )
    }

    @Test
    fun `a line narrower than the floor leaves the floor in charge`() {
        assertEquals(
            LibraryStackText.NONE,
            libraryStackText(63f, namesMin = 64f, factsMin = 154f, namesLine = 40f, factsLine = 55f)
        )
        assertEquals(
            LibraryStackText.FACTS,
            libraryStackText(154f, namesMin = 64f, factsMin = 154f, namesLine = 40f, factsLine = 55f)
        )
    }

    @Test
    fun `a gap wide enough for facts but not their widest line falls back to names`() {
        assertEquals(
            LibraryStackText.NAMES,
            libraryStackText(160f, namesMin = 64f, factsMin = 154f, namesLine = 150f, factsLine = 165f)
        )
        assertEquals(
            LibraryStackText.FACTS,
            libraryStackText(165f, namesMin = 64f, factsMin = 154f, namesLine = 150f, factsLine = 165f)
        )
        assertEquals(
            LibraryStackText.NONE,
            libraryStackText(160f, namesMin = 64f, factsMin = 154f, namesLine = 161f, factsLine = 176f)
        )
    }

    @Test
    fun `a wider gap never shows less text`() {
        val forms = (0..400).map { width ->
            libraryStackText(width.toFloat(), namesMin = 64f, factsMin = 154f, namesLine = 90f, factsLine = 170f)
        }
        forms.zipWithNext().forEach { (narrower, wider) -> assertTrue(wider.ordinal >= narrower.ordinal) }
    }

    @Test
    fun `an out of range focus is clamped to the last card`() {
        assertEquals(4, placed(99, cards = 5).front().index)
    }

    @Test
    fun `no cards places nothing`() {
        assertTrue(placed(0, cards = 0).isEmpty())
    }

    @Test
    fun `the cover window spans what a pile can draw plus the margin, clipped to the list`() {
        val ids = (0L until 100L).toList()
        assertEquals((40L..60L).toList(), libraryStackWindow(ids, 50, pileReach = 7, margin = 3))
        assertEquals((0L..10L).toList(), libraryStackWindow(ids, 0, pileReach = 7, margin = 3))
        assertEquals((89L..99L).toList(), libraryStackWindow(ids, 99, pileReach = 7, margin = 3))
        assertEquals((90L..99L).toList(), libraryStackWindow(ids, 100, pileReach = 7, margin = 3))
        assertTrue(libraryStackWindow(emptyList(), 3, pileReach = 7, margin = 3).isEmpty())
    }

    @Test
    fun `stack content resolves only the window and is absent for an empty list`() {
        assertNull(libraryStackContent(LibraryStackKind.COLLECTION, emptyList(), emptyMap(), 0))
        val content = requireNotNull(
            libraryStackContent(LibraryStackKind.COLLECTION, listOf(1L, 2L), emptyMap(), 1)
        )
        assertEquals(LibraryStackKind.COLLECTION, content.kind)
        assertEquals(3, content.cardCount)
        assertTrue(content.games.isEmpty())
    }
}
