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

    private fun platform(id: Long, enabled: Boolean) =
        SyncMonitorRow(platformId = id, name = "p$id", slug = "p$id", syncEnabled = enabled)

    @Test
    fun `focus stays on a platform whose row moves into the synced list`() {
        val n64 = platform(1, enabled = true)
        val nes = platform(2, enabled = false)
        val snesOff = platform(3, enabled = false)
        val famicom = platform(4, enabled = false)
        val before = listOf(n64, nes, snesOff, famicom)
        val after = listOf(snesOff.copy(syncEnabled = true), n64, nes, famicom)

        val focus = resolveSyncMonitorFocus(before, focusedIndex = 2, followActive = false, rows = after, activeIndex = -1)

        assertEquals(0, focus)
    }

    @Test
    fun `a just-enabled platform keeps its place among the disabled rows until released`() {
        val rows = listOf(platform(1, true), platform(2, false), platform(3, true), platform(4, false))

        val (held, heldDisabled) = syncMonitorSections(rows, heldInPlace = setOf(3))
        assertEquals(listOf(1L), held.map { it.platformId })
        assertEquals(listOf(2L, 3L, 4L), heldDisabled.map { it.platformId })

        val (released, releasedDisabled) = syncMonitorSections(rows, heldInPlace = emptySet())
        assertEquals(listOf(1L, 3L), released.map { it.platformId })
        assertEquals(listOf(2L, 4L), releasedDisabled.map { it.platformId })
    }

    @Test
    fun `focus stays on a platform whose row moves down the list`() {
        val before = listOf(platform(1, true), platform(2, true), platform(3, false))
        val after = listOf(platform(2, true), platform(3, false), platform(1, false))

        assertEquals(2, resolveSyncMonitorFocus(before, focusedIndex = 0, followActive = false, rows = after, activeIndex = -1))
    }

    @Test
    fun `a focused platform that disappears keeps the same position`() {
        val before = listOf(platform(1, true), platform(2, true), platform(3, true))
        val after = listOf(platform(1, true), platform(3, true))

        assertEquals(1, resolveSyncMonitorFocus(before, focusedIndex = 2, followActive = false, rows = after, activeIndex = -1))
    }

    @Test
    fun `following focus goes to the syncing row`() {
        val rows = listOf(platform(1, true), platform(2, true))

        assertEquals(1, resolveSyncMonitorFocus(rows, focusedIndex = 0, followActive = true, rows = rows, activeIndex = 1))
    }

    @Test
    fun `a disabled row shows its game count whatever its last state`() {
        assertEquals(
            SyncMonitorRowLine.GAMES,
            syncMonitorRowLine(row(enabled = false, state = PlatformSyncState.FAILED))
        )
    }
}
