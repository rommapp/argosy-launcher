package com.nendo.argosy.ui.components

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

private const val WIDE_TILE = 1000f
private const val NARROW_TILE = 260f
private const val CARD = 200f
private const val CARDS = 30
private const val EPSILON = 0.001f

class LibraryStackLayoutTest {

    private val spec = LibraryStackSpec(
        earlierStepRatio = 0.5f,
        laterStepRatio = 0.125f,
        earlierScaleStep = 0.1f,
        laterScaleStep = 0.05f,
        earlierAlphaStep = 0.4f,
        laterAlphaStep = 0.1f,
        maxEarlier = 2,
        maxLater = 4
    )

    private fun anchor(focus: Int, tile: Float = WIDE_TILE, cards: Int = CARDS) =
        libraryStackAnchor(focus, cards, tile, CARD, spec)

    @Test
    fun `a stack has one card past its games and none when it has no games`() {
        assertEquals(0, libraryStackCardCount(0))
        assertEquals(6, libraryStackCardCount(5))
    }

    @Test
    fun `an index is clamped to the cards, never wrapped`() {
        assertEquals(0, clampLibraryStackIndex(-1, 6))
        assertEquals(5, clampLibraryStackIndex(6, 6))
        assertEquals(5, clampLibraryStackIndex(50, 6))
        assertEquals(3, clampLibraryStackIndex(3, 6))
        assertEquals(0, clampLibraryStackIndex(4, 0))
    }

    @Test
    fun `a one column tile shows the top cover and a sliver of the stack behind it`() {
        assertEquals(LibraryStackReach(earlier = 0, later = 1), libraryStackReach(NARROW_TILE, CARD, spec))
    }

    @Test
    fun `a wide tile fans as far as the spec allows`() {
        assertEquals(LibraryStackReach(earlier = 2, later = 4), libraryStackReach(WIDE_TILE, CARD, spec))
    }

    @Test
    fun `focus in the middle of a long list stays centred`() {
        assertEquals(WIDE_TILE / 2f, anchor(focus = 10), EPSILON)
        assertEquals(WIDE_TILE / 2f, anchor(focus = 20), EPSILON)
    }

    @Test
    fun `focus near the start moves toward the left edge`() {
        val centre = WIDE_TILE / 2f
        assertTrue(anchor(focus = 0) < anchor(focus = 1))
        assertTrue(anchor(focus = 1) < centre)
        assertEquals(centre, anchor(focus = 2), EPSILON)
    }

    @Test
    fun `focus near the end moves toward the right edge`() {
        val centre = WIDE_TILE / 2f
        val last = CARDS - 1
        assertTrue(anchor(focus = last) > anchor(focus = last - 1))
        assertTrue(anchor(focus = last - 1) > centre)
        assertEquals(centre, anchor(focus = last - 4), EPSILON)
    }

    @Test
    fun `every card that shows stays inside the tile wherever focus is`() {
        listOf(WIDE_TILE, NARROW_TILE, 600f).forEach { tile ->
            listOf(1, 2, 3, 8, CARDS).forEach { cards ->
                (0 until cards).forEach { focus ->
                    libraryStackPlacements(focus, cards, tile, CARD, spec)
                        .filter { it.alpha > 0f }
                        .forEach { card ->
                            assertTrue(card.centerX - CARD / 2f >= -EPSILON)
                            assertTrue(card.centerX + CARD / 2f <= tile + EPSILON)
                        }
                }
            }
        }
    }

    @Test
    fun `the top card is whole and every other card is smaller and further back`() {
        val placements = libraryStackPlacements(10, CARDS, WIDE_TILE, CARD, spec)
        val top = placements.single { it.depth == 0 }
        assertEquals(10, top.index)
        assertEquals(1f, top.scale, EPSILON)
        assertEquals(1f, top.alpha, EPSILON)
        placements.filter { it.index != 10 }.forEach { card ->
            assertTrue(card.scale < 1f)
            assertTrue(card.alpha < 1f)
            assertTrue(card.depth > 0)
        }
        assertTrue(placements.filter { it.index < 10 }.all { it.centerX < top.centerX })
        assertTrue(placements.filter { it.index > 10 }.all { it.centerX > top.centerX })
    }

    @Test
    fun `one hidden card waits past each visible end`() {
        val placements = libraryStackPlacements(10, CARDS, WIDE_TILE, CARD, spec)
        assertEquals((7..15).toList(), placements.map { it.index })
        assertEquals(0f, placements.first().alpha, EPSILON)
        assertEquals(0f, placements.last().alpha, EPSILON)
    }

    @Test
    fun `an out of range focus is clamped to the last card`() {
        val placements = libraryStackPlacements(99, 5, WIDE_TILE, CARD, spec)
        assertEquals(4, placements.single { it.depth == 0 }.index)
    }

    @Test
    fun `no cards places nothing`() {
        assertTrue(libraryStackPlacements(0, 0, WIDE_TILE, CARD, spec).isEmpty())
    }

    @Test
    fun `the cover window spans what can be drawn plus the margin, clipped to the list`() {
        val ids = (0L until 100L).toList()
        assertEquals((45L..57L).toList(), libraryStackWindow(ids, 50, spec, margin = 3))
        assertEquals((0L..7L).toList(), libraryStackWindow(ids, 0, spec, margin = 3))
        assertEquals((94L..99L).toList(), libraryStackWindow(ids, 99, spec, margin = 3))
        assertEquals((95L..99L).toList(), libraryStackWindow(ids, 100, spec, margin = 3))
        assertTrue(libraryStackWindow(emptyList(), 3, spec, margin = 3).isEmpty())
    }
}
