package com.nendo.argosy.data.social

import android.app.Application
import com.nendo.argosy.data.quaypass.ClientFingerprint
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.flow.first
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ArgosSocialServiceParserTest {

    private fun newService(signingKey: String = ""): ArgosSocialService {
        val application = mockk<Application>(relaxed = true)
        val fingerprint = mockk<ClientFingerprint> { every { apkSigningCertHash } returns signingKey }
        return ArgosSocialService(application, fingerprint)
    }

    @Test
    fun theFirstMessageSaysWhichKeySignedTheApp() {
        val auth = newService(signingKey = "abc123").authMessage("token")

        assertEquals("abc123", auth.getString("apk_signing_cert_hash"))
        assertFalse(newService().authMessage("token").has("apk_signing_cert_hash"))
    }

    private val refusal = """{"type":"error","error":"authentication_failed"}"""

    @Test
    fun aRoomClosedWhileOfflineIsClosedOnceTheServerListsItAgain() {
        val service = newService()
        val sent = mutableListOf<String>()
        service.carryThrough { sent += it }
        fun status(room: String) = """{"type":"netplay_status","payload":{"protocol_version":2,"room":$room}}"""

        service.onCarrierConnected(false)
        assertFalse(service.sendNetplayClose("r1"))
        service.onCarrierConnected(true)
        service.onCarried(status("""{"session_id":"r1"}"""))
        service.onCarried(status("""{"session_id":"r1"}"""))
        assertEquals(1, sent.count { "netplay_close" in it && "r1" in it })

        service.onCarrierConnected(false)
        service.sendNetplayClose("r2")
        service.onCarrierConnected(true)
        service.onCarried(status("""{"session_id":"r3"}"""))
        service.onCarried(status("""{"session_id":"r2"}"""))
        assertEquals(1, sent.count { "netplay_close" in it })
    }

    @Test
    fun oneAuthRefusalKeepsTheSession() = runBlocking {
        val service = newService()
        var revoked = 0
        service.onSessionRevoked = { revoked++ }

        service.handleMessageForTest(refusal)

        assertEquals(0, revoked)
    }

    @Test
    fun repeatedAuthRefusalsEndTheSession() = runBlocking {
        val service = newService()
        var revoked = 0
        service.onSessionRevoked = { revoked++ }

        repeat(ArgosSocialService.AUTH_REFUSALS_BEFORE_LOGOUT) { service.handleMessageForTest(refusal) }

        assertEquals(1, revoked)
    }

    @Test
    fun anAcceptedAuthResetsTheRefusalCount() = runBlocking {
        val service = newService()
        var revoked = 0
        service.onSessionRevoked = { revoked++ }

        repeat(ArgosSocialService.AUTH_REFUSALS_BEFORE_LOGOUT - 1) { service.handleMessageForTest(refusal) }
        service.handleMessageForTest("""{"type":"auth_success"}""")
        repeat(ArgosSocialService.AUTH_REFUSALS_BEFORE_LOGOUT - 1) { service.handleMessageForTest(refusal) }

        assertEquals(0, revoked)
    }

    @Test
    fun aFailedSessionLookupNeverEndsTheSession() = runBlocking {
        val service = newService()
        var revoked = 0
        service.onSessionRevoked = { revoked++ }

        repeat(10) { service.handleMessageForTest("""{"type":"error","error":"session_lookup_failed"}""") }

        assertEquals(0, revoked)
    }

    @Test
    fun anAcceptedRequestCarriesOnlyTheUserId() = runBlocking {
        val service = newService()

        service.handleMessageForTest("""{"type":"friend_accepted","payload":{"user_id":"user-1"}}""")

        assertEquals(
            ArgosSocialService.IncomingMessage.FriendAccepted("user-1"),
            withTimeout(2000) { service.incomingMessages.first() }
        )
    }

    private fun received(envelope: String): ArgosSocialService.IncomingMessage = runBlocking {
        val service = newService()
        service.handleMessageForTest(envelope)
        withTimeout(2000) { service.incomingMessages.first() }
    }

    @Test
    fun aNewAvatarCarriesTheDrawingAndItsPicture() {
        val own = received("""{"type":"quaypass_avatar_updated","payload":{"user_id":"me","avatar":"AQA","raster":"png"}}""")
        val friend = received("""{"type":"quaypass_avatar_updated","payload":{"user_id":"mira","raster":"png"}}""")

        assertEquals(ArgosSocialService.IncomingMessage.QuayPassAvatarUpdated("me", "AQA", "png"), own)
        assertEquals(ArgosSocialService.IncomingMessage.QuayPassAvatarUpdated("mira", null, "png"), friend)
        assertEquals(false, (friend as ArgosSocialService.IncomingMessage.QuayPassAvatarUpdated).isRemoval)
    }

    @Test
    fun anEmptyPictureMeansTheAvatarWasRemoved() {
        val message = received("""{"type":"quaypass_avatar_updated","payload":{"user_id":"me","raster":""}}""")

        assertEquals(ArgosSocialService.IncomingMessage.QuayPassAvatarUpdated("me", null, null), message)
        assertTrue((message as ArgosSocialService.IncomingMessage.QuayPassAvatarUpdated).isRemoval)

        val dated = received(
            """{"type":"quaypass_avatar_updated","payload":{"user_id":"me","raster":"","removed_at":"2026-12-25T12:00:00Z"}}"""
        )
        assertTrue((dated as ArgosSocialService.IncomingMessage.QuayPassAvatarUpdated).wasRemovedOnServer)
    }

    @Test
    fun aGreetingChangedOnAnotherDeviceArrives() {
        val message = received("""{"type":"quaypass_message_updated","payload":{"user_id":"me","message":"Hi there"}}""")

        assertEquals(ArgosSocialService.IncomingMessage.QuayPassMessageUpdated("Hi there"), message)
    }

    @Test
    fun parsesNetplayInviteWithIgdbId() = runBlocking {
        val service = newService()
        val envelope = """
            {
              "type": "netplay_invite",
              "payload": {
                "session_id": "sess-42",
                "host_user_id": "user-1",
                "host_username": "alice",
                "game_title": "Super Mario",
                "game_igdb_id": 1234,
                "core_id": "fceumm",
                "rom_hash_prefix": "abc123",
                "core_hash": "def456",
                "protocol_version": 1
              }
            }
        """.trimIndent()

        service.handleMessageForTest(envelope)
        val message = withTimeout(2000) { service.incomingMessages.first() }
        assertTrue(
            "expected NetplayInvite but got ${message::class.simpleName}",
            message is ArgosSocialService.IncomingMessage.NetplayInvite
        )
        val payload = (message as ArgosSocialService.IncomingMessage.NetplayInvite).payload
        assertEquals("sess-42", payload.sessionId)
        assertEquals("user-1", payload.hostUserId)
        assertEquals("alice", payload.hostUsername)
        assertEquals("Super Mario", payload.gameTitle)
        assertEquals(1234, payload.gameIgdbId)
        assertEquals("fceumm", payload.coreId)
        assertEquals("abc123", payload.romHashPrefix)
        assertEquals("def456", payload.coreHash)
        assertEquals(1, payload.protocolVersion)
    }

    @Test
    fun parsesNetplayInviteWithoutIgdbId() = runBlocking {
        val service = newService()
        val envelope = """
            {
              "type": "netplay_invite",
              "payload": {
                "session_id": "sess-1",
                "host_user_id": "user-x",
                "host_username": "bob",
                "game_title": "Unknown ROM",
                "core_id": "snes9x",
                "rom_hash_prefix": "aa",
                "core_hash": "bb",
                "protocol_version": 1
              }
            }
        """.trimIndent()

        service.handleMessageForTest(envelope)
        val message = withTimeout(2000) { service.incomingMessages.first() }
        val payload = (message as ArgosSocialService.IncomingMessage.NetplayInvite).payload
        assertNull(payload.gameIgdbId)
        assertEquals("bob", payload.hostUsername)
    }

    @Test
    fun readsAReviewAuthorsName() = runBlocking {
        val page = reviewsPageFrom(
            """
            "users": {
              "user-1": {
                "id": "user-1",
                "username": "alice",
                "display_name": "Alice",
                "avatar_color": "#6366f1"
              }
            }
            """.trimIndent()
        )

        assertEquals("Alice", page.users["user-1"]?.displayName)
    }

    @Test
    fun `falls back to the username when a review author has no display name`() = runBlocking {
        val page = reviewsPageFrom(
            """
            "users": {
              "user-1": {
                "id": "user-1",
                "username": "alice",
                "display_name": "",
                "avatar_color": "#6366f1"
              }
            }
            """.trimIndent()
        )

        assertEquals("alice", page.users["user-1"]?.displayName)
    }

    @Test
    fun keepsTheMapKeyAsTheAuthorIdWhenTheEntryOmitsOne() = runBlocking {
        val page = reviewsPageFrom(
            """
            "users": {
              "user-1": {
                "username": "alice",
                "display_name": "Alice",
                "avatar_color": "#6366f1"
              }
            }
            """.trimIndent()
        )

        assertEquals("user-1", page.users["user-1"]?.id)
    }

    private suspend fun reviewsPageFrom(usersBlock: String): GameReviewsPage {
        val service = newService()
        val envelope = """
            {
              "type": "game_reviews_data",
              "payload": {
                "igdb_id": 1234,
                "friends": [],
                "public": [
                  {
                    "user_id": "user-1",
                    "igdb_id": 1234,
                    "recommended": true,
                    "body": "good",
                    "visibility": "public",
                    "play_minutes": 60,
                    "created_at": "2026-01-01T00:00:00Z",
                    "updated_at": "2026-01-01T00:00:00Z",
                    "is_friend": false,
                    "helpful_count": 0,
                    "unhelpful_count": 0
                  }
                ],
                "has_more": false,
                $usersBlock
              }
            }
        """.trimIndent()

        service.handleMessageForTest(envelope)
        val message = withTimeout(2000) { service.incomingMessages.first() }
        return (message as ArgosSocialService.IncomingMessage.GameReviewsData).page
    }
}
