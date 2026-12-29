package com.nendo.argosy.libretro

import com.nendo.argosy.R
import com.nendo.argosy.core.notification.NotificationText
import com.nendo.argosy.data.netplay.NetplaySeat
import com.nendo.argosy.data.social.NetplayParticipant
import com.nendo.argosy.data.social.NetplayPerson
import com.nendo.argosy.data.social.NetplayPlaceState
import com.nendo.argosy.data.social.NetplayRole
import com.nendo.argosy.libretro.ui.NetplayHudPerson
import com.nendo.argosy.libretro.ui.NetplayMenuRole
import com.nendo.argosy.libretro.ui.NetplayPlayer
import com.nendo.argosy.libretro.ui.NetplayPlayers
import com.nendo.argosy.ui.notification.InGameNotice
import com.nendo.argosy.ui.notification.NotificationSeverity

internal fun netplaySeatNotice(
    previous: NetplaySeat?,
    current: NetplaySeat?,
    peerName: () -> NotificationText
): InGameNotice? = when {
    current == NetplaySeat.SPECTATING && previous == null -> InGameNotice(
        severity = NotificationSeverity.INFO,
        title = NotificationText.Res(R.string.ingame_netplay_notice_spectating_title),
        body = peerName()
    )
    current == NetplaySeat.SPECTATING && previous == NetplaySeat.PLAYING -> InGameNotice(
        severity = NotificationSeverity.INFO,
        title = NotificationText.Res(R.string.ingame_netplay_notice_controller_passed_title),
        body = peerName()
    )
    current == NetplaySeat.PLAYING && previous == NetplaySeat.SPECTATING -> InGameNotice(
        severity = NotificationSeverity.SUCCESS,
        title = NotificationText.Res(R.string.ingame_netplay_notice_controller_received_title)
    )
    else -> null
}

internal class NetplayHudPeople(val players: List<NetplayHudPerson>, val spectators: List<NetplayHudPerson>)

internal fun LibretroNetplayCoordinator.hudPeople(): NetplayHudPeople {
    room?.let { current ->
        val (players, spectators) = current.participants
            .filter { it.state != NetplayPlaceState.CONNECTING }
            .partition { it.role == NetplayRole.PLAYER }
        return NetplayHudPeople(players.map { it.toHudPerson() }, spectators.map { it.toHudPerson() })
    }
    val isHost = role == NetplayMenuRole.Host
    val local = NetplayHudPerson(hudHostUserId, hudHostUsername, hudHostAvatarColor, isHost)
    val peer = NetplayHudPerson(hudGuestUserId, peerDisplayName, hudGuestAvatarColor, !isHost)
    return when {
        !peerConnected -> NetplayHudPeople(listOf(if (isHost) local else peer), emptyList())
        seat == NetplaySeat.PLAYING -> NetplayHudPeople(listOf(local), listOf(peer))
        seat == NetplaySeat.SPECTATING -> NetplayHudPeople(listOf(peer), listOf(local))
        else -> NetplayHudPeople(if (isHost) listOf(local, peer) else listOf(peer, local), emptyList())
    }
}

private fun NetplayParticipant.toHudPerson() = person.toHudPerson(isHost)

internal fun NetplayPerson.toHudPerson(isHost: Boolean, game: String? = null) =
    NetplayHudPerson(userId, name, avatarColor, isHost, avatarUrl, game)

internal fun LibretroNetplayCoordinator.menuPlayers(): NetplayPlayers {
    if (!inSession) return NetplayPlayers()
    room?.let { return playersIn(it.participants, hudHostUserId, lastRttMs) }
    val people = hudPeople()
    val self = NetplayHudPerson(hudHostUserId, hudHostUsername, hudHostAvatarColor, isHost = role == NetplayMenuRole.Host)
    if (!peerConnected) {
        val host = people.players.filterNot { it == self }.map { NetplayPlayer(it, NetplayPlaceState.CONNECTING) }
        return NetplayPlayers(host + NetplayPlayer(self), openSpots = if (self.isHost) 1 else 0)
    }
    fun rowOf(person: NetplayHudPerson, isSpectating: Boolean) =
        NetplayPlayer(person, isSpectating = isSpectating, pingMs = lastRttMs.takeIf { person != self })
    return NetplayPlayers(people.players.map { rowOf(it, isSpectating = false) } + people.spectators.map { rowOf(it, isSpectating = true) })
}

internal fun playersIn(participants: List<NetplayParticipant>, selfId: String?, pingMs: Int?): NetplayPlayers {
    val onlyOther = participants.singleOrNull { it.person.userId != selfId }
    return NetplayPlayers(
        players = participants.map {
            NetplayPlayer(
                person = it.toHudPerson(),
                state = it.state,
                isSpectating = it.role != NetplayRole.PLAYER,
                pingMs = pingMs.takeIf { _ -> it === onlyOther }
            )
        },
        openSpots = if (participants.size == 1) 1 else 0
    )
}
