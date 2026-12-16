package com.nendo.argosy.hardware.autotune

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AutoTuneMemoryCodecTest {

    @Test
    fun `memory with floors, gaps and settled steps round-trips`() {
        val memory = AutoTuneMemory(
            floors = listOf(UnitFloor(3, 55, 2), null, null, UnitFloor(9, 88, 0)),
            settledSteps = listOf(5, null, 7, 11)
        )

        assertEquals(memory, AutoTuneMemoryCodec.decode(AutoTuneMemoryCodec.encode(memory)))
    }

    @Test
    fun `empty memory round-trips`() {
        val memory = AutoTuneMemory()

        assertEquals(memory, AutoTuneMemoryCodec.decode(AutoTuneMemoryCodec.encode(memory)))
    }

    @Test
    fun `text that does not parse decodes to nothing`() {
        listOf(null, "", "garbage", "1,2|3", "1,x,3|4", "-|x").forEach { text ->
            assertNull(text, AutoTuneMemoryCodec.decode(text))
        }
    }
}
