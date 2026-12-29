package com.nendo.argosy.data.netplay

/**
 * This player's save as frame [frame] ends, at a moment when neither game is writing. [checksum]
 * covers both players' saves, so it is the same on both devices.
 */
class SaveMoment(val frame: Long, val checksum: Long, val save: ByteArray)

/**
 * Keeps what [SaveAgreement] has to remember if the app dies. The save of [decidedFrame] counts, and
 * those of [preparedFrames] may, depending on the host. Each call has either happened completely or
 * not at all once it returns or the app is gone.
 */
interface AgreedSaves {
    val decidedFrame: Long?
    val preparedFrames: List<Long>

    fun prepare(moment: SaveMoment)
    fun decide(moment: SaveMoment)
    fun decidePrepared(frame: Long)
    fun forgetPrepared()
}

/**
 * Agrees with the other device which moment's saves count, so a trade ends up in both saves or in
 * neither. The guest first keeps its save, then the host decides by keeping its own, then the guest
 * hears about it. A guest that lost the host in between is the only device left in doubt.
 */
class SaveAgreement(
    private val isHost: Boolean,
    private val saves: AgreedSaves,
    private val send: (LockstepPacket.Save) -> Unit
) {
    private var latest: SaveMoment? = null
    private var toldFrame: Long? = null
    private var knownFrame: Long? = null

    val isSettled: Boolean
        get() = if (isHost) {
            latest == null && knownFrame == toldFrame
        } else {
            saves.preparedFrames.isEmpty()
        }

    /**
     * Whether the host's game saved again after the last save that counts. Once the match is over that
     * save counts for nobody. A guest can't know, and asks the host.
     */
    val hasUndecidedSave: Boolean get() = isHost && latest != null

    fun onMoment(moment: SaveMoment) {
        latest = moment
        if (isHost) return
        saves.prepare(moment)
        send(LockstepPacket.SavePrepared(moment.frame, moment.checksum))
    }

    fun onPacket(packet: LockstepPacket.Save) {
        when (packet) {
            is LockstepPacket.SavePrepared -> if (isHost) onPrepared(packet)
            is LockstepPacket.SaveDecided -> if (!isHost) onDecided(packet.frame)
            is LockstepPacket.SaveKnown -> if (isHost && packet.frame == toldFrame) knownFrame = packet.frame
        }
    }

    private fun onPrepared(packet: LockstepPacket.SavePrepared) {
        val moment = latest?.takeIf { it.frame == packet.frame && it.checksum == packet.checksum }
        if (moment != null) {
            saves.decide(moment)
            latest = null
            toldFrame = moment.frame
        }
        toldFrame?.takeIf { it == packet.frame }?.let { send(LockstepPacket.SaveDecided(it)) }
    }

    private fun onDecided(frame: Long) {
        if (frame in saves.preparedFrames) saves.decidePrepared(frame)
        if (saves.decidedFrame == frame) send(LockstepPacket.SaveKnown(frame))
    }

    fun resend() {
        if (isHost) {
            toldFrame?.takeIf { it != knownFrame }?.let { send(LockstepPacket.SaveDecided(it)) }
        } else {
            latest?.takeIf { it.frame in saves.preparedFrames }
                ?.let { send(LockstepPacket.SavePrepared(it.frame, it.checksum)) }
        }
    }

    companion object {
        /**
         * Ends a guest's doubt after the match, with the last frame the host decided or null when
         * it decided none.
         */
        fun settle(saves: AgreedSaves, hostDecided: Long?) {
            if (hostDecided != null && hostDecided in saves.preparedFrames) saves.decidePrepared(hostDecided)
            saves.forgetPrepared()
        }
    }
}
