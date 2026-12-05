package com.nendo.argosy.data.social.uploader

import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class PlaySessionSyncTriggersTest {

    private val backfill: PlaySessionBackfill = mockk {
        coEvery { run() } returns PlaySessionBackfill.Summary(sent = 0, duplicates = 0, failed = 0)
    }
    private val pullScheduler: PlaySessionPullScheduler = mockk(relaxed = true)

    @Test
    fun `going to the background uploads the pending sessions without pulling`() = runTest {
        val triggers = PlaySessionSyncTriggers(
            backfill,
            pullScheduler,
            kotlinx.coroutines.CoroutineScope(UnconfinedTestDispatcher(testScheduler))
        )

        triggers.onAppBackground()

        coVerify(exactly = 1) { backfill.run() }
        verify(exactly = 0) { pullScheduler.requestIfDue() }
    }

    @Test
    fun `coming to the foreground asks for a pull within its interval without uploading`() = runTest {
        val triggers = PlaySessionSyncTriggers(
            backfill,
            pullScheduler,
            kotlinx.coroutines.CoroutineScope(UnconfinedTestDispatcher(testScheduler))
        )

        triggers.onAppForeground()

        verify(exactly = 1) { pullScheduler.requestIfDue() }
        coVerify(exactly = 0) { backfill.run() }
    }
}
