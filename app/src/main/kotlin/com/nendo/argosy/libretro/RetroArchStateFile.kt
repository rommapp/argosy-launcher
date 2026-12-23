package com.nendo.argosy.libretro

/**
 * RetroArch's save state file, which RomM's web player also writes: `RASTATE` and a version byte,
 * then blocks of a four character name, a little-endian size and the data padded to eight bytes.
 * The `MEM ` block is the state the core wrote (RetroArch `tasks/task_save.c`).
 */
object RetroArchStateFile {
    private val MAGIC = "RASTATE".toByteArray(Charsets.US_ASCII)
    private const val CORE_STATE_BLOCK = "MEM "
    private const val BLOCK_HEADER_BYTES = 8
    private const val ALIGNMENT = 8

    /**
     * Where the core's own state starts when its block comes first, as RetroArch writes it.
     */
    const val CORE_STATE_OFFSET = 16

    /**
     * The state the core wrote inside [data], or [data] itself when it isn't a RetroArch file or
     * holds no complete core state.
     */
    fun coreStateIn(data: ByteArray): ByteArray {
        if (!isRetroArchFile(data)) return data
        var offset = MAGIC.size + 1L
        while (offset + BLOCK_HEADER_BYTES <= data.size) {
            val block = offset.toInt()
            val start = block + BLOCK_HEADER_BYTES
            val size = sizeAt(data, block + CORE_STATE_BLOCK.length)
            if (size > data.size - start) return data
            if (blockName(data, block) == CORE_STATE_BLOCK) {
                return if (size == 0L) data else data.copyOfRange(start, start + size.toInt())
            }
            offset = start + (size + ALIGNMENT - 1) / ALIGNMENT * ALIGNMENT
        }
        return data
    }

    fun startsWithCoreState(head: ByteArray): Boolean =
        isRetroArchFile(head) && head.size >= CORE_STATE_OFFSET && blockName(head, MAGIC.size + 1) == CORE_STATE_BLOCK

    private fun isRetroArchFile(data: ByteArray): Boolean =
        data.size > MAGIC.size && MAGIC.indices.all { data[it] == MAGIC[it] }

    private fun blockName(data: ByteArray, at: Int): String =
        String(data, at, CORE_STATE_BLOCK.length, Charsets.US_ASCII)

    private fun sizeAt(data: ByteArray, at: Int): Long =
        (0 until Int.SIZE_BYTES).sumOf { (data[at + it].toLong() and 0xFF) shl (Byte.SIZE_BITS * it) }
}
