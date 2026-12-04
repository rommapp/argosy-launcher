package com.nendo.argosy.ui.components

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

private const val WIDE_TILE = 1000f
private const val SQUARE_TILE = 300f
private const val CARD = 200f
private const val SQUARE_CARD = 210f
private const val INSET = 10f
private const val GAMES = 30
private const val CARDS = GAMES + 1
private const val LAST = CARDS - 1
private const val EPSILON = 0.01f

class LibraryStackLayoutTest {

    private val spec = LibraryStackSpec(
        gapRatio = 0.1f,
        sliverMinRatio = 0.05f,
        sliverMaxRatio = 0.3f,
        sideScaleStep = 0.05f,
        sideMinScale = 0.7f,
        sideAlphaStep = 0.1f,
        sideMinAlpha = 0.3f,
        maxSide = 12
    )

    private fun wide(focus: Int, cards: Int = CARDS) =
        libraryStackPlacements(focus, cards, WIDE_TILE, CARD, INSET, spec)

    private fun square(focus: Int, cards: Int = CARDS) =
        libraryStackPlacements(focus, cards, SQUARE_TILE, SQUARE_CARD, INSET, spec)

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
    fun `a jump pressed mid-flight lands a span from where the stack now rests`() {
        val first = libraryStackJumpTarget(0, 1, CARDS, span = 10)
        assertEquals(20, libraryStackJumpTarget(first, 1, CARDS, span = 10))
        assertEquals(0, libraryStackJumpTarget(first, -1, CARDS, span = 10))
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
    fun `a card takes the tile height less the inset, in the box art shape`() {
        val wide = libraryStackCardSize(WIDE_TILE, 240f, 0.75f, INSET)
        assertEquals(220f, wide.height, EPSILON)
        assertEquals(165f, wide.width, EPSILON)
    }

    @Test
    fun `a card too wide for a narrow tile is narrowed to it, keeping its shape`() {
        val narrow = libraryStackCardSize(150f, 300f, 0.75f, INSET)
        assertEquals(130f, narrow.width, EPSILON)
        assertEquals(130f / 0.75f, narrow.height, EPSILON)
    }

    @Test
    fun `on the first game the front card is flush left and the later stack reaches the right edge`() {
        val placements = wide(0)
        assertEquals(INSET + CARD / 2f, placements.front().centerX, EPSILON)
        assertTrue(placements.none { it.index < 0 })
        val farthest = placements.visible().maxBy { it.centerX }
        assertEquals(WIDE_TILE - INSET - CARD / 2f, farthest.centerX, EPSILON)
    }

    @Test
    fun `near the start the front card sits between the left edge and the centre`() {
        val placements = wide(2)
        val front = placements.front().centerX
        assertEquals(390f, front, EPSILON)
        assertTrue(front > INSET + CARD / 2f)
        assertTrue(front < WIDE_TILE / 2f)
        assertEquals(INSET + CARD / 2f, placements.visible().minBy { it.centerX }.centerX, EPSILON)
    }

    @Test
    fun `in the middle the front card is centred with both stacks reaching the edges`() {
        val placements = wide(15)
        assertEquals(WIDE_TILE / 2f, placements.front().centerX, EPSILON)
        val shown = placements.visible()
        assertEquals(INSET + CARD / 2f, shown.minBy { it.centerX }.centerX, EPSILON)
        assertEquals(WIDE_TILE - INSET - CARD / 2f, shown.maxBy { it.centerX }.centerX, EPSILON)
    }

    @Test
    fun `near the end the front card sits between the centre and the right edge`() {
        val front = wide(LAST - 2).front().centerX
        assertEquals(610f, front, EPSILON)
        assertTrue(front > WIDE_TILE / 2f)
        assertTrue(front < WIDE_TILE - INSET - CARD / 2f)
    }

    @Test
    fun `on the trailing card the front card is flush right and the earlier stack reaches the left edge`() {
        val placements = wide(LAST)
        assertEquals(WIDE_TILE - INSET - CARD / 2f, placements.front().centerX, EPSILON)
        assertTrue(placements.none { it.index > LAST })
        assertEquals(INSET + CARD / 2f, placements.visible().minBy { it.centerX }.centerX, EPSILON)
    }

    @Test
    fun `the front card only ever moves right as focus moves right`() {
        val centres = (0..LAST).map { wide(it).front().centerX }
        centres.zipWithNext().forEach { (before, after) -> assertTrue(after >= before - EPSILON) }
    }

    @Test
    fun `a gap separates the front card from its nearest neighbour on each side`() {
        val placements = wide(15)
        val front = placements.front().centerX
        val nearestEarlier = placements.single { it.index == 14 }.centerX
        val nearestLater = placements.single { it.index == 16 }.centerX
        assertEquals(CARD + CARD * spec.gapRatio, front - nearestEarlier, EPSILON)
        assertEquals(CARD + CARD * spec.gapRatio, nearestLater - front, EPSILON)
    }

    @Test
    fun `nearer cards sit in front, and each card back is smaller and dimmer`() {
        val placements = wide(15)
        val front = placements.front()
        assertEquals(15, front.index)
        assertEquals(1f, front.scale, EPSILON)
        assertEquals(1f, front.alpha, EPSILON)
        placements.filter { it.index != 15 }.forEach { card ->
            assertEquals(kotlin.math.abs(card.index - 15), card.depth)
            assertTrue(card.scale < 1f)
            assertTrue(card.alpha < 1f)
        }
        assertTrue(placements.filter { it.index < 15 }.all { it.centerX < front.centerX })
        assertTrue(placements.filter { it.index > 15 }.all { it.centerX > front.centerX })
    }

    @Test
    fun `a side shows at most its cap and one hidden card waits past each end`() {
        val placements = wide(15)
        assertEquals((2..28).toList(), placements.map { it.index })
        assertEquals(0f, placements.first().alpha, EPSILON)
        assertEquals(0f, placements.last().alpha, EPSILON)
    }

    @Test
    fun `a short list keeps its widest slivers rather than stretching to the edge`() {
        val placements = wide(0, cards = 3)
        val later = placements.filter { it.index > 0 }.sortedBy { it.index }
        assertEquals(CARD * spec.sliverMaxRatio, later[1].centerX - later[0].centerX, EPSILON)
        assertTrue(later.last().centerX < WIDE_TILE - INSET - CARD / 2f)
    }

    @Test
    fun `a short list sits centred in the tile wherever focus is`() {
        listOf(4, 10).forEach { cards ->
            (0 until cards).forEach { focus ->
                val shown = wide(focus, cards = cards)
                val left = shown.minOf { it.centerX } - CARD / 2f
                val right = shown.maxOf { it.centerX } + CARD / 2f
                assertEquals(left - INSET, WIDE_TILE - INSET - right, EPSILON)
            }
        }
        assertTrue(wide(0, cards = 4).minOf { it.centerX } - CARD / 2f > INSET)
    }

    @Test
    fun `the front card of a short list only ever moves right as focus moves right`() {
        val centres = (0 until 10).map { wide(it, cards = 10).front().centerX }
        centres.zipWithNext().forEach { (before, after) -> assertTrue(after >= before - EPSILON) }
    }

    @Test
    fun `a list that fills the tile is not moved`() {
        assertEquals(INSET + CARD / 2f, wide(0).front().centerX, EPSILON)
        assertEquals(WIDE_TILE / 2f, wide(15).front().centerX, EPSILON)
    }

    @Test
    fun `a square tile centres the front card and tucks one card behind it on each side`() {
        val placements = square(5)
        assertEquals(SQUARE_TILE / 2f, placements.front().centerX, EPSILON)
        val shown = placements.visible()
        assertEquals(INSET + SQUARE_CARD / 2f, shown.minBy { it.centerX }.centerX, EPSILON)
        assertEquals(SQUARE_TILE - INSET - SQUARE_CARD / 2f, shown.maxBy { it.centerX }.centerX, EPSILON)
        assertEquals(3, shown.size)
    }

    @Test
    fun `a square tile puts the first and last cards flush against their edges`() {
        assertEquals(INSET + SQUARE_CARD / 2f, square(0).front().centerX, EPSILON)
        assertEquals(SQUARE_TILE - INSET - SQUARE_CARD / 2f, square(LAST).front().centerX, EPSILON)
    }

    @Test
    fun `every visible card stays inside the inset wherever focus is`() {
        listOf(WIDE_TILE to CARD, SQUARE_TILE to SQUARE_CARD, 600f to CARD).forEach { (tile, card) ->
            listOf(1, 2, 3, 8, CARDS).forEach { cards ->
                (0 until cards).forEach { focus ->
                    libraryStackPlacements(focus, cards, tile, card, INSET, spec)
                        .visible()
                        .forEach { placed ->
                            assertTrue(placed.centerX - card / 2f >= INSET - EPSILON)
                            assertTrue(placed.centerX + card / 2f <= tile - INSET + EPSILON)
                        }
                }
            }
        }
    }

    @Test
    fun `an out of range focus is clamped to the last card`() {
        assertEquals(4, libraryStackPlacements(99, 5, WIDE_TILE, CARD, INSET, spec).front().index)
    }

    @Test
    fun `no cards places nothing`() {
        assertTrue(libraryStackPlacements(0, 0, WIDE_TILE, CARD, INSET, spec).isEmpty())
    }

    @Test
    fun `the cover window spans what a side can draw plus the margin, clipped to the list`() {
        val ids = (0L until 100L).toList()
        assertEquals((35L..65L).toList(), libraryStackWindow(ids, 50, spec, margin = 3))
        assertEquals((0L..15L).toList(), libraryStackWindow(ids, 0, spec, margin = 3))
        assertEquals((84L..99L).toList(), libraryStackWindow(ids, 99, spec, margin = 3))
        assertEquals((85L..99L).toList(), libraryStackWindow(ids, 100, spec, margin = 3))
        assertTrue(libraryStackWindow(emptyList(), 3, spec, margin = 3).isEmpty())
    }

    @Test
    fun `stack content resolves only the window and is absent for an empty list`() {
        assertNull(libraryStackContent(LibraryStackKind.COLLECTION, emptyList(), emptyMap(), 0, null))
        val content = requireNotNull(
            libraryStackContent(LibraryStackKind.COLLECTION, listOf(1L, 2L), emptyMap(), 1, null)
        )
        assertEquals(LibraryStackKind.COLLECTION, content.kind)
        assertEquals(3, content.cardCount)
        assertTrue(content.games.isEmpty())
    }
}
