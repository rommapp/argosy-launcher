package com.nendo.argosy.hardware

import java.io.IOException
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class OpenRunningOrHomeTest {

    private var opened = 0
    private var wentHome = 0

    private fun openRunning(result: Boolean): () -> Boolean = {
        opened++
        result
    }

    private val goHome: () -> Unit = { wentHome++ }

    @Test
    fun `a cancelled refresh neither opens running games nor goes home`() = runTest {
        val job = launch {
            openRunningOrHome(
                refresh = { awaitCancellation() },
                openRunning = openRunning(true),
                goHome = goHome
            )
        }
        advanceUntilIdle()
        job.cancel()
        advanceUntilIdle()

        assertTrue(job.isCancelled)
        assertEquals(0, opened)
        assertEquals(0, wentHome)
    }

    @Test
    fun `a failed refresh goes home`() = runTest {
        openRunningOrHome(
            refresh = { throw IOException("dumpsys unreadable") },
            openRunning = openRunning(true),
            goHome = goHome
        )

        assertEquals(0, opened)
        assertEquals(1, wentHome)
    }

    @Test
    fun `running games open the running screen`() = runTest {
        openRunningOrHome(
            refresh = { listOf("game") },
            openRunning = openRunning(true),
            goHome = goHome
        )

        assertEquals(1, opened)
        assertEquals(0, wentHome)
    }

    @Test
    fun `running games that cannot be shown go home`() = runTest {
        openRunningOrHome(
            refresh = { listOf("game") },
            openRunning = openRunning(false),
            goHome = goHome
        )

        assertEquals(1, opened)
        assertEquals(1, wentHome)
    }

    @Test
    fun `no running games go home without opening`() = runTest {
        openRunningOrHome(
            refresh = { emptyList<String>() },
            openRunning = openRunning(true),
            goHome = goHome
        )

        assertEquals(0, opened)
        assertEquals(1, wentHome)
    }
}
