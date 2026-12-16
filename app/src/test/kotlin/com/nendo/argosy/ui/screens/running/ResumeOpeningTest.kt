package com.nendo.argosy.ui.screens.running

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ResumeOpeningTest {

    @Test
    fun `focus opens on the game the player came from`() {
        assertEquals(2, resumeOpeningIndex(listOf(11, 12, 13), cameFromTaskId = 13))
        assertEquals(0, resumeOpeningIndex(listOf(11, 12, 13), cameFromTaskId = 11))
    }

    @Test
    fun `focus opens on the first card when no game is in front`() {
        assertEquals(0, resumeOpeningIndex(listOf(11, 12, 13), cameFromTaskId = null))
        assertEquals(0, resumeOpeningIndex(listOf(11, 12, 13), cameFromTaskId = 99))
        assertEquals(0, resumeOpeningIndex(emptyList(), cameFromTaskId = 11))
    }

    @Test
    fun `close all is offered only with more than one app`() {
        assertFalse(RunningMenuEntry.CloseAll in resumeMenuEntries(emptyList(), appCount = 1))
        assertTrue(RunningMenuEntry.CloseAll in resumeMenuEntries(emptyList(), appCount = 2))
    }

    @Test
    fun `menu lists switch then moves then the close rows`() {
        val move = RunningMenuEntry.MoveTo(RunningMoveTarget(displayId = 4, screenNumber = 2, swapsRoles = false))
        assertEquals(
            listOf(RunningMenuEntry.SwitchTo, move, RunningMenuEntry.Close, RunningMenuEntry.CloseAll),
            resumeMenuEntries(listOf(move), appCount = 3)
        )
    }
}
