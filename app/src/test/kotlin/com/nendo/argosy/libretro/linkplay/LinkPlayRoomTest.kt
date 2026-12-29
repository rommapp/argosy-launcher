package com.nendo.argosy.libretro.linkplay

import com.nendo.argosy.R
import com.nendo.argosy.data.social.NetplayParticipant
import com.nendo.argosy.data.social.NetplayPerson
import com.nendo.argosy.data.social.NetplayPlaceState
import com.nendo.argosy.data.social.NetplayRole
import com.nendo.argosy.libretro.playersIn
import com.nendo.argosy.libretro.ui.NetplayPlayers
import org.junit.Assert.assertEquals
import org.junit.Test

class LinkPlayRoomTest {

    private val ben = NetplayPerson("ben", "Ben", avatarColor = null)
    private val ana = NetplayPerson("ana", "Ana", avatarColor = null)
    private val partner = LinkPartner(ana, NetplayPlaceState.CONNECTED, game = "Silver", pingMs = 63)

    private fun NetplayPlayers.rows() = players.map { listOf(it.person.name, it.person.isHost, it.person.game, it.state, it.pingMs) }

    @Test
    fun `the corner display lists both players of a match with their games, also while one reconnects`() {
        fun shownWith(state: NetplayPlaceState) =
            linkPlayers(ben, "Gold", isHost = true, partner.copy(state = state)).inGame.map { listOf(it.name, it.isHost, it.game) }
        val both = listOf(listOf("Ben", true, "Gold"), listOf("Ana", false, "Silver"))
        assertEquals(both, shownWith(NetplayPlaceState.CONNECTED))
        assertEquals(both, shownWith(NetplayPlaceState.RECONNECTING))
        assertEquals(both.take(1), shownWith(NetplayPlaceState.CONNECTING))
        val atGuest = linkPlayers(ana, "Silver", isHost = false, LinkPartner(ben, NetplayPlaceState.CONNECTED, game = "Gold")).inGame
        assertEquals(listOf("Ben" to true, "Ana" to false), atGuest.map { it.name to it.isHost })
    }

    @Test
    fun `a host alone sees themselves and one open spot`() {
        val shown = linkPlayers(ben, "Gold", isHost = true, partner = null)
        assertEquals(listOf(listOf("Ben", true, "Gold", NetplayPlaceState.CONNECTED, null)), shown.rows())
        assertEquals(1, shown.openSpots)
    }

    @Test
    fun `both devices list the host first, each with its own game, and time only the other player`() {
        val atHost = linkPlayers(ben, "Gold", isHost = true, partner)
        assertEquals(
            listOf(
                listOf("Ben", true, "Gold", NetplayPlaceState.CONNECTED, null),
                listOf("Ana", false, "Silver", NetplayPlaceState.CONNECTED, 63)
            ),
            atHost.rows()
        )
        val atGuest = linkPlayers(ana, "Silver", isHost = false, LinkPartner(ben, NetplayPlaceState.RECONNECTING, game = "Gold", pingMs = 63))
        assertEquals(listOf("Ben", "Ana"), atGuest.players.map { it.person.name })
        assertEquals(listOf(NetplayPlaceState.RECONNECTING, NetplayPlaceState.CONNECTED), atGuest.players.map { it.state })
        assertEquals(listOf(0, 0), listOf(atHost.openSpots, atGuest.openSpots))
    }

    @Test
    fun `an ordinary room lists players and watchers, and times the other only when there is one`() {
        fun place(person: NetplayPerson, role: NetplayRole = NetplayRole.PLAYER) =
            NetplayParticipant(person, isHost = person == ben, role, NetplayPlaceState.CONNECTED)
        val alone = playersIn(listOf(place(ben)), selfId = "ben", pingMs = 40)
        assertEquals(1 to listOf(null), alone.openSpots to alone.players.map { it.pingMs })
        val two = playersIn(listOf(place(ben), place(ana)), selfId = "ben", pingMs = 40)
        assertEquals(0 to listOf(null, 40), two.openSpots to two.players.map { it.pingMs })
        val three = playersIn(
            listOf(place(ben), place(ana), place(NetplayPerson("cho", "Cho", null), NetplayRole.SPECTATOR)),
            selfId = "ana",
            pingMs = 40
        )
        assertEquals(listOf(false, false, true), three.players.map { it.isSpectating })
        assertEquals(listOf(null, null, null), three.players.map { it.pingMs })
    }

    @Test
    fun `the end says what is in the player's save, and when the last one counts for nobody`() {
        fun texts(note: LinkSaveNote, isLastSaveLost: Boolean) = saveTextsOf(LinkPlayState.Ended(LinkPlayEnd.LOST, "Ana", note, isLastSaveLost))
        val lost = R.string.link_play_saves_last_lost
        assertEquals(emptyList<Int>(), texts(LinkSaveNote.NONE, isLastSaveLost = false))
        assertEquals(listOf(R.string.link_play_saves_kept), texts(LinkSaveNote.KEPT, isLastSaveLost = false))
        assertEquals(listOf(lost, R.string.link_play_saves_before_last), texts(LinkSaveNote.KEPT, isLastSaveLost = true))
        assertEquals(listOf(lost, R.string.link_play_saves_unchanged), texts(LinkSaveNote.NONE, isLastSaveLost = true))
        assertEquals(listOf(lost, R.string.link_play_saves_in_history), texts(LinkSaveNote.IN_HISTORY, isLastSaveLost = true))
    }
}
