package com.nendo.argosy.data.sync

import android.content.Context
import androidx.work.ListenableWorker
import androidx.work.WorkerParameters
import com.nendo.argosy.data.preferences.AccountSwitchMarkerStore
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test

class SocialSyncWorkerTest {

    private val coordinator: SocialSyncCoordinator = mockk()
    private val markerStore: AccountSwitchMarkerStore = mockk {
        every { isSwitching() } returns false
    }

    private fun worker() = SocialSyncWorker(
        mockk<Context>(relaxed = true),
        mockk<WorkerParameters>(relaxed = true),
        coordinator,
        markerStore
    )

    @Test
    fun `no social account succeeds without retrying and never drains`() = runBlocking {
        coEvery { coordinator.discardQueueWithoutSocialAccount() } returns false

        val result = worker().doWork()

        assertEquals(ListenableWorker.Result.success(), result)
        coVerify(exactly = 1) { coordinator.discardQueueWithoutSocialAccount() }
        coVerify(exactly = 0) { coordinator.processQueue() }
    }

    @Test
    fun `a social account that is not connected still retries`() = runBlocking {
        coEvery { coordinator.discardQueueWithoutSocialAccount() } returns true
        coEvery { coordinator.processQueue() } returns SocialSyncCoordinator.ProcessResult.NotConnected

        val result = worker().doWork()

        assertEquals(ListenableWorker.Result.retry(), result)
    }

    @Test
    fun `a social account drains the queue and succeeds`() = runBlocking {
        coEvery { coordinator.discardQueueWithoutSocialAccount() } returns true
        coEvery { coordinator.processQueue() } returns SocialSyncCoordinator.ProcessResult.Completed(2, 0)

        val result = worker().doWork()

        assertEquals(ListenableWorker.Result.success(), result)
    }
}
