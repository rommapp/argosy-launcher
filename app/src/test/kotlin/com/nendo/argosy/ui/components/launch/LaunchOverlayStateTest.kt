package com.nendo.argosy.ui.components.launch

import com.nendo.argosy.R
import com.nendo.argosy.domain.model.LaunchFailure
import com.nendo.argosy.domain.model.LaunchPromptOption
import com.nendo.argosy.domain.model.LaunchProgress
import com.nendo.argosy.domain.model.LaunchRecap
import com.nendo.argosy.domain.model.LaunchStep
import com.nendo.argosy.domain.model.MakeRoomStage
import com.nendo.argosy.domain.model.SyncProgress
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LaunchOverlayStateTest {

    private val start = 10_000L

    private val save = LaunchStep.Save(SyncProgress.PreLaunch.CheckingSave(null, found = null))

    private val quietSteps = listOf(
        LaunchStep.FinishingPrevious,
        LaunchStep.RecapLoading,
        save,
        LaunchStep.DownloadingCore(fraction = null),
        LaunchStep.DownloadingCore(fraction = 0.5f, totalBytes = 1_000_000L),
        LaunchStep.Starting,
        LaunchStep.PreparingSystemFiles,
        LaunchStep.PreparingUi,
        LaunchStep.FinishingEmulatorSettings,
        LaunchStep.Launching
    )

    private fun progress(
        step: LaunchStep,
        failure: LaunchFailure? = null,
        gameId: Long? = 1L
    ) = LaunchProgress(
        gameTitle = "Game",
        step = step,
        gameId = gameId,
        stepStartedAtMs = start,
        failure = failure
    )

    private fun map(progress: LaunchProgress, reducedMotion: Boolean = false) = LaunchOverlayState.from(
        progress = progress,
        reducedMotion = reducedMotion,
        reflowMs = 900,
        statusFadeMs = 700,
        statusFadeDelayMs = 500
    )

    @Test
    fun `a step without a failure leaves the column without a line`() {
        for (step in quietSteps) {
            assertNull("$step", map(progress(step)).failureLine)
        }
    }

    @Test
    fun `a failure shows its line`() {
        val expected = mapOf(
            LaunchFailure.SERVER_UNREACHABLE to R.string.ui_launch_overlay_failed_connect,
            LaunchFailure.SERVER_TIMED_OUT to R.string.ui_launch_overlay_failed_timeout,
            LaunchFailure.SAVE_DOWNLOAD_FAILED to R.string.ui_launch_overlay_failed_download,
            LaunchFailure.SAVE_WRITE_FAILED to R.string.ui_launch_overlay_failed_write
        )
        for ((failure, line) in expected) {
            assertEquals("$failure", line, map(progress(save, failure = failure)).failureLine)
        }
    }

    @Test
    fun `a slow server's line comes from the step itself`() {
        val ui = map(progress(LaunchStep.Save(SyncProgress.PreLaunch.TimedOut(null))))
        assertEquals(R.string.ui_launch_overlay_failed_timeout, ui.failureLine)
    }

    @Test
    fun `a failure stays while later steps run`() {
        for (step in listOf(LaunchStep.PreparingSystemFiles, LaunchStep.PreparingUi, LaunchStep.Launching)) {
            val ui = map(progress(step, failure = LaunchFailure.SERVER_UNREACHABLE))
            assertEquals("$step", R.string.ui_launch_overlay_failed_connect, ui.failureLine)
        }
    }

    @Test
    fun `a question step shows no line`() {
        val questions = listOf(
            LaunchStep.ChooseLauncher(listOf(LaunchPromptOption.LAUNCH_WITH_GAMENATIVE)),
            LaunchStep.Prompt(SyncProgress.Error("x"), listOf(LaunchPromptOption.APPLY_LOCAL)),
            LaunchStep.Recap(LaunchRecap(gameTitle = "Game", lastSession = null, unlocks = emptyList()))
        )
        for (step in questions) {
            assertNull("$step", map(progress(step)).failureLine)
        }
    }

    @Test
    fun `launching cannot be cancelled`() {
        assertFalse(map(progress(LaunchStep.Launching)).cancellable)
        for (step in quietSteps.filterNot { it == LaunchStep.Launching }) {
            assertTrue("$step", map(progress(step)).cancellable)
        }
    }

    @Test
    fun `reduced motion zeroes every duration`() {
        val ui = map(progress(save), reducedMotion = true)
        assertEquals(listOf(0, 0, 0), listOf(ui.reflowMs, ui.statusFadeMs, ui.statusFadeDelayMs))
        val full = map(progress(save))
        assertEquals(listOf(900, 700, 500), listOf(full.reflowMs, full.statusFadeMs, full.statusFadeDelayMs))
    }

    @Test
    fun `the presentation display draws only the recap, never a question`() {
        val recap = LaunchRecap(gameTitle = "Game", lastSession = null, unlocks = emptyList())
        assertTrue(LaunchStep.Recap(recap).mirrorsToPresentation)
        val kept = quietSteps + listOf(
            LaunchStep.Prompt(SyncProgress.Error("x"), listOf(LaunchPromptOption.APPLY_LOCAL)),
            LaunchStep.ChooseLauncher(listOf(LaunchPromptOption.LAUNCH_WITH_GAMENATIVE)),
            LaunchStep.Save(SyncProgress.PreLaunch.Connecting(null, success = false)),
            LaunchStep.Save(SyncProgress.Error("x")),
            LaunchStep.DownloadingCore(fraction = 0.5f)
        )
        for (step in kept) assertFalse("$step", step.mirrorsToPresentation)
    }

    @Test
    fun `a launch with no game id still maps to a quiet cancellable column`() {
        val ui = map(progress(save, gameId = null))
        assertTrue(ui.cancellable)
        assertNull(ui.failureLine)
    }

    @Test
    fun `the cancel hint shows on a waiting step with no app prompt`() {
        assertTrue(LaunchStep.FinishingPrevious.showsCancelHint(appPromptShowing = false))
        assertTrue(save.showsCancelHint(appPromptShowing = false))
    }

    @Test
    fun `the cancel hint hides on a waiting step while an app prompt shows`() {
        assertFalse(LaunchStep.FinishingPrevious.showsCancelHint(appPromptShowing = true))
        assertFalse(save.showsCancelHint(appPromptShowing = true))
    }

    @Test
    fun `the cancel hint hides while a make-room choice shows its own buttons, and returns once it closes`() {
        fun makeRoom(stage: MakeRoomStage) = LaunchStep.MakeRoom(
            launchingTitle = "Game",
            candidates = emptyList(),
            initialFocus = 0,
            stage = stage,
            chosenTaskId = 7
        )
        assertFalse(makeRoom(MakeRoomStage.CHOOSE).showsCancelHint(appPromptShowing = false))
        assertTrue(makeRoom(MakeRoomStage.SAVING).showsCancelHint(appPromptShowing = false))
        assertTrue(makeRoom(MakeRoomStage.CLOSED).showsCancelHint(appPromptShowing = false))
        assertFalse(makeRoom(MakeRoomStage.CHOOSE).mirrorsToPresentation)
    }

    @Test
    fun `the cancel hint stays hidden on recap and launching whatever the prompt`() {
        val recap = LaunchStep.Recap(LaunchRecap(gameTitle = "Game", lastSession = null, unlocks = emptyList()))
        for (step in listOf(recap, LaunchStep.Launching)) {
            for (prompt in listOf(false, true)) {
                assertFalse("$step with prompt $prompt", step.showsCancelHint(appPromptShowing = prompt))
            }
        }
    }
}
