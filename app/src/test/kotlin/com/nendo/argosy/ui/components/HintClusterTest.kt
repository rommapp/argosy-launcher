package com.nendo.argosy.ui.components

import com.nendo.argosy.ui.input.ButtonGlyphSwaps
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HintClusterTest {

    private val none = ButtonGlyphSwaps(ab = false, xy = false, startSelect = false)
    private val allSwapped = ButtonGlyphSwaps(ab = true, xy = true, startSelect = true)

    private fun clusters(
        vararg buttons: InputButton,
        swaps: ButtonGlyphSwaps = none,
        remapped: Boolean = false,
        max: Int = 3
    ) = clusterHints(buttons.toList(), swaps, remapped, max) { it }

    @Test
    fun `face buttons sit on the right under every face swap`() {
        val face = listOf(InputButton.X, InputButton.Y)
        listOf(
            none,
            none.copy(ab = true),
            none.copy(xy = true),
            allSwapped
        ).forEach { swaps ->
            face.forEach { assertEquals(HintSide.RIGHT, it.hintSide(swaps)) }
            listOf(InputButton.A, InputButton.B).forEach { assertEquals(HintSide.RIGHT, it.hintSide(swaps)) }
        }
    }

    @Test
    fun `start sits right and select left until the swap moves them`() {
        assertEquals(HintSide.RIGHT, InputButton.START.hintSide(none))
        assertEquals(HintSide.LEFT, InputButton.SELECT.hintSide(none))

        val swapped = none.copy(startSelect = true)
        assertEquals(HintSide.LEFT, InputButton.START.hintSide(swapped))
        assertEquals(HintSide.RIGHT, InputButton.SELECT.hintSide(swapped))
    }

    @Test
    fun `face swaps do not move start or select`() {
        val faceSwapped = ButtonGlyphSwaps(ab = true, xy = true, startSelect = false)
        assertEquals(HintSide.RIGHT, InputButton.START.hintSide(faceSwapped))
        assertEquals(HintSide.LEFT, InputButton.SELECT.hintSide(faceSwapped))
    }

    @Test
    fun `the d-pad and the left stick sit left and the right stick right`() {
        listOf(
            InputButton.DPAD, InputButton.DPAD_UP, InputButton.DPAD_DOWN, InputButton.DPAD_LEFT,
            InputButton.DPAD_RIGHT, InputButton.DPAD_HORIZONTAL, InputButton.DPAD_VERTICAL,
            InputButton.LEFT_STICK_CLICK
        ).forEach { assertEquals(HintSide.LEFT, it.hintSide(allSwapped)) }
        listOf(InputButton.RIGHT_STICK_VERTICAL, InputButton.RIGHT_STICK_CLICK)
            .forEach { assertEquals(HintSide.RIGHT, it.hintSide(allSwapped)) }
    }

    @Test
    fun `a registration is split by side and keeps the caller's order`() {
        val result = clusters(
            InputButton.SELECT, InputButton.Y, InputButton.DPAD_DOWN, InputButton.START, InputButton.X
        )

        assertEquals(listOf(InputButton.SELECT, InputButton.DPAD_DOWN), result.left)
        assertEquals(listOf(InputButton.Y, InputButton.START, InputButton.X), result.right)
    }

    @Test
    fun `swapping start and select moves each hint to the other cluster`() {
        val result = clusters(InputButton.SELECT, InputButton.START, swaps = none.copy(startSelect = true))

        assertEquals(listOf(InputButton.START), result.left)
        assertEquals(listOf(InputButton.SELECT), result.right)
    }

    @Test
    fun `confirm, back, d-pad movement, shoulders and triggers are never hinted`() {
        val result = clusters(
            InputButton.A, InputButton.B, InputButton.DPAD, InputButton.DPAD_HORIZONTAL,
            InputButton.DPAD_VERTICAL, InputButton.LB, InputButton.RB, InputButton.LT, InputButton.RT
        )

        assertTrue(result.isEmpty)
    }

    @Test
    fun `a remapped mode draws confirm, back and the d-pad but never shoulders or triggers`() {
        val result = clusters(
            InputButton.DPAD_HORIZONTAL, InputButton.A, InputButton.B, InputButton.LB, InputButton.RT,
            remapped = true
        )

        assertEquals(listOf(InputButton.DPAD_HORIZONTAL), result.left)
        assertEquals(listOf(InputButton.A, InputButton.B), result.right)
    }

    @Test
    fun `a single d-pad arm is hinted without a remapped mode`() {
        assertFalse(isNeverHinted(InputButton.DPAD_DOWN))
        assertEquals(listOf(InputButton.DPAD_DOWN), clusters(InputButton.DPAD_DOWN).left)
    }

    @Test
    fun `each side keeps its three least guessable hints in the caller's order`() {
        val result = clusters(
            InputButton.START, InputButton.A, InputButton.RIGHT_STICK_CLICK, InputButton.B,
            InputButton.Y, InputButton.X,
            remapped = true
        )

        assertEquals(listOf(InputButton.RIGHT_STICK_CLICK, InputButton.Y, InputButton.X), result.right)
        assertTrue(result.left.isEmpty())
    }

    @Test
    fun `a tie at the cap keeps the hint registered first`() {
        val result = clusters(
            InputButton.DPAD_UP, InputButton.DPAD_DOWN, InputButton.DPAD_LEFT, InputButton.DPAD_RIGHT
        )

        assertEquals(
            listOf(InputButton.DPAD_UP, InputButton.DPAD_DOWN, InputButton.DPAD_LEFT),
            result.left
        )
    }

    @Test
    fun `the cap applies to each side on its own`() {
        val result = clusters(
            InputButton.X, InputButton.Y, InputButton.START, InputButton.RIGHT_STICK_VERTICAL,
            InputButton.SELECT, InputButton.DPAD_UP, InputButton.DPAD_DOWN, InputButton.LEFT_STICK_CLICK
        )

        assertEquals(3, result.right.size)
        assertEquals(3, result.left.size)
        assertFalse(InputButton.START in result.right)
        assertEquals(listOf(InputButton.SELECT, InputButton.DPAD_UP, InputButton.LEFT_STICK_CLICK), result.left)
    }

    @Test
    fun `one cluster drops never-hinted buttons before it caps`() {
        val kept = cappedHints(
            listOf(InputButton.A, InputButton.B, InputButton.X, InputButton.Y, InputButton.SELECT, InputButton.LB)
        ) { it }

        assertEquals(listOf(InputButton.X, InputButton.Y, InputButton.SELECT), kept)
    }
}
