package com.nendo.argosy.libretro

import com.nendo.argosy.R
import com.nendo.argosy.core.notification.NotificationText
import com.nendo.argosy.data.netplay.NetplaySeat
import com.nendo.argosy.data.social.NetplayParticipant
import com.nendo.argosy.data.social.NetplayPlaceState
import com.nendo.argosy.data.social.NetplayRole
import com.nendo.argosy.libretro.ui.NetplayHudPerson
import com.nendo.argosy.libretro.ui.NetplayMenuRole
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
        fun List<NetplayParticipant>.shown() = map {
            NetplayHudPerson(it.person.userId, it.person.name, it.person.avatarColor, it.isHost, it.person.avatarUrl)
        }
        return NetplayHudPeople(players.shown(), spectators.shown())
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
