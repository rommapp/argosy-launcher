package com.nendo.argosy.data.netplay

import java.nio.ByteBuffer

/**
 * What the devices in a version 2 room send each other, beside the snapshots, pings and checks
 * they share with version 1.
 */
sealed class RoomPacket : NetplayPacket() {
    override val typeByte: Byte get() = TYPE_ROOM

    /**
     * The buttons known for the frames from [from] on, one [RoomFrame] per frame. [ack] is the
     * first frame the sender still needs, [live] the frame the match is at.
     */
    data class Inputs(val from: Long, val ack: Long, val live: Long, val frames: List<RoomFrame>) : RoomPacket() {
        override fun serialize(): ByteArray {
            val buffer = ByteBuffer.allocate(HEADER_BYTES + frames.sumOf { it.bytes })
                .put(typeByte).put(INPUTS).putLong(from).putLong(ack).putLong(live).put(frames.size.toByte())
            for (frame in frames) {
                buffer.put(frame.mask.toByte())
                frame.forEachPort { _, value -> buffer.putInt(value) }
            }
            return buffer.array()
        }
    }

    /**
     * Asks for the game from [next] on, or for its whole state when that is null.
     */
    data class Ready(val next: Long?) : RoomPacket() {
        override fun serialize(): ByteArray = buffer(READY, Long.SIZE_BYTES).putLong(next ?: NONE).array()
    }

    /**
     * Tells a device which controller it holds from frame [from] on, null for none. It is the only
     * player during [sole].
     */
    data class Seat(val turn: Int, val port: Int?, val from: Long, val sole: LongRange) : RoomPacket() {
        override fun serialize(): ByteArray = buffer(SEAT, Int.SIZE_BYTES + 1 + 3 * Long.SIZE_BYTES)
            .putInt(turn).put((port ?: NO_PORT).toByte()).putLong(from).putLong(sole.first).putLong(sole.last).array()
    }

    data class SeatAck(val turn: Int) : RoomPacket() {
        override fun serialize(): ByteArray = buffer(SEAT_ACK, Int.SIZE_BYTES).putInt(turn).array()
    }

    /**
     * Asks the host to give the sender's controller to [userId].
     */
    data class PassTo(val userId: String) : RoomPacket() {
        override fun serialize(): ByteArray {
            val id = userId.toByteArray()
            return buffer(PASS_TO, 1 + id.size).put(id.size.toByte()).put(id).array()
        }
    }

    protected fun buffer(kind: Byte, bytes: Int): ByteBuffer = ByteBuffer.allocate(2 + bytes).put(typeByte).put(kind)

    companion object {
        const val HEADER_BYTES = 2 + 3 * Long.SIZE_BYTES + 1
        const val MAX_FRAMES = 120
        const val MAX_PORTS = 8
        private const val INPUTS: Byte = 0
        private const val READY: Byte = 1
        private const val SEAT: Byte = 2
        private const val SEAT_ACK: Byte = 3
        private const val PASS_TO: Byte = 4
        private const val NONE = -1L
        private const val NO_PORT = -1

        internal fun read(buffer: ByteBuffer): RoomPacket? = when (val kind = buffer.get()) {
            INPUTS -> readInputs(buffer)
            READY -> Ready(buffer.long.takeIf { it >= 0 })
            SEAT -> readSeat(buffer)
            SEAT_ACK -> SeatAck(buffer.int)
            PASS_TO -> PassTo(String(ByteArray(buffer.get().toInt() and 0xFF).also(buffer::get)))
            else -> LockstepPacket.read(kind, buffer)
        }

        private fun readInputs(buffer: ByteBuffer): Inputs? {
            val from = buffer.long
            val ack = buffer.long
            val live = buffer.long
            val count = buffer.get().toInt()
            if (from < 0 || ack < 0 || live < 0 || count !in 0..MAX_FRAMES) return null
            return Inputs(from, ack, live, List(count) {
                RoomFrame().apply {
                    val mask = buffer.get().toInt() and 0xFF
                    for (port in 0 until MAX_PORTS) if (mask and (1 shl port) != 0) this[port] = buffer.int
                }
            })
        }

        private fun readSeat(buffer: ByteBuffer): Seat? {
            val turn = buffer.int
            val port = buffer.get().toInt()
            val from = buffer.long
            val sole = buffer.long..buffer.long
            if (from < 0 || port !in NO_PORT until MAX_PORTS) return null
            return Seat(turn, port.takeIf { it != NO_PORT }, from, sole)
        }
    }
}

/**
 * The buttons of one frame, for the controllers whose buttons are known.
 */
class RoomFrame {
    private val values = IntArray(RoomPacket.MAX_PORTS)
    var mask = 0
        private set

    val bytes: Int get() = 1 + Integer.bitCount(mask) * Int.SIZE_BYTES

    operator fun contains(port: Int): Boolean = mask and (1 shl port) != 0

    operator fun get(port: Int): Int = values[port]

    operator fun set(port: Int, value: Int) {
        values[port] = value
        mask = mask or (1 shl port)
    }

    inline fun forEachPort(action: (port: Int, value: Int) -> Unit) {
        for (port in 0 until RoomPacket.MAX_PORTS) if (port in this) action(port, this[port])
    }

    override fun equals(other: Any?): Boolean =
        other is RoomFrame && mask == other.mask && values.contentEquals(other.values)

    override fun hashCode(): Int = 31 * mask + values.contentHashCode()
}
