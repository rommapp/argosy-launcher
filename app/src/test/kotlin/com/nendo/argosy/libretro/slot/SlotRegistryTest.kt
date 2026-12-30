package com.nendo.argosy.libretro.slot

import io.mockk.mockk
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SlotRegistryTest {

    private fun slot(index: Int, platform: String) = LiveSlot(
        slotIndex = index,
        pid = 1000 + index,
        taskId = 2000 + index,
        gameId = index.toLong(),
        variantFileId = null,
        platformSlug = platform,
        startedAtMillis = 0L,
        hardcore = false
    )

    private fun registryWith(vararg slots: LiveSlot) = SlotRegistry().apply {
        slots.forEach { put(it, mockk(relaxed = true)) }
    }

    @Test
    fun `a frozen game that never answers the close request is stopped, without a crash notice`() = runTest {
        val frozen = slot(1, "snes")
        val registry = registryWith(frozen)
        val reported = mutableListOf<LiveSlot>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { registry.died.toList(reported) }
        val stopped = mutableListOf<Int>()

        assertTrue(registry.close(1) { stopped += it })
        registry.reportDied(frozen)

        assertEquals(listOf(frozen.pid), stopped)
        assertTrue(reported.isEmpty())
    }

    @Test
    fun `a game that closes when asked is left to finish on its own`() = runTest {
        val registry = registryWith(slot(1, "snes"))
        val stopped = mutableListOf<Int>()
        launch { delay(500); registry.remove(1) }

        assertTrue(registry.close(1) { stopped += it })

        assertTrue(stopped.isEmpty())
    }

    @Test
    fun `a game on screen is never stopped, however long its own close takes`() = runTest {
        val registry = registryWith(slot(1, "snes"))
        val stopped = mutableListOf<Int>()
        ResumedGameRouter.claim(ResumedGameRouter.ownerOf(1), ResumedGameCalls({}, {}, {}))
        try {
            assertTrue(registry.close(1) { stopped += it })
        } finally {
            ResumedGameRouter.release(ResumedGameRouter.ownerOf(1))
        }

        assertTrue(stopped.isEmpty())
    }

    @Test
    fun `heavy platforms weigh two and the rest one, aliases included`() {
        assertEquals(2, GameSlots.weightOf("ngc"))
        assertEquals(2, GameSlots.weightOf("ps2"))
        assertEquals(2, GameSlots.weightOf("dc"))
        assertEquals(1, GameSlots.weightOf("snes"))
        assertEquals(1, GameSlots.weightOf(null))
    }

    @Test
    fun `an empty pool hands out the first slot`() {
        assertEquals(1, SlotRegistry().freeSlotFor("snes"))
    }

    @Test
    fun `the lowest free slot is reused after a game closes`() {
        val registry = registryWith(slot(1, "snes"), slot(2, "nes"), slot(3, "gba"))
        registry.remove(2)
        assertEquals(2, registry.freeSlotFor("snes"))
    }

    @Test
    fun `five light games fill the pool`() {
        val registry = registryWith(slot(1, "snes"), slot(2, "nes"), slot(3, "gba"), slot(4, "gb"), slot(5, "genesis"))
        assertNull(registry.freeSlotFor("snes"))
    }

    @Test
    fun `a heavy game needs two free units`() {
        val registry = registryWith(slot(1, "snes"), slot(2, "nes"), slot(3, "gba"), slot(4, "gb"))
        assertEquals(5, registry.freeSlotFor("snes"))
        assertNull(registry.freeSlotFor("gc"))
    }

    @Test
    fun `two heavy games and one light one fill the pool`() {
        val registry = registryWith(slot(1, "gc"), slot(2, "ps2"))
        assertEquals(3, registry.freeSlotFor("snes"))
        assertNull(registryWith(slot(1, "gc"), slot(2, "ps2"), slot(3, "snes")).freeSlotFor("nes"))
    }
}
