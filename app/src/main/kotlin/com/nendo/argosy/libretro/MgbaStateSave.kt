package com.nendo.argosy.libretro

import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * The cartridge save inside an mGBA save state. The core writes it into every state and leaves it
 * out when loading one (libretro/mgba `src/platform/libretro/libretro.c`, retro_unserialize).
 *
 * Layout: a fixed-size machine state, then 16-byte little-endian entries of tag, size and absolute
 * offset, ended by tag 0 (`src/core/serialize.c`, mStateExtdataSerialize).
 */
object MgbaStateSave {

    private const val VERSION_MASK = 0xFF.inv()
    private const val GBA_MAGIC = 0x01000000
    private const val GBA_STATE_BYTES = 0x61000
    private const val GB_MAGIC = 0x00400000
    private const val GB_STATE_BYTES = 0x11800
    private const val ENTRY_BYTES = 16
    private const val TAG_END = 0
    private const val TAG_SAVEDATA = 2
    private const val SMALLEST_BANK_BYTES = 512

    /**
     * The save [state] carries, or null when it is not an mGBA state or carries none.
     */
    fun of(state: ByteArray): ByteArray? {
        if (state.size < Int.SIZE_BYTES) return null
        val buffer = ByteBuffer.wrap(state).order(ByteOrder.LITTLE_ENDIAN)
        var entry = when (buffer.getInt(0) and VERSION_MASK) {
            GBA_MAGIC -> GBA_STATE_BYTES
            GB_MAGIC -> GB_STATE_BYTES
            else -> return null
        }
        while (entry + ENTRY_BYTES <= state.size) {
            val tag = buffer.getInt(entry)
            if (tag == TAG_END) return null
            if (tag == TAG_SAVEDATA) {
                val size = buffer.getInt(entry + 4)
                val offset = buffer.getLong(entry + 8)
                if (size <= 0 || offset < 0 || offset > state.size - size) return null
                return state.copyOfRange(offset.toInt(), offset.toInt() + size)
            }
            entry += ENTRY_BYTES
        }
        return null
    }

    /**
     * Whether two saves hold the same cartridge memory. Padding and the clock bytes that follow a
     * Game Boy save change its length, and only the whole banks both sides have are compared.
     */
    fun sameCartridge(a: ByteArray, b: ByteArray): Boolean {
        val shared = minOf(a.size, b.size)
        val compared = if (shared < SMALLEST_BANK_BYTES) shared else shared - shared % SMALLEST_BANK_BYTES
        return (0 until compared).all { a[it] == b[it] }
    }
}
