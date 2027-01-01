package com.nendo.argosy.ui.common

import com.nendo.argosy.data.download.DownloadState
import com.nendo.argosy.ui.screens.home.GameDownloadIndicator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DownloadShownStateTest {

    @Test
    fun `the queue states fold into the shown states`() {
        val expected = mapOf(
            DownloadState.QUEUED to DownloadShownState.QUEUED,
            DownloadState.WAITING_FOR_STORAGE to DownloadShownState.NEEDS_ATTENTION,
            DownloadState.CONVERTING to DownloadShownState.CONVERTING,
            DownloadState.DOWNLOADING to DownloadShownState.DOWNLOADING,
            DownloadState.RETRYING to DownloadShownState.STALLED,
            DownloadState.WAITING_FOR_NETWORK to DownloadShownState.STALLED,
            DownloadState.EXTRACTING to DownloadShownState.EXTRACTING,
            DownloadState.MOVING to DownloadShownState.EXTRACTING,
            DownloadState.PAUSED to DownloadShownState.PAUSED,
            DownloadState.COMPLETED to DownloadShownState.INSTALLED,
            DownloadState.FAILED to DownloadShownState.NEEDS_ATTENTION,
            DownloadState.CANCELLED to DownloadShownState.NOT_DOWNLOADED
        )
        assertEquals(DownloadState.entries.toSet(), expected.keys)
        expected.forEach { (state, shown) -> assertEquals("$state", shown, state.shownState()) }
    }

    @Test
    fun `a download waiting on the server is stalled`() {
        assertEquals(DownloadShownState.STALLED, DownloadState.DOWNLOADING.shownState(isAwaitingServer = true))
        assertEquals(DownloadShownState.QUEUED, DownloadState.QUEUED.shownState(isAwaitingServer = true))
    }

    @Test
    fun `an indicator carries its queue state back out`() {
        DownloadState.entries.forEach { state ->
            val indicator = state.toIndicator(progressPercent = 0.4f, extractionPercent = 0.7f)
            val want = state.shownState().takeUnless { it == DownloadShownState.INSTALLED }
                ?: DownloadShownState.NOT_DOWNLOADED
            assertEquals("$state", want, indicator.shownState())
        }
    }

    @Test
    fun `a stalled indicator still counts as a download in flight and a failed one does not`() {
        val stalled = DownloadState.RETRYING.toIndicator(0.4f, 0f)
        assertTrue(stalled.isDownloading)
        assertTrue(stalled.isShown)
        assertEquals(0.4f, stalled.progress)

        val failed = DownloadState.FAILED.toIndicator(0.4f, 0f)
        assertFalse(failed.isShown)
        assertTrue(failed.hasMark)
        assertFalse(GameDownloadIndicator.NONE.hasMark)
    }

    @Test
    fun `extraction reports the extraction fraction`() {
        assertEquals(0.7f, DownloadState.EXTRACTING.toIndicator(0.4f, 0.7f).progress)
        assertEquals(0.7f, DownloadState.MOVING.toIndicator(0.4f, 0.7f).progress)
    }

    @Test
    fun `a game with no queue entry is installed or not downloaded`() {
        assertEquals(DownloadShownState.INSTALLED, GameDownloadIndicator.NONE.shownState(isDownloaded = true))
        assertEquals(DownloadShownState.NOT_DOWNLOADED, GameDownloadIndicator.NONE.shownState(isDownloaded = false))
        assertEquals(
            DownloadShownState.PAUSED,
            GameDownloadIndicator(isPaused = true).shownState(isDownloaded = true)
        )
    }

    @Test
    fun `the cover fills for a part-finished copy and moves only while work proceeds`() {
        val fills = DownloadShownState.entries.filter { it.fillsCover }.toSet()
        assertEquals(
            setOf(
                DownloadShownState.QUEUED,
                DownloadShownState.CONVERTING,
                DownloadShownState.DOWNLOADING,
                DownloadShownState.STALLED,
                DownloadShownState.EXTRACTING,
                DownloadShownState.PAUSED
            ),
            fills
        )
        assertFalse(DownloadShownState.STALLED.fillMoves)
        assertFalse(DownloadShownState.PAUSED.fillMoves)
        assertTrue(DownloadShownState.DOWNLOADING.fillMoves)
    }
}
