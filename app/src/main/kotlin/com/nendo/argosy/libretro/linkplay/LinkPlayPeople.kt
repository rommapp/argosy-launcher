package com.nendo.argosy.libretro.linkplay

import com.nendo.argosy.data.social.NetplayAccess
import com.nendo.argosy.data.social.NetplayPerson
import com.nendo.argosy.data.social.NetplayPlaceState
import com.nendo.argosy.data.social.NetplaySessionMode
import com.nendo.argosy.libretro.toHudPerson
import com.nendo.argosy.libretro.ui.NetplayPlayer
import com.nendo.argosy.libretro.ui.NetplayPlayers

/**
 * The other player of a link room. [game] is known once both apps have introduced their games.
 */
data class LinkPartner(
    val person: NetplayPerson,
    val state: NetplayPlaceState = NetplayPlaceState.CONNECTING,
    val game: String? = null,
    val pingMs: Int? = null,
    val averagePingMs: Int? = null
)

internal fun linkPlayers(own: NetplayPerson, ownGame: String, isHost: Boolean, partner: LinkPartner?): NetplayPlayers {
    val self = NetplayPlayer(own.toHudPerson(isHost, ownGame))
    val other = partner?.let { NetplayPlayer(it.person.toHudPerson(!isHost, it.game), it.state, pingMs = it.pingMs) }
    return NetplayPlayers(
        players = if (isHost) listOfNotNull(self, other) else listOfNotNull(other, self),
        openSpots = if (isHost && other == null) 1 else 0
    )
}

internal fun NetplayAccess.shownMode(): NetplaySessionMode = when (this) {
    NetplayAccess.OPEN -> NetplaySessionMode.OPEN
    NetplayAccess.PRIVATE -> NetplaySessionMode.PRIVATE
    NetplayAccess.INVITE_ONLY -> NetplaySessionMode.INVITE_ONLY
}
