package com.nendo.argosy.ui.screens.syncmonitor

import com.nendo.argosy.data.remote.romm.PlatformSyncState
import org.junit.Assert.assertEquals
import org.junit.Test

class SyncMonitorFocusTest {

    private fun row(
        enabled: Boolean = true,
        state: PlatformSyncState = PlatformSyncState.IDLE,
        total: Int = 0,
        added: Int = 0
    ) = SyncMonitorRow(
        platformId = 1,
        name = "SNES",
        slug = "snes",
        syncEnabled = enabled,
        state = state,
        gamesTotal = total,
        added = added
    )

    @Test
    fun `up from the first row reaches the header`() {
        val next = stepSyncMonitorFocus(SyncMonitorFocus(onHeader = false, index = 0), rowCount = 3, delta = -1)
        assertEquals(SyncMonitorFocus(onHeader = true, index = 0), next)
    }

    @Test
    fun `down from the header returns to the row it was left from`() {
        val next = stepSyncMonitorFocus(SyncMonitorFocus(onHeader = true, index = 2), rowCount = 3, delta = 1)
        assertEquals(SyncMonitorFocus(onHeader = false, index = 2), next)
    }

    @Test
    fun `up on the header stays on the header`() {
        val current = SyncMonitorFocus(onHeader = true, index = 1)
        assertEquals(current, stepSyncMonitorFocus(current, rowCount = 3, delta = -1))
    }

    @Test
    fun `down on the last row stays on it`() {
        val current = SyncMonitorFocus(onHeader = false, index = 2)
        assertEquals(current, stepSyncMonitorFocus(current, rowCount = 3, delta = 1))
    }

    @Test
    fun `a step between rows moves one row`() {
        val next = stepSyncMonitorFocus(SyncMonitorFocus(onHeader = false, index = 1), rowCount = 3, delta = 1)
        assertEquals(SyncMonitorFocus(onHeader = false, index = 2), next)
    }

    @Test
    fun `no rows leaves focus where it is`() {
        val current = SyncMonitorFocus(onHeader = false, index = 0)
        assertEquals(current, stepSyncMonitorFocus(current, rowCount = 0, delta = 1))
    }

    @Test
    fun `the header holds focus while there are no rows`() {
        assertEquals(true, SyncMonitorUiState().isHeaderFocused)
        assertEquals(false, SyncMonitorUiState(enabledRows = listOf(row())).isHeaderFocused)
    }

    @Test
    fun `the focused list index skips each group header above it`() {
        val state = SyncMonitorUiState(
            enabledRows = listOf(row()),
            disabledRows = listOf(row(enabled = false).copy(platformId = 2))
        )
        assertEquals(1, state.copy(focusedIndex = 0).focusedListIndex)
        assertEquals(3, state.copy(focusedIndex = 1).focusedListIndex)
        assertEquals(1, SyncMonitorUiState(disabledRows = listOf(row(enabled = false))).focusedListIndex)
    }

    @Test
    fun `row line follows the state table`() {
        assertEquals(SyncMonitorRowLine.GAMES, syncMonitorRowLine(row()))
        assertEquals(SyncMonitorRowLine.WAITING, syncMonitorRowLine(row(state = PlatformSyncState.QUEUED)))
        assertEquals(SyncMonitorRowLine.PROGRESS, syncMonitorRowLine(row(state = PlatformSyncState.SYNCING, total = 10)))
        assertEquals(SyncMonitorRowLine.STARTING, syncMonitorRowLine(row(state = PlatformSyncState.SYNCING)))
        assertEquals(SyncMonitorRowLine.FAILED, syncMonitorRowLine(row(state = PlatformSyncState.FAILED)))
        assertEquals(SyncMonitorRowLine.GAMES, syncMonitorRowLine(row(state = PlatformSyncState.DONE)))
        assertEquals(SyncMonitorRowLine.GAMES_WITH_NEW, syncMonitorRowLine(row(state = PlatformSyncState.DONE, added = 3)))
    }

    @Test
    fun `a disabled row shows its game count whatever its last state`() {
        assertEquals(
            SyncMonitorRowLine.GAMES,
            syncMonitorRowLine(row(enabled = false, state = PlatformSyncState.FAILED))
        )
    }
}
