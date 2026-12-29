package com.nendo.argosy.hardware.vpad

/**
 * What has to change for every pad to play as the player its seat says: the pads without a seat
 * that must make way for another, and the player each pad with one moves to.
 */
data class SeatChanges(val leaving: List<SourcePad>, val moving: Map<SourcePad, Int>)

object PadSeating {
    fun changes(pads: List<SourcePad>, seatOf: (controllerId: String) -> Int?): SeatChanges {
        val players = pads.mapNotNull { pad -> seatOf(pad.controllerId)?.let { pad to it + 1 } }.toMap()
        return SeatChanges(
            leaving = pads.filter { it.player > 0 && it !in players && it.player in players.values },
            moving = players.filter { (pad, player) -> pad.player != player }
        )
    }

    /**
     * An id for a pad of [vendor] and [product] that no pad in [taken] uses, with [descriptor] unless
     * it is one of those. Two pads alike without a serial number are told apart by the next nonce,
     * as Android does.
     */
    fun freeId(vendor: Int, product: Int, uniq: String, descriptor: String, taken: Collection<String>): String =
        (sequenceOf(descriptor) + generateSequence(1) { it + 1 }.map { InputDescriptor.of(vendor, product, uniq, nonce = it) })
            .map { "$vendor:$product:$it" }
            .first { it !in taken }
}
