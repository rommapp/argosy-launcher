package com.nendo.argosy.libretro.slot

import com.nendo.argosy.data.social.ArgosSocialService
import com.nendo.argosy.data.social.ArgosSocialService.ConnectionState
import com.nendo.argosy.data.social.ArgosSocialService.SessionMessage
import com.nendo.argosy.data.social.Friend
import com.nendo.argosy.data.social.NetplayOpenPayload
import com.nendo.argosy.data.social.PresenceStatus
import com.nendo.argosy.data.social.SocialRepository
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
class SlotSocialRelayTest {

    private val connection = MutableStateFlow<ConnectionState>(ConnectionState.Connected)
    private val messages = MutableSharedFlow<SessionMessage>(extraBufferCapacity = 8)
    private val friends = MutableStateFlow<List<Friend>>(emptyList())
    private val sent = mutableListOf<String>()
    private var sends = true
    private var statusText: String? = null
    private val hostsVisibleRoom = MutableStateFlow(false)
    private val social = mockk<ArgosSocialService> {
        every { connectionState } returns connection
        every { sessionMessages } returns messages
        every { netplayStatusText } answers { statusText }
        every { hostsVisibleRoom } returns this@SlotSocialRelayTest.hostsVisibleRoom
        every { sendText(any()) } answers { sends.also { if (it) sent += firstArg<String>() } }
        every { sendNetplayClose(any()) } returns true
    }
    private val repository = mockk<SocialRepository> { every { friends } returns this@SlotSocialRelayTest.friends }
    private val slots = RecordedSlots()
    private val scope = TestScope(UnconfinedTestDispatcher())
    private val relay = SlotSocialRelay(social, repository)

    private class RecordedSlots : SlotSocialRelay.Slots {
        val connections = mutableListOf<Pair<Int, Boolean>>()
        val received = mutableListOf<Pair<Int, String>>()
        val friendLists = mutableListOf<Pair<Int, String>>()
        var running = setOf(1, 2)
        override fun live() = running
        override fun onConnection(slotIndex: Int, connected: Boolean) { connections += slotIndex to connected }
        override fun onMessage(slotIndex: Int, text: String) { received += slotIndex to text }
        override fun onFriends(slotIndex: Int, friends: String) { friendLists += slotIndex to friends }
    }

    private val open = """{"type":"netplay_open","payload":{}}"""

    @Before
    fun setup() = relay.start(scope.backgroundScope, slots)

    @After
    fun tearDown() {
        scope.testScheduler.runCurrent()
    }

    private fun arrive(type: String, payload: String = "{}") {
        messages.tryEmit(SessionMessage(type, JSONObject(payload), """{"type":"$type","payload":$payload}"""))
    }

    private fun ready(id: String) = arrive("netplay_ready", """{"session_id":"$id"}""")

    @Test
    fun `a game's netplay goes out and its answers come back to that game alone`() {
        relay.onSend(2, open)
        ready("s1")

        assertEquals(listOf(open), sent)
        assertEquals(listOf(2), slots.received.map { it.first })
    }

    @Test
    fun `answers reach no game when none asked`() {
        ready("s1")

        assertTrue(slots.received.isEmpty())
    }

    @Test
    fun `games learn when the connection comes and goes`() {
        connection.value = ConnectionState.Reconnecting
        connection.value = ConnectionState.Connected

        assertEquals(listOf(1 to true, 2 to true, 1 to false, 2 to false, 1 to true, 2 to true), slots.connections)
    }

    @Test
    fun `a message that could not go out tells the game it is offline`() {
        sends = false
        slots.connections.clear()

        relay.onSend(1, open)

        assertEquals(listOf(1 to false), slots.connections)
    }

    @Test
    fun `games send netplay and feed posts and nothing else`() {
        relay.onSend(1, """{"type":"create_feed_event","payload":{}}""")
        relay.onSend(1, """{"type":"friend_request","payload":{}}""")
        relay.onSend(1, "not json")

        assertEquals(listOf("""{"type":"create_feed_event","payload":{}}"""), sent)
    }

    @Test
    fun `a game that dies while hosting has its session closed`() {
        relay.onSend(1, open)
        ready("s1")

        relay.onSlotGone(2)
        verify(exactly = 0) { social.sendNetplayClose(any()) }
        relay.onSlotGone(1)
        verify(exactly = 1) { social.sendNetplayClose("s1") }
    }

    @Test
    fun `a session that opens after its game died is closed`() {
        relay.onSend(1, open)
        relay.onSlotGone(1)
        ready("s1")

        verify(exactly = 1) { social.sendNetplayClose("s1") }
    }

    @Test
    fun `a session the game closed is not closed again`() {
        relay.onSend(1, open)
        ready("s1")
        relay.onSend(1, """{"type":"netplay_close","payload":{"session_id":"s1"}}""")
        relay.onSlotGone(1)

        verify(exactly = 0) { social.sendNetplayClose(any()) }
    }

    @Test
    fun `every game learns what the server supports, also one that starts later`() {
        arrive("netplay_status", """{"protocol_version":2,"room":null}""")
        assertEquals(listOf(1, 2), slots.received.map { it.first })

        slots.received.clear()
        relay.onRegistered(3)
        assertTrue(slots.received.isEmpty())

        statusText = "the status from before the relay started"
        relay.onRegistered(3)
        assertEquals(listOf(3 to statusText), slots.received)
    }

    @Test
    fun `a room survives a drop, and is closed if its game died`() {
        relay.onSend(1, open)
        assertFalse(hostsVisibleRoom.value)
        arrive("netplay_room_state", """{"session_id":"r1"}""")
        connection.value = ConnectionState.Reconnecting
        connection.value = ConnectionState.Connected
        arrive("netplay_status", """{"protocol_version":2,"room":{"session_id":"r1"}}""")
        assertTrue(hostsVisibleRoom.value)
        relay.onSlotGone(1)
        assertFalse(hostsVisibleRoom.value)

        verify(exactly = 1) { social.sendNetplayClose("r1") }
    }

    @Test
    fun `an old session shows friends the game, a hidden room doesn't`() {
        relay.onSend(1, open)
        ready("s1")
        assertTrue(hostsVisibleRoom.value)

        relay.onSend(1, open)
        arrive("netplay_room_state", """{"session_id":"r1","hidden":true}""")
        assertFalse(hostsVisibleRoom.value)
    }

    @Test
    fun `a room from before the app restarted is closed unless a game is there`() {
        arrive("netplay_status", """{"protocol_version":2,"room":{"session_id":"r1"}}""")
        scope.testScheduler.advanceTimeBy(11_000)
        verify(exactly = 0) { social.sendNetplayClose(any()) }

        slots.running = emptySet()
        arrive("netplay_status", """{"protocol_version":2,"room":{"session_id":"r1"}}""")
        scope.testScheduler.advanceTimeBy(11_000)
        verify(exactly = 1) { social.sendNetplayClose("r1") }
    }

    @Test
    fun `a room whose game died or closed it during a drop is handed to the connection to close`() {
        relay.onSend(1, open)
        arrive("netplay_room_state", """{"session_id":"r1"}""")
        connection.value = ConnectionState.Reconnecting
        relay.onSlotGone(1)
        verify(exactly = 1) { social.sendNetplayClose("r1") }

        connection.value = ConnectionState.Connected
        relay.onSend(2, open)
        arrive("netplay_room_state", """{"session_id":"r2"}""")
        connection.value = ConnectionState.Reconnecting
        sends = false
        relay.onSend(2, """{"type":"netplay_close","payload":{"session_id":"r2"}}""")
        verify(exactly = 1) { social.sendNetplayClose("r2") }
    }

    @Test
    fun `friends go only to a game that asked, and again when they change`() {
        val ana = Friend(
            id = "a", username = "ana", displayName = "Ana", avatarColor = "#fff", status = "accepted",
            presence = PresenceStatus.ONLINE, quayPassAvatar = "picture"
        )
        friends.value = listOf(ana)
        assertTrue(slots.friendLists.isEmpty())

        relay.onFriendsWanted(1)
        friends.value = listOf(ana.copy(presence = PresenceStatus.OFFLINE))

        assertEquals(listOf(1, 1), slots.friendLists.map { it.first })
        val (first, second) = slots.friendLists.map { FriendsWire.fromJson(it.second).single() }
        assertEquals(ana.copy(quayPassAvatar = null), first)
        assertEquals(PresenceStatus.OFFLINE, second.presence)
        assertNull(second.quayPassAvatar)
    }

    @Test
    fun `a game's own service sends through the relay only while it is connected`() {
        val service = ArgosSocialService(mockk(relaxed = true), mockk(relaxed = true))
        val carried = mutableListOf<String>()
        val client = SlotSocialClient(service, mockk(relaxed = true)) { carried += it }
        val payload = NetplayOpenPayload(gameIgdbId = null, gameTitle = "Game", coreId = "snes9x", romHashPrefix = "r", coreHash = "c")

        assertFalse(service.sendNetplayOpen(payload))
        client.onConnection(true)
        assertTrue(service.sendNetplayOpen(payload))
        assertEquals("netplay_open", JSONObject(carried.single()).getString("type"))

        client.onConnection(false)
        assertFalse(service.sendNetplayOpen(payload))
    }
}
