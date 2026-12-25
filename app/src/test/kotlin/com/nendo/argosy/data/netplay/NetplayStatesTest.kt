package com.nendo.argosy.data.netplay

import com.nendo.argosy.util.Logger
import com.swordfish.libretrodroid.GLRetroView
import io.mockk.Runs
import io.mockk.every
import io.mockk.just
import io.mockk.mockk
import io.mockk.mockkObject
import io.mockk.unmockkObject
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class NetplayStatesTest {
    private val view = mockk<GLRetroView>()
    private val game = LibretroRoomGame(view, FakeLibretroNetplayOps())
    private val logged = mutableListOf<Pair<String, Throwable?>>()

    @Before
    fun setUp() {
        mockkObject(Logger)
        every { Logger.warn(any(), any(), any()) } answers { logged += secondArg<String>() to thirdArg<Throwable?>() }
    }

    @After
    fun tearDown() = unmockkObject(Logger)

    @Test
    fun `a state the core throws on is logged with its frame and cause`() {
        val cause = IllegalStateException("no state")
        every { view.serializeState() } throws cause
        every { view.unserializeState(any()) } throws cause

        assertNull(game.save(41))
        assertFalse(game.load(byteArrayOf(1), 42))

        assertEquals(
            listOf("couldn't save the state at frame 41" to cause, "couldn't load the state of frame 42" to cause),
            logged.toList()
        )
    }

    @Test
    fun `an empty state and a refused one count as failures`() {
        every { view.serializeState() } returns ByteArray(0)
        every { view.unserializeState(any()) } returns false

        assertNull(game.save(41))
        assertFalse(game.load(byteArrayOf(1), 42))

        assertEquals(2, logged.size)
    }

    @Test
    fun `a core that fails on every frame is logged once in a while`() {
        every { view.serializeState() } returns ByteArray(0)

        for (frame in 0L until 2 * NetplayStates.QUIET_FRAMES) game.save(frame)

        assertEquals(
            listOf("couldn't save the state at frame 0", "couldn't save the state at frame ${NetplayStates.QUIET_FRAMES}"),
            logged.map { it.first }
        )
    }

    @Test
    fun `a state that works isn't logged`() {
        every { view.serializeState() } returns byteArrayOf(7)
        every { view.unserializeState(any()) } returns true

        assertArrayEquals(byteArrayOf(7), game.save(1))
        assertTrue(game.load(byteArrayOf(7), 1))

        assertTrue(logged.isEmpty())
    }
}
