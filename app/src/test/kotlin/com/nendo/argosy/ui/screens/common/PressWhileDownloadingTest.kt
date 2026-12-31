package com.nendo.argosy.ui.screens.common

import com.nendo.argosy.data.download.DownloadManager
import com.nendo.argosy.data.download.DownloadProgress
import com.nendo.argosy.data.download.DownloadQueueState
import com.nendo.argosy.ui.theme.PixelLook
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.After
import org.junit.Test

class PressWhileDownloadingTest {

    private val running = mockk<DownloadProgress> {
        every { gameId } returns 1L
        every { rommId } returns 10L
    }
    private val manager = mockk<DownloadManager>(relaxed = true) {
        every { state } returns MutableStateFlow(DownloadQueueState(activeDownloads = listOf(running)))
    }
    private val actions = GameDownloadActions(mockk(), manager, mockk(), mockk())

    @After
    fun takeOff() {
        PixelLook.isOn = false
    }

    @Test
    fun `the 16-bit look pauses that game's download`() {
        PixelLook.isOn = true

        actions.pressWhileDownloading(1L, isExtracting = false)
        actions.pressWhileDownloading(2L, isExtracting = false)

        verify(exactly = 1) { manager.pauseDownload(any()) }
        verify { manager.pauseDownload(10L) }
    }

    @Test
    fun `nothing stops while files are unpacked, or in the normal look`() {
        PixelLook.isOn = true
        actions.pressWhileDownloading(1L, isExtracting = true)
        PixelLook.isOn = false
        actions.pressWhileDownloading(1L, isExtracting = false)

        verify(exactly = 0) { manager.pauseDownload(any()) }
    }
}
