package com.nendo.argosy.ui.screens.downloads

import com.nendo.argosy.data.download.DownloadProgress
import com.nendo.argosy.data.download.DownloadQueueState
import com.nendo.argosy.data.download.DownloadState
import com.nendo.argosy.ui.common.DownloadShownState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DownloadRowModelTest {

    private fun download(
        state: DownloadState,
        bytesDownloaded: Long = 0L,
        isAwaitingServer: Boolean = false,
        id: Long = 1L
    ) = DownloadProgress(
        id = id,
        gameId = id,
        rommId = id,
        fileName = "game.zip",
        gameTitle = "Game",
        platformSlug = "snes",
        coverPath = null,
        bytesDownloaded = bytesDownloaded,
        totalBytes = 100L,
        state = state,
        isAwaitingServer = isAwaitingServer
    )

    private fun active(state: DownloadState, isAwaitingServer: Boolean = false) =
        downloadRowModel(download(state, isAwaitingServer = isAwaitingServer), finished = false, isSideDownload = false)

    @Test
    fun `each queue state on an unfinished row maps to its shown state, icon and bar`() {
        val expected = mapOf(
            DownloadState.QUEUED to Triple(DownloadShownState.QUEUED, DownloadRowIcon.QUEUED, DownloadRowBar.NONE),
            DownloadState.DOWNLOADING to
                Triple(DownloadShownState.DOWNLOADING, DownloadRowIcon.DOWNLOADING, DownloadRowBar.ACTIVE),
            DownloadState.CONVERTING to
                Triple(DownloadShownState.CONVERTING, DownloadRowIcon.CONVERTING, DownloadRowBar.WORKING_UNKNOWN),
            DownloadState.RETRYING to Triple(DownloadShownState.STALLED, DownloadRowIcon.STALLED, DownloadRowBar.ACTIVE),
            DownloadState.WAITING_FOR_NETWORK to
                Triple(DownloadShownState.STALLED, DownloadRowIcon.STALLED, DownloadRowBar.ACTIVE),
            DownloadState.EXTRACTING to
                Triple(DownloadShownState.EXTRACTING, DownloadRowIcon.EXTRACTING, DownloadRowBar.WORKING_UNKNOWN),
            DownloadState.MOVING to Triple(DownloadShownState.EXTRACTING, DownloadRowIcon.MOVING, DownloadRowBar.WORKING),
            DownloadState.PAUSED to Triple(DownloadShownState.PAUSED, DownloadRowIcon.PAUSED, DownloadRowBar.PAUSED),
            DownloadState.WAITING_FOR_STORAGE to
                Triple(DownloadShownState.NEEDS_ATTENTION, DownloadRowIcon.NO_SPACE, DownloadRowBar.NONE),
            DownloadState.FAILED to Triple(DownloadShownState.NEEDS_ATTENTION, DownloadRowIcon.FAILED, DownloadRowBar.NONE)
        )
        expected.forEach { (state, want) ->
            val model = active(state)
            assertEquals("$state shown", want.first, model.shown)
            assertEquals("$state icon", want.second, model.icon)
            assertEquals("$state bar", want.third, model.bar)
            assertFalse("$state cancels", model.removes)
        }
    }

    @Test
    fun `a transfer waiting on the server is stalled, and downloading once bytes arrive`() {
        assertEquals(DownloadShownState.STALLED, active(DownloadState.DOWNLOADING, isAwaitingServer = true).shown)
        assertEquals(DownloadShownState.DOWNLOADING, active(DownloadState.DOWNLOADING).shown)
    }

    @Test
    fun `the main action follows the state`() {
        val expected = mapOf(
            DownloadState.QUEUED to DownloadMainAction.PAUSE,
            DownloadState.DOWNLOADING to DownloadMainAction.PAUSE,
            DownloadState.RETRYING to DownloadMainAction.PAUSE,
            DownloadState.WAITING_FOR_NETWORK to DownloadMainAction.PAUSE,
            DownloadState.EXTRACTING to DownloadMainAction.NONE,
            DownloadState.MOVING to DownloadMainAction.NONE,
            DownloadState.PAUSED to DownloadMainAction.RESUME,
            DownloadState.WAITING_FOR_STORAGE to DownloadMainAction.FREE_SPACE,
            DownloadState.FAILED to DownloadMainAction.RETRY,
            DownloadState.COMPLETED to DownloadMainAction.NONE,
            DownloadState.CANCELLED to DownloadMainAction.NONE
        )
        expected.forEach { (state, want) ->
            assertEquals("$state", want, downloadMainAction(state, finished = false, isSideDownload = false))
        }
    }

    @Test
    fun `a finished row views its game, retries a failure and removes on the trash button`() {
        val installed = downloadRowModel(download(DownloadState.COMPLETED), finished = true, isSideDownload = false)
        assertEquals(DownloadMainAction.VIEW, installed.mainAction)
        assertEquals(DownloadRowIcon.INSTALLED, installed.icon)
        assertEquals(DownloadRowBar.NONE, installed.bar)
        assertTrue(installed.removes)

        val failed = downloadRowModel(download(DownloadState.FAILED), finished = true, isSideDownload = false)
        assertEquals(DownloadMainAction.RETRY, failed.mainAction)
        assertTrue(failed.removes)
    }

    @Test
    fun `a media row has no game to view and no queue pause`() {
        assertEquals(DownloadMainAction.NONE, downloadMainAction(DownloadState.COMPLETED, finished = true, isSideDownload = true))
        assertEquals(DownloadMainAction.NONE, downloadMainAction(DownloadState.QUEUED, finished = false, isSideDownload = true))
        assertEquals(DownloadMainAction.PAUSE, downloadMainAction(DownloadState.DOWNLOADING, finished = false, isSideDownload = true))
    }

    @Test
    fun `films and audiobooks stand with the games in the same state, failed ones too`() {
        val merged = DownloadQueueState().with(DownloadState.entries.map { download(it) })

        assertEquals(setOf(DownloadState.QUEUED, DownloadState.PAUSED), merged.queue.map { it.state }.toSet())
        assertEquals(setOf(DownloadState.COMPLETED, DownloadState.FAILED), merged.completed.map { it.state }.toSet())
        assertTrue(DownloadState.WAITING_FOR_NETWORK in merged.activeDownloads.map { it.state })
    }

    @Test
    fun `cancel asks only when something was fetched`() {
        assertFalse(cancelNeedsConfirmation(listOf(download(DownloadState.QUEUED))))
        assertTrue(cancelNeedsConfirmation(listOf(download(DownloadState.PAUSED, bytesDownloaded = 1L))))
        assertTrue(
            cancelNeedsConfirmation(
                listOf(download(DownloadState.QUEUED), download(DownloadState.DOWNLOADING, bytesDownloaded = 40L, id = 2L))
            )
        )
        assertFalse(cancelNeedsConfirmation(emptyList()))
    }

    private val layout = DownloadsFocusLayout(
        activeIds = listOf(1L, 2L),
        queuedIds = listOf(3L),
        finishedIds = listOf(4L, 5L),
        hasStartAll = true
    )

    @Test
    fun `header buttons sit before the first row of their section`() {
        assertEquals(
            listOf(
                DownloadsStop.StartAll,
                DownloadsStop.Row(1L),
                DownloadsStop.Row(2L),
                DownloadsStop.Row(3L),
                DownloadsStop.ClearFinished,
                DownloadsStop.Row(4L),
                DownloadsStop.Row(5L)
            ),
            layout.stops
        )
    }

    @Test
    fun `start all moves to the queued header when nothing is active`() {
        val queuedOnly = layout.copy(activeIds = emptyList())
        assertFalse(queuedOnly.startAllInActive)
        assertTrue(queuedOnly.startAllInQueued)
        assertEquals(DownloadsStop.StartAll, queuedOnly.stops.first())
        assertEquals(0, queuedOnly.listIndexOf(DownloadsStop.StartAll))
        assertEquals(1, queuedOnly.listIndexOf(DownloadsStop.Row(3L)))
    }

    @Test
    fun `no start all without a paused download, and no clear finished without finished rows`() {
        val bare = layout.copy(hasStartAll = false, finishedIds = emptyList())
        assertEquals(listOf(DownloadsStop.Row(1L), DownloadsStop.Row(2L), DownloadsStop.Row(3L)), bare.stops)
        assertFalse(bare.has(DownloadsStop.StartAll))
        assertFalse(bare.has(DownloadsStop.ClearFinished))
    }

    @Test
    fun `stepping holds at both ends and crosses header buttons`() {
        assertNull(layout.step(DownloadsStop.StartAll, -1))
        assertEquals(DownloadsStop.Row(1L), layout.step(DownloadsStop.StartAll, 1))
        assertEquals(DownloadsStop.ClearFinished, layout.step(DownloadsStop.Row(3L), 1))
        assertEquals(DownloadsStop.Row(3L), layout.step(DownloadsStop.ClearFinished, -1))
        assertNull(layout.step(DownloadsStop.Row(5L), 1))
        assertNull(layout.step(DownloadsStop.Row(99L), 1))
    }

    @Test
    fun `list indices count one header item per section with rows`() {
        assertEquals(0, layout.listIndexOf(DownloadsStop.StartAll))
        assertEquals(1, layout.listIndexOf(DownloadsStop.Row(1L)))
        assertEquals(2, layout.listIndexOf(DownloadsStop.Row(2L)))
        assertEquals(4, layout.listIndexOf(DownloadsStop.Row(3L)))
        assertEquals(5, layout.listIndexOf(DownloadsStop.ClearFinished))
        assertEquals(6, layout.listIndexOf(DownloadsStop.Row(4L)))
        assertEquals(7, layout.listIndexOf(DownloadsStop.Row(5L)))

        val finishedOnly = DownloadsFocusLayout(emptyList(), emptyList(), listOf(9L), hasStartAll = false)
        assertEquals(0, finishedOnly.listIndexOf(DownloadsStop.ClearFinished))
        assertEquals(1, finishedOnly.listIndexOf(DownloadsStop.Row(9L)))
    }

    @Test
    fun `the active header names the furthest stage of its rows`() {
        assertEquals(
            com.nendo.argosy.R.string.downloads_section_header_moving,
            activeHeaderRes(listOf(DownloadState.DOWNLOADING, DownloadState.MOVING), bytesPerSecond = 10L)
        )
        assertEquals(
            com.nendo.argosy.R.string.downloads_section_header_extracting,
            activeHeaderRes(listOf(DownloadState.EXTRACTING), bytesPerSecond = 0L)
        )
        assertEquals(
            com.nendo.argosy.R.string.downloads_section_header_downloading,
            activeHeaderRes(listOf(DownloadState.DOWNLOADING), bytesPerSecond = 10L)
        )
        assertEquals(
            com.nendo.argosy.R.string.downloads_section_header_active,
            activeHeaderRes(listOf(DownloadState.PAUSED), bytesPerSecond = 0L)
        )
    }
}
