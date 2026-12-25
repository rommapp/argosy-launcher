package com.nendo.argosy.data.netplay

import com.nendo.argosy.data.social.NetplayRole
import com.nendo.argosy.data.social.NetplayRoomState

internal class NetplayRoomSeating(private val ports: Int) {
    private val holders = sortedMapOf<Int, String>()
    private val trades = HashMap<String, String>()

    fun onTradeAsked(giver: String, taker: String) {
        trades[taker] = giver
    }

    fun seatsFor(room: NetplayRoomState, reachable: Set<String>): Map<Int, String> {
        val players = room.participants.filter { it.role == NetplayRole.PLAYER }.map { it.person.userId }
        val arriving = players.filter { it !in reachable }
        val awaited = arriving.mapNotNull(trades::get)
        val newcomers = players.filter { it in reachable && it !in holders.values }
        for (taker in newcomers) {
            val giver = trades.remove(taker)
            val inherited = holders.entries.firstOrNull { it.value == giver && giver !in players }?.key
            val port = inherited ?: freePort(players + awaited) ?: continue
            holders[port] = taker
        }
        holders.values.removeAll { it !in reachable || it !in players && it !in awaited }
        return holders.toMap()
    }

    private fun freePort(staying: List<String>): Int? = (0 until ports).firstOrNull { holders[it] == null || holders[it] !in staying }
}
