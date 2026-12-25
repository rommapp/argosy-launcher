package com.nendo.argosy.data.netplay

enum class NetplaySeat { PLAYING, SPECTATING }

internal const val MAX_NETPLAY_SEATS = 2

private val PLAYER_NUMBER = Regex("""\d+""")

/**
 * How many people can play a game at once over netplay, from the library's player count, such as
 * "1" or "1-4". A game with no player count gets [MAX_NETPLAY_SEATS].
 */
fun netplaySeats(players: String?): Int =
    PLAYER_NUMBER.findAll(players.orEmpty())
        .mapNotNull { it.value.toIntOrNull() }
        .maxOrNull()
        ?.coerceIn(1, MAX_NETPLAY_SEATS)
        ?: MAX_NETPLAY_SEATS
