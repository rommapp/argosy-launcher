package com.nendo.argosy.ui.screens.home

import androidx.compose.ui.geometry.Rect
import com.nendo.argosy.ui.components.launch.LaunchHeroOrigin
import com.nendo.argosy.ui.components.launch.LaunchHeroTakeover
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class HomeTakeoverMoveTest {

    private val origin = LaunchHeroOrigin(
        gameId = 7L,
        displayId = 0,
        bounds = Rect(10f, 20f, 300f, 600f),
        artPath = "/art/7.jpg",
        artIsScreenshot = false
    )
    private val running = LaunchHeroTakeover(origin, handedOff = false)
    private val handedOff = LaunchHeroTakeover(origin, handedOff = true)

    @Test
    fun `a launch starting expands the takeover with the animation`() {
        assertEquals(HomeTakeoverMove(1f, snaps = false), homeTakeoverMove(false, running, null))
    }

    @Test
    fun `a launch reaching its game screen keeps the takeover expanded`() {
        assertEquals(HomeTakeoverMove(1f, snaps = false), homeTakeoverMove(false, handedOff, running))
    }

    @Test
    fun `a launch cancelled or failed before handoff reverses with the animation`() {
        assertEquals(HomeTakeoverMove(0f, snaps = false), homeTakeoverMove(false, null, running))
    }

    @Test
    fun `a launch ending after handoff returns to home at once`() {
        assertEquals(HomeTakeoverMove(0f, snaps = true), homeTakeoverMove(false, null, handedOff))
    }

    @Test
    fun `the video takeover expands and restores with the animation`() {
        assertEquals(HomeTakeoverMove(1f, snaps = false), homeTakeoverMove(true, null, null))
        assertEquals(HomeTakeoverMove(0f, snaps = false), homeTakeoverMove(false, null, null))
    }

    @Test
    fun `an expanded video holds the takeover after a launch ends`() {
        assertEquals(HomeTakeoverMove(1f, snaps = false), homeTakeoverMove(true, null, handedOff))
    }

    @Test
    fun `the box and the push both run from rest to full over the whole clock`() {
        assertEquals(0f, homeTakeoverBox(0f), EPSILON)
        assertEquals(0f, homeTakeoverPush(0f), EPSILON)
        assertEquals(1f, homeTakeoverBox(1f), EPSILON)
        assertEquals(1f, homeTakeoverPush(1f), EPSILON)
    }

    @Test
    fun `the push stays ahead of the box growth at every step`() {
        (1 until STEPS).map { it / STEPS.toFloat() }.forEach { fraction ->
            assertTrue(
                "push ${homeTakeoverPush(fraction)} behind box ${homeTakeoverBox(fraction)} at $fraction",
                homeTakeoverPush(fraction) >= homeTakeoverBox(fraction)
            )
        }
    }

    @Test
    fun `the push uses its own easing, not the box's`() {
        assertTrue(homeTakeoverPush(QUARTER) > homeTakeoverBox(QUARTER))
    }

    private companion object {
        const val EPSILON = 0.001f
        const val STEPS = 40
        const val QUARTER = 0.25f
    }
}
