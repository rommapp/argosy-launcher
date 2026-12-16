package com.nendo.argosy.ui.screens.syncmonitor

import com.nendo.argosy.data.remote.romm.PlatformSyncState
import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SyncMonitorVerdictTest {

    private fun row(
        id: Long = 1,
        state: PlatformSyncState = PlatformSyncState.IDLE,
        enabled: Boolean = true
    ) = SyncMonitorRow(platformId = id, name = "p$id", slug = "p$id", syncEnabled = enabled, state = state)

    private val synced = Instant.parse("2026-12-01T00:00:00Z")

    @Test
    fun `verdict follows the running sync, then failures, then the connection`() {
        val failed = listOf(row(state = PlatformSyncState.FAILED))
        assertEquals(
            SyncMonitorVerdict.SYNCING,
            syncMonitorVerdict(SyncMonitorUiState(isSyncing = true, isConnected = false, enabledRows = failed))
        )
        assertEquals(
            SyncMonitorVerdict.FAILED,
            syncMonitorVerdict(SyncMonitorUiState(isConnected = false, enabledRows = failed))
        )
        assertEquals(
            SyncMonitorVerdict.DISCONNECTED,
            syncMonitorVerdict(SyncMonitorUiState(isConnected = false, lastSyncedAt = synced))
        )
    }

    @Test
    fun `a settled library is up to date only once it has synced`() {
        val rows = listOf(row())
        assertEquals(SyncMonitorVerdict.NEVER, syncMonitorVerdict(SyncMonitorUiState(enabledRows = rows)))
        assertEquals(
            SyncMonitorVerdict.UP_TO_DATE,
            syncMonitorVerdict(SyncMonitorUiState(enabledRows = rows, lastSyncedAt = synced))
        )
        assertEquals(
            SyncMonitorVerdict.WAITING,
            syncMonitorVerdict(
                SyncMonitorUiState(enabledRows = listOf(row(state = PlatformSyncState.QUEUED)), lastSyncedAt = synced)
            )
        )
    }

    @Test
    fun `a row reads done only while the sync that finished it still runs`() {
        val done = row(state = PlatformSyncState.DONE)
        val resumed = row(state = PlatformSyncState.ALREADY_SYNCED)
        assertTrue(syncMonitorRowFinishedInRun(done, isSyncing = true))
        assertTrue(syncMonitorRowFinishedInRun(resumed, isSyncing = true))
        assertFalse(syncMonitorRowFinishedInRun(done, isSyncing = false))
        assertFalse(syncMonitorRowFinishedInRun(row(state = PlatformSyncState.SYNCING), isSyncing = true))
        assertFalse(syncMonitorRowFinishedInRun(row(state = PlatformSyncState.DONE, enabled = false), isSyncing = true))
    }

    @Test
    fun `a failed row keeps its icon after the run and a finished row loses it`() {
        assertTrue(syncMonitorRowShowsStateIcon(row(state = PlatformSyncState.FAILED), isSyncing = false))
        assertTrue(syncMonitorRowShowsStateIcon(row(state = PlatformSyncState.QUEUED), isSyncing = false))
        assertTrue(syncMonitorRowShowsStateIcon(row(state = PlatformSyncState.DONE), isSyncing = true))
        assertFalse(syncMonitorRowShowsStateIcon(row(state = PlatformSyncState.DONE), isSyncing = false))
        assertFalse(syncMonitorRowShowsStateIcon(row(), isSyncing = true))
        assertFalse(syncMonitorRowShowsStateIcon(row(state = PlatformSyncState.FAILED, enabled = false), isSyncing = true))
    }

    @Test
    fun `a busy platform offers no action and a disabled one always does`() {
        assertTrue(syncMonitorRowOffersAction(row()))
        assertTrue(syncMonitorRowOffersAction(row(state = PlatformSyncState.FAILED)))
        assertFalse(syncMonitorRowOffersAction(row(state = PlatformSyncState.SYNCING)))
        assertFalse(syncMonitorRowOffersAction(row(state = PlatformSyncState.QUEUED)))
        assertTrue(syncMonitorRowOffersAction(row(state = PlatformSyncState.QUEUED, enabled = false)))
    }

    @Test
    fun `detail buttons stop at either end`() {
        assertEquals(SyncDetailButton.CLOSE, stepSyncDetailButton(SyncDetailButton.ACT, -1))
        assertEquals(SyncDetailButton.CLOSE, stepSyncDetailButton(SyncDetailButton.CLOSE, -1))
        assertEquals(SyncDetailButton.ACT, stepSyncDetailButton(SyncDetailButton.CLOSE, 1))
        assertEquals(SyncDetailButton.ACT, stepSyncDetailButton(SyncDetailButton.ACT, 1))
    }

    @Test
    fun `the detail row is found by platform and gone with it`() {
        val state = SyncMonitorUiState(
            enabledRows = listOf(row(1), row(2)),
            disabledRows = listOf(row(3, enabled = false)),
            detailPlatformId = 3
        )
        assertEquals(3L, state.detailRow?.platformId)
        assertNull(state.copy(detailPlatformId = 9).detailRow)
        assertNull(state.copy(detailPlatformId = null).detailRow)
    }

    @Test
    fun `platforms are counted only in a library pass`() {
        assertTrue(SyncMonitorUiState(isSyncing = true, libraryBusy = true).countsPlatforms)
        assertFalse(SyncMonitorUiState(isSyncing = true, libraryBusy = false).countsPlatforms)
        assertFalse(SyncMonitorUiState(isSyncing = false, libraryBusy = true).countsPlatforms)
    }

    @Test
    fun `a disabled platform can be acted on while the library is busy`() {
        val state = SyncMonitorUiState(libraryBusy = true)
        assertTrue(state.canActOn(row(enabled = false)))
        assertFalse(state.canActOn(row()))
    }
}
