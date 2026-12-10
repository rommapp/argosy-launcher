package com.nendo.argosy.core.notification

import android.content.Context
import com.nendo.argosy.data.download.DownloadManager
import com.nendo.argosy.data.download.DownloadProgress
import com.nendo.argosy.data.download.DownloadQueueState
import com.nendo.argosy.data.download.DownloadState
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class DownloadNotificationObserverTest {

    private val state = MutableStateFlow(DownloadQueueState())
    private val downloadManager = mockk<DownloadManager> { every { state } returns this@DownloadNotificationObserverTest.state }
    private val notifications = mockk<NotificationManager>(relaxed = true)
    private val observer = DownloadNotificationObserver(mockk<Context>(relaxed = true), downloadManager, notifications)

    private fun row(gameId: Long, state: DownloadState) = DownloadProgress(
        id = gameId,
        gameId = gameId,
        rommId = gameId,
        fileName = "game$gameId.gba",
        gameTitle = "Game $gameId",
        platformSlug = "gba",
        coverPath = null,
        bytesDownloaded = 0,
        totalBytes = 100,
        state = state
    )

    private fun assertFailureNotices(gameId: Long, count: Int) {
        verify(exactly = count) {
            notifications.show(
                title = any(), subtitle = any(), type = NotificationType.ERROR, images = any(), platformSlug = any(),
                duration = any(), key = "download-$gameId", immediate = any(), accentColor = any(), category = any()
            )
        }
    }

    @Test
    fun `a download restored already failed is not announced again`() = runTest(UnconfinedTestDispatcher()) {
        val scope = CoroutineScope(coroutineContext + Job())
        observer.observe(scope)

        state.value = DownloadQueueState(completed = listOf(row(1, DownloadState.FAILED)))
        state.value = state.value.copy(queue = listOf(row(2, DownloadState.QUEUED)))

        assertFailureNotices(gameId = 1, count = 0)
        scope.cancel()
    }

    @Test
    fun `a download that fails while queued is announced`() = runTest(UnconfinedTestDispatcher()) {
        val scope = CoroutineScope(coroutineContext + Job())
        observer.observe(scope)

        state.value = DownloadQueueState(queue = listOf(row(2, DownloadState.QUEUED)))
        state.value = DownloadQueueState(completed = listOf(row(2, DownloadState.FAILED)))

        assertFailureNotices(gameId = 2, count = 1)
        scope.cancel()
    }
}
