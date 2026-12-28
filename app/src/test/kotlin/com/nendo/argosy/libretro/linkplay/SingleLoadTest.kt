package com.nendo.argosy.libretro.linkplay

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import kotlin.time.Duration.Companion.seconds

@OptIn(ExperimentalCoroutinesApi::class)
class SingleLoadTest {
    private val made = ArrayList<String>()
    private val isReady = CompletableDeferred<Boolean>()
    private val single = SingleLoad<String, String>(30.seconds) { shown ->
        made += shown
        SingleLoad.Loading("view of $shown", isReady)
    }

    @Test
    fun `a load after one that was cut short takes its view, not a second one`() = runTest {
        val first = launch { single.load("emerald") }
        runCurrent()
        first.cancel()
        val second = async { single.load("emerald") }
        runCurrent()
        isReady.complete(true)
        assertEquals("view of emerald", second.await())
        assertEquals(listOf("emerald"), made)
    }

    @Test
    fun `a screen never gets a second view for other games`() = runTest {
        isReady.complete(true)
        single.load("emerald")
        assertNull(single.load("ruby"))
        assertEquals(listOf("emerald"), made)
    }

    @Test
    fun `a view that isn't ready in time doesn't count`() = runTest {
        val loaded = async { single.load("emerald") }
        advanceTimeBy(31_000)
        assertNull(loaded.await())
    }
}
