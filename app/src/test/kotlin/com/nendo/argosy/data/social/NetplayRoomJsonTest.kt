package com.nendo.argosy.data.social

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NetplayRoomJsonTest {

    @Test
    fun `the host's room state from the contract is read in full`() {
        val room = NetplayRoomJson.state(JSONObject(STATE))

        assertEquals("room-1", room.sessionId)
        assertEquals(7L, room.revision)
        assertEquals(NetplayAccess.PRIVATE, room.access)
        assertEquals(NetplayRoomSize(2, 4), room.size)
        assertEquals(3, room.game.peerVersion)
        assertTrue(room.canInvite)
        val tovi = room.participant("tovi-id")!!
        assertEquals(NetplayPerson("tovi-id", "Tovi", "#4F7CAC"), tovi.person)
        assertEquals(NetplayRole.PLAYER, tovi.role)
        assertEquals(NetplayPlaceState.CONNECTING, tovi.state)
        assertTrue(room.participant("mira-id")!!.isHost)
        assertEquals(listOf(NetplayRoomConnection("conn-1", "tovi-id", false, 1, "a2V5")), room.connections)
        val sana = room.joinRequests.single()
        assertEquals("sana", sana.person.name)
        assertEquals(NetplayRole.SPECTATOR, sana.joinAs)
        assertEquals(setOf("kai-id"), room.invited)
        assertNull(room.departed)
    }

    @Test
    fun `a connected connection has no key and a departure names its reason`() {
        val json = JSONObject(STATE)
        json.getJSONArray("connections").getJSONObject(0).apply {
            put("state", "connected")
            remove("key")
        }
        json.put("departed", JSONObject("""{"user_id": "kai-id", "reason": "guest_left"}"""))

        val room = NetplayRoomJson.state(json)

        assertTrue(room.connections.single().isConnected)
        assertNull(room.connections.single().key)
        assertEquals(NetplayDeparture("kai-id", "guest_left"), room.departed)
    }

    @Test
    fun `a room a friend can't join has no role, id or peer version`() {
        val summary = NetplayRoomJson.summary(
            JSONObject(
                """{"session_id": "", "protocol_version": 2, "game_igdb_id": 1070, "game_title": "Super Mario World",
                "core_id": "", "rom_hash_prefix": "", "core_hash": "", "peer_version": null, "access": "open",
                "players": 2, "max_players": 2, "spectators": 4, "max_spectators": 4, "join_as": null,
                "confirm_before_join": false}"""
            )
        )

        assertNull(summary.joinAs)
        assertNull(summary.game.peerVersion)
        assertEquals("", summary.sessionId)
        assertEquals(NetplayRoomSize(2, 4), summary.taken)
        assertFalse(summary.confirmBeforeJoin)
    }

    @Test
    fun `only rooms this app speaks the language of can be joined, and link rooms are told apart`() {
        fun session(peerVersion: Int, link: Boolean = false, joinAs: String = "\"player\"", rom: String = "b19e") = NetplayRoomJson.summary(
            JSONObject(
                """{"session_id": "room-1", "game_title": "Emerald", "core_id": "gpsp", "rom_hash_prefix": "$rom", "peer_version": $peerVersion,
                "link": $link, "access": "open", "players": 1, "max_players": 2, "spectators": 0, "max_spectators": 0, "join_as": $joinAs}"""
            )
        ).toSession()

        assertEquals(listOf(true, false), session(NETPLAY_PEER_VERSION).let { listOf(it.joinable, it.entry?.isLink) })
        assertEquals(listOf(true, true), session(LINK_PEER_VERSION, link = true).let { listOf(it.joinable, it.entry?.isLink) })
        assertFalse(session(LINK_PEER_VERSION, link = true, joinAs = "null").joinable)
        assertFalse(session(LINK_PEER_VERSION).joinable)
        assertFalse(session(NETPLAY_PEER_VERSION, link = true).joinable)
        assertFalse(session(3).joinable)
        assertFalse("a room that names no file", session(NETPLAY_PEER_VERSION, rom = "").joinable)
        assertNull(session(NETPLAY_PEER_VERSION).gameIgdbId)
    }

    @Test
    fun `link rooms are off until the server names them`() {
        assertFalse(NetplayRoomJson.status(JSONObject("""{"protocol_version": 2}""")).canLinkConsoles)
        assertTrue(NetplayRoomJson.status(JSONObject("""{"protocol_version": 2, "link_rooms": true}""")).canLinkConsoles)
    }

    @Test
    fun `the status after signing in can hold a room, an end or neither`() {
        val empty = NetplayRoomJson.status(
            JSONObject("""{"protocol_version": 2, "room": null, "join_request": null, "ended": null}""")
        )
        assertEquals(NetplayRoomStatus(2, null, null, null), empty)

        val back = NetplayRoomJson.status(
            JSONObject()
                .put("protocol_version", 2)
                .put("room", JSONObject(STATE))
                .put("ended", JSONObject("""{"session_id": "room-0", "revision": 4, "reason": "disconnected"}"""))
        )
        assertEquals("room-1", back.room?.sessionId)
        assertEquals(NetplayRoomEnd("room-0", 4, "disconnected"), back.ended)
    }

    @Test
    fun `an error names the request it refuses, and other errors are left alone`() {
        val refusal = NetplayRoomJson.refusal(
            JSONObject("""{"code": "not_friend", "message": "x", "request": "netplay_invite_send", "session_id": "room-1", "user_id": "kai-id"}""")
        )

        assertEquals(NetplayRoomRefusal("not_friend", "netplay_invite_send", "room-1", "kai-id"), refusal)
        assertNull(NetplayRoomJson.refusal(JSONObject("""{"code": "db_error", "message": "x"}""")))
        assertNull(NetplayRoomJson.refusal(JSONObject("""{"code": "x", "request": "send_friend_request"}""")))
    }

    private companion object {
        const val STATE = """{
            "session_id": "room-1", "revision": 7, "protocol_version": 2, "host_user_id": "mira-id",
            "game_igdb_id": 1070, "game_title": "Super Mario World", "core_id": "snes9x",
            "rom_hash_prefix": "b19ed489", "core_hash": "5f2c9a07", "peer_version": 3, "access": "private",
            "max_players": 2, "max_spectators": 4, "can_invite": true, "created_at": "2026-12-25T09:40:02Z",
            "participants": [
              {"user": {"id": "mira-id", "username": "mira", "display_name": "Mira", "avatar_color": "#C8553D"},
               "is_host": true, "role": "player", "state": "connected", "joined_at": "2026-12-25T09:40:02Z"},
              {"user": {"id": "tovi-id", "username": "tovi", "display_name": "Tovi", "avatar_color": "#4F7CAC"},
               "is_host": false, "role": "player", "state": "connecting", "joined_at": "2026-12-25T09:41:20Z"}],
            "connections": [
              {"connection_id": "conn-1", "user_id": "tovi-id", "state": "connecting", "attempt": 1, "key": "a2V5"}],
            "join_requests": [
              {"user": {"id": "sana-id", "username": "sana", "display_name": ""}, "join_as": "spectator",
               "invited_by": null, "created_at": "2026-12-25T09:41:31Z"}],
            "invited": ["kai-id"], "departed": null}"""
    }
}
