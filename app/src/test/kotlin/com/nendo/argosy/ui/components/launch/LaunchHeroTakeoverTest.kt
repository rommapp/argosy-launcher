package com.nendo.argosy.ui.components.launch

import androidx.compose.ui.geometry.Rect
import com.nendo.argosy.domain.model.LaunchProgress
import com.nendo.argosy.domain.model.LaunchPromptOption
import com.nendo.argosy.domain.model.LaunchStep
import com.nendo.argosy.domain.model.MakeRoomStage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LaunchHeroTakeoverTest {

    private val origin = LaunchHeroOrigin(
        gameId = 7L,
        displayId = 0,
        bounds = Rect(10f, 20f, 300f, 600f),
        artPath = "/art/7.jpg",
        artIsScreenshot = false
    )

    private fun progress(step: LaunchStep) = LaunchProgress(gameTitle = "Game", step = step, gameId = 7L)

    @Test
    fun `a running launch with an origin engages the takeover before handoff`() {
        assertEquals(
            LaunchHeroTakeover(origin, handedOff = false),
            launchHeroTakeover(origin, progress(LaunchStep.Starting))
        )
    }

    @Test
    fun `the launching step marks the takeover handed off`() {
        assertEquals(
            LaunchHeroTakeover(origin, handedOff = true),
            launchHeroTakeover(origin, progress(LaunchStep.Launching))
        )
    }

    @Test
    fun `no origin or no launch engages nothing`() {
        assertNull(launchHeroTakeover(null, progress(LaunchStep.Starting)))
        assertNull(launchHeroTakeover(origin, null))
    }

    @Test
    fun `without a takeover the content shows at once`() {
        assertTrue(launchContentRevealed(overTakeover = false, takeoverExpanded = false, step = LaunchStep.Starting))
    }

    @Test
    fun `over a takeover progress content waits for the art to finish growing`() {
        assertFalse(launchContentRevealed(overTakeover = true, takeoverExpanded = false, step = LaunchStep.Starting))
        assertFalse(launchContentRevealed(overTakeover = true, takeoverExpanded = false, step = LaunchStep.Launching))
        assertTrue(launchContentRevealed(overTakeover = true, takeoverExpanded = true, step = LaunchStep.Starting))
    }

    @Test
    fun `over a takeover a question shows at once`() {
        val chooser = LaunchStep.ChooseLauncher(listOf(LaunchPromptOption.LAUNCH_WITH_GAMENATIVE))
        val makeRoom = LaunchStep.MakeRoom(null, emptyList(), 0, MakeRoomStage.CHOOSE, null)
        assertTrue(launchContentRevealed(overTakeover = true, takeoverExpanded = false, step = chooser))
        assertTrue(launchContentRevealed(overTakeover = true, takeoverExpanded = false, step = makeRoom))
    }

    @Test
    fun `releasing a screen clears only that screen's takeover`() {
        val origins = LaunchHeroOrigins()
        val takeover = LaunchHeroTakeover(origin, handedOff = false)
        origins.engage(takeover)
        origins.release(displayId = 4)
        assertEquals(takeover, origins.takeover.value)
        origins.release(displayId = 0)
        assertNull(origins.takeover.value)
    }
}
