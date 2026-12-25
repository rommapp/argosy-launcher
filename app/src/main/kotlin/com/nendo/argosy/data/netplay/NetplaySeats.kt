package com.nendo.argosy.data.netplay

enum class NetplaySeat { PLAYING, SPECTATING }

internal const val MAX_NETPLAY_SEATS = 2
internal const val MAX_ROOM_SEATS = 4

private val PLAYER_NUMBER = Regex("""\d+""")

/**
 * How many people can play a game at once over netplay, from the library's player count, such as
 * "1" or "1-4", and never more than [most]. A game with no player count gets [MAX_NETPLAY_SEATS].
 */
fun netplaySeats(players: String?, most: Int = MAX_NETPLAY_SEATS): Int =
    PLAYER_NUMBER.findAll(players.orEmpty())
        .mapNotNull { it.value.toIntOrNull() }
        .maxOrNull()
        ?.coerceIn(1, most)
        ?: MAX_NETPLAY_SEATS
