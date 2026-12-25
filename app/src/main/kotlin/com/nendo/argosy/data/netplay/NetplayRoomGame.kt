package com.nendo.argosy.data.netplay

import com.swordfish.libretrodroid.GLRetroView
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.net.InetSocketAddress

/**
 * The running game, as [NetplayRoomDriver] drives it.
 */
interface RoomGame {
    fun save(): ByteArray?
    fun load(state: ByteArray): Boolean
    fun buttons(): Int
    fun step(inputs: IntArray)
    fun redraw()
}

class LibretroRoomGame(
    private val retroView: GLRetroView,
    private val ops: LibretroNetplayOps = RealLibretroNetplayOps
) : RoomGame {
    override fun save(): ByteArray? = runCatching { retroView.serializeState() }.getOrNull()

    override fun load(state: ByteArray): Boolean = runCatching { retroView.unserializeState(state) }.getOrDefault(false)

    override fun buttons(): Int = ops.getInputPortBitmask(0)

    override fun step(inputs: IntArray) {
        inputs.forEachIndexed(ops::setInputPortState)
        ops.stepForNetplay(retroView)
    }

    override fun redraw() = ops.renderFrameOnly()
}

/**
 * A direct connection that is up, to the person [userId].
 */
interface RoomLink {
    val userId: String
    val incoming: Flow<NetplayPacket>
    suspend fun send(packet: NetplayPacket)
    fun close()
}

class TransportRoomLink(
    override val userId: String,
    private val transport: NetplayTransport,
    initialAddress: InetSocketAddress
) : RoomLink {
    @Volatile private var address = initialAddress

    override val incoming: Flow<NetplayPacket> = transport.incomingPackets.map {
        address = it.source
        it.packet
    }

    override suspend fun send(packet: NetplayPacket) = transport.send(address, packet)

    override fun close() = transport.close()
}
