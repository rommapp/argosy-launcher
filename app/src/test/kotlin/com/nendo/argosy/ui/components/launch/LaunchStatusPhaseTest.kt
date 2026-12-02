package com.nendo.argosy.ui.components.launch

import com.nendo.argosy.domain.model.LaunchPromptOption
import com.nendo.argosy.domain.model.LaunchStep
import com.nendo.argosy.domain.model.SyncProgress
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LaunchStatusPhaseTest {

    @Test
    fun `save steps say what the sync is doing`() {
        assertEquals(LaunchStatusPhase.CHECKING_SAVES, LaunchStep.Save(SyncProgress.PreLaunch.CheckingSave(null)).statusPhase)
        assertEquals(LaunchStatusPhase.CHECKING_SAVES, LaunchStep.Save(SyncProgress.PreLaunch.Connecting(null)).statusPhase)
        assertEquals(LaunchStatusPhase.DOWNLOADING_SAVE, LaunchStep.Save(SyncProgress.PreLaunch.Downloading(null)).statusPhase)
        assertEquals(LaunchStatusPhase.RESTORING_SAVE, LaunchStep.Save(SyncProgress.PreLaunch.Writing(null)).statusPhase)
        assertEquals(LaunchStatusPhase.STARTING, LaunchStep.Save(SyncProgress.PreLaunch.Launching(null)).statusPhase)
        assertEquals(LaunchStatusPhase.CHECKING_SAVES, LaunchStep.Save(SyncProgress.PreLaunch.TimedOut(null)).statusPhase)
        assertEquals(LaunchStatusPhase.CHECKING_SAVES, LaunchStep.Save(SyncProgress.Error("x")).statusPhase)
    }

    @Test
    fun `steps outside the save sync map to their own phase`() {
        assertEquals(LaunchStatusPhase.FINISHING_PREVIOUS, LaunchStep.FinishingPrevious.statusPhase)
        assertEquals(LaunchStatusPhase.LOADING_RECAP, LaunchStep.RecapLoading.statusPhase)
        assertEquals(LaunchStatusPhase.DOWNLOADING_CORE, LaunchStep.DownloadingCore(fraction = 0.5f).statusPhase)
        assertEquals(LaunchStatusPhase.PREPARING, LaunchStep.Starting.statusPhase)
        assertEquals(LaunchStatusPhase.PREPARING, LaunchStep.PreparingSystemFiles.statusPhase)
        assertEquals(LaunchStatusPhase.PREPARING, LaunchStep.PreparingUi.statusPhase)
        assertEquals(LaunchStatusPhase.EMULATOR_SETTINGS, LaunchStep.FinishingEmulatorSettings.statusPhase)
        assertEquals(LaunchStatusPhase.STARTING, LaunchStep.Launching.statusPhase)
    }

    @Test
    fun `a step asking the player something hides the line`() {
        assertNull(LaunchStep.ChooseLauncher(listOf(LaunchPromptOption.LAUNCH_WITH_GAMENATIVE)).statusPhase)
        assertNull(
            LaunchStep.Prompt(SyncProgress.Skipped, listOf(LaunchPromptOption.APPLY_LOCAL)).statusPhase
        )
    }
}
