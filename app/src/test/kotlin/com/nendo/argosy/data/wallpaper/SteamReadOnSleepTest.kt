package com.nendo.argosy.data.wallpaper

import kotlinx.coroutines.delay
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SteamReadOnSleepTest {

    private val onSleep = SteamReadOnSleep(budgetMs = 1_000L)
    private var asked = 0

    private suspend fun sleep(isDue: Boolean = true, answers: Boolean = true): Boolean =
        onSleep.read(isDue = { isDue }, ask = { asked++; answers })

    @Test
    fun `sleeping again without unlocking the device asks nothing`() = runTest {
        assertTrue(sleep())
        assertFalse(sleep())

        assertEquals(1, asked)
    }

    @Test
    fun `playing again asks on the next sleep`() = runTest {
        sleep()
        onSleep.onPlay()

        assertTrue(sleep())
        assertEquals(2, asked)
    }

    @Test
    fun `a sleep inside the wait asks nothing and a later one still asks`() = runTest {
        assertFalse(sleep(isDue = false))
        assertEquals(0, asked)

        assertTrue(sleep(isDue = true))
        assertEquals(1, asked)
    }

    @Test
    fun `a read that fails is not repeated until the next play`() = runTest {
        assertFalse(sleep(answers = false))
        assertFalse(sleep())

        assertEquals(1, asked)
    }

    @Test
    fun `a read over its budget counts as no answer`() = runTest {
        val read = onSleep.read(isDue = { true }, ask = { delay(5_000L); true })

        assertFalse(read)
    }
}
