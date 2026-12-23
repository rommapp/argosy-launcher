package com.nendo.argosy.libretro

import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CoreGateTest {

    @Test
    fun serializeBeforeDestroyRuns() {
        val gate = CoreGate()

        val result = gate.withLiveCore { 42 }

        assertEquals(42, result)
        assertFalse(gate.isDestroyed)
    }

    @Test
    fun serializeAfterDestroyIsRefused() {
        val gate = CoreGate()
        var released = 0
        gate.destroy { released++ }
        val ran = AtomicBoolean(false)

        val result = gate.withLiveCore { ran.set(true) }

        assertNull(result)
        assertFalse(ran.get())
        assertTrue(gate.isDestroyed)
        assertEquals(1, released)
    }

    @Test
    fun destroyReleasesTheCoreOnce() {
        val gate = CoreGate()
        var released = 0

        gate.destroy { released++ }
        gate.destroy { released++ }

        assertEquals(1, released)
    }

    @Test
    fun destroyWaitsForAnInFlightSerialize() {
        val gate = CoreGate()
        val serializeEntered = CountDownLatch(1)
        val finishSerialize = CountDownLatch(1)
        val serializeFinished = AtomicBoolean(false)
        val releasedAfterSerialize = AtomicBoolean(false)

        val saver = Thread {
            gate.withLiveCore {
                serializeEntered.countDown()
                finishSerialize.await(5, TimeUnit.SECONDS)
                serializeFinished.set(true)
            }
        }
        saver.start()
        assertTrue(serializeEntered.await(5, TimeUnit.SECONDS))

        val destroyer = Thread { gate.destroy { releasedAfterSerialize.set(serializeFinished.get()) } }
        destroyer.start()
        destroyer.join(200)
        assertTrue(destroyer.isAlive)
        assertFalse(gate.isDestroyed)

        finishSerialize.countDown()
        destroyer.join(5_000)
        saver.join(5_000)

        assertFalse(destroyer.isAlive)
        assertTrue(releasedAfterSerialize.get())
        assertTrue(gate.isDestroyed)
    }

    @Test
    fun destroyWaitsForAnOpenReservationAndItsSave() {
        val gate = CoreGate()
        val reservation = gate.reserve()
        val saved = AtomicBoolean(false)
        val releasedAfterSave = AtomicBoolean(false)

        val destroyer = Thread { gate.destroy { releasedAfterSave.set(saved.get()) } }
        destroyer.start()
        destroyer.join(200)
        assertTrue(destroyer.isAlive)

        val result = gate.withLiveCore { saved.set(true) }
        reservation.release()
        destroyer.join(5_000)

        assertEquals(Unit, result)
        assertFalse(destroyer.isAlive)
        assertTrue(releasedAfterSave.get())
        assertTrue(gate.isDestroyed)
    }

    @Test
    fun aScreenClosedDuringAReservedLoadWaitsForItToFinish() {
        val gate = CoreGate()
        val loadEntered = CountDownLatch(1)
        val finishLoad = CountDownLatch(1)
        val loaded = AtomicBoolean(false)
        val releasedAfterLoad = AtomicBoolean(false)
        val screen = CoroutineScope(Dispatchers.Default)
        screen.launch {
            gate.reserveOffMain {
                loadEntered.countDown()
                finishLoad.await(5, TimeUnit.SECONDS)
                loaded.set(true)
            }
        }
        assertTrue(loadEntered.await(5, TimeUnit.SECONDS))
        screen.cancel()

        val destroyer = Thread { gate.destroy { releasedAfterLoad.set(loaded.get()) } }
        destroyer.start()
        destroyer.join(200)
        assertTrue(destroyer.isAlive)

        finishLoad.countDown()
        destroyer.join(5_000)
        assertFalse(destroyer.isAlive)
        assertTrue(releasedAfterLoad.get())
    }

    @Test
    fun releasingAReservationTwiceDoesNotUnblockAnother() {
        val gate = CoreGate()
        val first = gate.reserve()
        val second = gate.reserve()
        first.release()
        first.release()

        val destroyer = Thread { gate.destroy {} }
        destroyer.start()
        destroyer.join(200)
        assertTrue(destroyer.isAlive)

        second.release()
        destroyer.join(5_000)
        assertFalse(destroyer.isAlive)
        assertTrue(gate.isDestroyed)
    }
}
