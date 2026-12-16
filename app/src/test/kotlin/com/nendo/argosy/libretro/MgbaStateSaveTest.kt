package com.nendo.argosy.libretro

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder

private const val TAG_SAVEDATA = 2
private const val TAG_RTC = 4
private const val ENTRY_BYTES = 16

internal fun mgbaGbaState(save: ByteArray): ByteArray =
    mgbaState(0x0100000B, 0x61000, listOf(TAG_SAVEDATA to save, TAG_RTC to ByteArray(16) { 7 }))

private fun mgbaState(magic: Int, machineBytes: Int, entries: List<Pair<Int, ByteArray>>): ByteArray {
    val tableBytes = (entries.size + 1) * ENTRY_BYTES
    val buffer = ByteBuffer.allocate(machineBytes + tableBytes + entries.sumOf { it.second.size })
        .order(ByteOrder.LITTLE_ENDIAN)
    buffer.putInt(0, magic)
    var offset = machineBytes + tableBytes
    entries.forEachIndexed { index, (tag, data) ->
        buffer.position(machineBytes + index * ENTRY_BYTES)
        buffer.putInt(tag).putInt(data.size).putLong(offset.toLong())
        buffer.position(offset)
        buffer.put(data)
        offset += data.size
    }
    return buffer.array()
}

class MgbaStateSaveTest {

    private val save = ByteArray(1024) { it.toByte() }

    @Test
    fun `the save inside a GBA state is read`() {
        assertArrayEquals(save, MgbaStateSave.of(mgbaGbaState(save)))
    }

    @Test
    fun `the save inside a Game Boy state is read past an earlier entry`() {
        val state = mgbaState(0x00400003, 0x11800, listOf(1 to ByteArray(8), TAG_SAVEDATA to save))

        assertArrayEquals(save, MgbaStateSave.of(state))
    }

    @Test
    fun `a state without a save, another core's state and a cut-off state carry none`() {
        assertNull(MgbaStateSave.of(mgbaState(0x0100000B, 0x61000, listOf(TAG_RTC to ByteArray(16)))))
        assertNull(MgbaStateSave.of(ByteArray(0x70000) { 5 }))
        assertNull(MgbaStateSave.of(mgbaGbaState(save).copyOf(0x61000 + 64)))
        assertNull(MgbaStateSave.of(ByteArray(2)))
    }

    @Test
    fun `padding and clock bytes do not make two saves differ in either order`() {
        val padded = save + ByteArray(1024) { -1 }
        val clockA = save + ByteArray(48) { 1 }
        val clockB = save + ByteArray(48) { 2 }

        assertTrue(MgbaStateSave.sameCartridge(save, padded))
        assertTrue(MgbaStateSave.sameCartridge(padded, save))
        assertTrue(MgbaStateSave.sameCartridge(clockA, clockB))
    }

    @Test
    fun `one changed byte makes two saves differ`() {
        val changed = save.copyOf().also { it[1023] = 0 }

        assertFalse(MgbaStateSave.sameCartridge(save, changed))
        assertFalse(MgbaStateSave.sameCartridge(changed, save))
    }
}
