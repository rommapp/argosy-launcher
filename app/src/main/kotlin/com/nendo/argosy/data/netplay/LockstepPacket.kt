package com.nendo.argosy.data.netplay

import org.json.JSONObject
import java.nio.ByteBuffer

/**
 * What two devices running the same frames send each other, beside the snapshots and pings they
 * share with the other drivers.
 */
sealed class LockstepPacket : RoomPacket() {

    /**
     * The sender's input for the frames from [from] on, [width] numbers per frame in [values].
     * [ack] is the first frame whose input the sender still needs.
     */
    class Inputs(val from: Long, val ack: Long, val width: Int, val values: IntArray) : LockstepPacket() {
        val frames: Int get() = values.size / width

        override fun serialize(): ByteArray =
            buffer(INPUTS, 2 * Long.SIZE_BYTES + 2 + values.size * Int.SIZE_BYTES)
                .putLong(from).putLong(ack).put(width.toByte()).put(frames.toByte())
                .apply { values.forEach(::putInt) }.array()
    }

    data object StartLoaded : LockstepPacket() {
        override fun serialize(): ByteArray = buffer(START_LOADED, 0).array()
    }

    /**
     * The sender's checksum of the game as frame [frame] begins.
     */
    data class Check(val frame: Long, val checksum: Long) : LockstepPacket() {
        override fun serialize(): ByteArray = buffer(CHECK, 2 * Long.SIZE_BYTES).putLong(frame).putLong(checksum).array()
    }

    /**
     * The sender can't make or load the shared start.
     */
    data object CannotStart : LockstepPacket() {
        override fun serialize(): ByteArray = buffer(CANNOT_START, 0).array()
    }

    data object GamesDiffer : LockstepPacket() {
        override fun serialize(): ByteArray = buffer(GAMES_DIFFER, 0).array()
    }

    /**
     * What [SaveAgreement] sends about the saves both games hold at frame [frame]. The guest
     * prepares, the host decides, and the guest knows.
     */
    sealed class Save : LockstepPacket() {
        abstract val frame: Long
    }

    data class SavePrepared(override val frame: Long, val checksum: Long) : Save() {
        override fun serialize(): ByteArray =
            buffer(SAVE_PREPARED, 2 * Long.SIZE_BYTES).putLong(frame).putLong(checksum).array()
    }

    data class SaveDecided(override val frame: Long) : Save() {
        override fun serialize(): ByteArray = buffer(SAVE_DECIDED, Long.SIZE_BYTES).putLong(frame).array()
    }

    data class SaveKnown(override val frame: Long) : Save() {
        override fun serialize(): ByteArray = buffer(SAVE_KNOWN, Long.SIZE_BYTES).putLong(frame).array()
    }

    /**
     * The game the sender brings, and its [answer] to the receiver's once it has checked that.
     * [match] is the lowest number the sender can give the match, and [clock] the sender's time, or
     * null when the one that came can't be right.
     */
    data class Card(val game: LinkGameCard, val answer: LinkAnswer?, val match: Int, val clock: PlayerClock?) : LockstepPacket() {
        override fun serialize(): ByteArray {
            val text = game.toJson().put("clock", clock?.toJson() ?: JSONObject.NULL).toString().toByteArray()
            return buffer(CARD, 1 + Int.SIZE_BYTES + text.size).put(answer?.wire ?: NO_ANSWER).putInt(match).put(text).array()
        }
    }

    companion object {
        const val MAX_WIDTH = 4
        const val MAX_FRAMES = 60
        private const val INPUTS: Byte = 0x10
        private const val START_LOADED: Byte = 0x11
        private const val CHECK: Byte = 0x12
        private const val GAMES_DIFFER: Byte = 0x13
        private const val SAVE_PREPARED: Byte = 0x14
        private const val SAVE_DECIDED: Byte = 0x15
        private const val SAVE_KNOWN: Byte = 0x16
        private const val CARD: Byte = 0x17
        private const val CANNOT_START: Byte = 0x18
        private const val NO_ANSWER: Byte = 0

        internal fun read(kind: Byte, buffer: ByteBuffer): LockstepPacket? = when (kind) {
            INPUTS -> readInputs(buffer)
            START_LOADED -> StartLoaded
            CHECK -> Check(buffer.long, buffer.long).takeIf { it.frame >= 0 }
            GAMES_DIFFER -> GamesDiffer
            CANNOT_START -> CannotStart
            SAVE_PREPARED -> SavePrepared(buffer.long, buffer.long)
            SAVE_DECIDED -> SaveDecided(buffer.long)
            SAVE_KNOWN -> SaveKnown(buffer.long)
            CARD -> readCard(buffer)
            else -> null
        }

        private fun readCard(buffer: ByteBuffer): Card? {
            val answer = LinkAnswer.of(buffer.get())
            val match = buffer.int.takeIf { it > 0 } ?: return null
            val text = ByteArray(buffer.remaining()).also(buffer::get)
            return runCatching {
                val json = JSONObject(String(text))
                Card(LinkGameCard.of(json), answer, match, PlayerClock.of(json.optJSONObject("clock")))
            }.getOrNull()
        }

        private fun readInputs(buffer: ByteBuffer): Inputs? {
            val from = buffer.long
            val ack = buffer.long
            val width = buffer.get().toInt()
            val frames = buffer.get().toInt()
            if (from < 0 || ack < 0 || width !in 1..MAX_WIDTH || frames !in 0..MAX_FRAMES) return null
            return Inputs(from, ack, width, IntArray(width * frames) { buffer.int })
        }
    }
}
