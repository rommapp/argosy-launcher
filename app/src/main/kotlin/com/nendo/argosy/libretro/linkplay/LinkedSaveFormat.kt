package com.nendo.argosy.libretro.linkplay

import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Moves a player's save between the core they normally use and the one a link match runs on.
 */
object LinkedSaveFormat {

    private const val EMPTY: Byte = -1
    private const val START_BYTES = 8
    private const val FIELD_BYTES = 48
    private const val FIELDS = 5
    private const val HALTED = 0x40
    private const val HIGH_DAY = 0x01
    private const val DAYS = 512L
    private const val SECONDS_PER_DAY = 86_400L

    /**
     * The match's save cut to [ownSize], the size of the player's own file, when everything past it
     * is empty. A save with anything there stays whole.
     */
    fun toOwnSize(save: ByteArray, ownSize: Int): ByteArray =
        if (ownSize in 1 until save.size && (ownSize until save.size).all { save[it] == EMPTY }) save.copyOf(ownSize) else save

    /**
     * When the cartridge clock in a core's clock file began, in seconds since 1970, or null for a
     * file this can't read. Gambatte keeps that moment itself. mGBA keeps the clock's five numbers,
     * twice, and the moment it wrote them.
     */
    fun clockStart(file: ByteArray): Long? {
        val data = ByteBuffer.wrap(file).order(ByteOrder.LITTLE_ENDIAN)
        return when (file.size) {
            START_BYTES -> data.long
            FIELD_BYTES -> {
                val (seconds, minutes, hours, days) = List(FIELDS - 1) { data.int.toLong() }
                val high = data.int
                if (high and HALTED != 0) return null
                val allDays = days + if (high and HIGH_DAY != 0) DAYS / 2 else 0
                data.getLong(FIELD_BYTES - Long.SIZE_BYTES) -
                    (allDays * SECONDS_PER_DAY + hours * 3600 + minutes * 60 + seconds)
            }
            else -> null
        }
    }

    /**
     * A clock file like [original] for a clock that began at [start], or null for an unknown kind.
     */
    fun clockFile(start: Long, original: ByteArray, now: Long): ByteArray? {
        val out = ByteBuffer.allocate(original.size).order(ByteOrder.LITTLE_ENDIAN)
        return when (original.size) {
            START_BYTES -> out.putLong(start).array()
            FIELD_BYTES -> {
                val elapsed = (now - start).coerceAtLeast(0) % (DAYS * SECONDS_PER_DAY)
                val days = elapsed / SECONDS_PER_DAY
                val fields = listOf(
                    elapsed % 60, elapsed / 60 % 60, elapsed / 3600 % 24, days % (DAYS / 2), days / (DAYS / 2)
                )
                repeat(2) { fields.forEach { out.putInt(it.toInt()) } }
                out.putLong(now).array()
            }
            else -> null
        }
    }
}
