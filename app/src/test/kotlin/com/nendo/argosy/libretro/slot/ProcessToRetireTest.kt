package com.nendo.argosy.libretro.slot

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ProcessToRetireTest {

    private val hostPid = 4321

    private fun slotWithPid(pid: Int) = LiveSlot(
        slotIndex = 1,
        pid = pid,
        taskId = 2001,
        gameId = 1L,
        variantFileId = null,
        platformSlug = "snes",
        startedAtMillis = 0L,
        hardcore = false
    )

    @Test
    fun `a slot process with its own pid is retired`() {
        assertEquals(1234, processToRetire(slotWithPid(1234), hostPid))
    }

    @Test
    fun `a slot with pid zero retires nothing`() {
        assertNull(processToRetire(slotWithPid(0), hostPid))
    }

    @Test
    fun `a slot with a negative pid retires nothing`() {
        assertNull(processToRetire(slotWithPid(-1), hostPid))
    }

    @Test
    fun `a slot reporting the host's own pid never retires the host`() {
        assertNull(processToRetire(slotWithPid(hostPid), hostPid))
    }
}
