package com.nendo.argosy.data.netplay

import java.net.InetSocketAddress
import java.security.SecureRandom

/**
 * Addresses a partner's packets came from without the partner naming them. One is theirs once it
 * returns a number that was sent only to it. Takes packets that were already decrypted, and gives
 * back at most one packet of the same size for each.
 */
class UnannouncedAddresses {
    private class Question {
        val numbers = mutableSetOf<Long>()
        var isAskedNext = true
    }

    private val random = SecureRandom()
    private val questions = HashMap<InetSocketAddress, Question>()

    fun replyTo(source: InetSocketAddress, packet: NetplayPacket): NetplayPacket? {
        if (packet !is NetplayPacket.Ping) return null
        val question = questions.getOrPut(source, ::Question)
        val asksNow = question.isAskedNext
        question.isAskedNext = !asksNow
        if (!asksNow) return NetplayPacket.Pong(packet.timestampNanos)
        return NetplayPacket.Ping(random.nextLong().also { question.numbers += it })
    }

    fun isProvenBy(source: InetSocketAddress, packet: NetplayPacket): Boolean =
        packet is NetplayPacket.Pong && questions[source]?.numbers?.contains(packet.timestampNanos) == true
}
