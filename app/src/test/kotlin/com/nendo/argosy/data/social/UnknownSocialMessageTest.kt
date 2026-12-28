package com.nendo.argosy.data.social

import android.app.Application
import com.nendo.argosy.data.quaypass.ClientFingerprint
import com.nendo.argosy.data.social.ArgosSocialService.IncomingMessage
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.CopyOnWriteArrayList

class UnknownSocialMessageTest {

    private val scope = CoroutineScope(Dispatchers.Unconfined)
    private val service = ArgosSocialService(
        mockk<Application>(relaxed = true),
        mockk<ClientFingerprint> { every { apkSigningCertHash } returns "" }
    )
    private val received = CopyOnWriteArrayList<IncomingMessage>()
    private val sent = CopyOnWriteArrayList<String>()
    private var isRevoked = false

    private val knownMessage = """{"type":"friend_removed","payload":{"user_id":"u1"}}"""

    private fun connect() {
        service.onSessionRevoked = { isRevoked = true }
        service.carryThrough { sent += it }
        service.onCarrierConnected(true)
        scope.launch(start = CoroutineStart.UNDISPATCHED) { service.incomingMessages.collect { received += it } }
    }

    @After
    fun tearDown() = scope.cancel()

    private suspend fun awaitKnown(expected: IncomingMessage) = withTimeout(5_000) {
        while (expected !in received) delay(5)
    }

    private fun assertUntouched() {
        assertTrue(received.none { it is IncomingMessage.Error || it is IncomingMessage.SessionRevoked })
        assertTrue(service.isConnected())
        assertTrue(sent.isEmpty())
        assertTrue(!isRevoked)
        assertNull(service.netplayStatus.value)
    }

    @Test
    fun `an unknown type is ignored whatever comes with it`() = runBlocking {
        connect()

        listOf(
            """{"type":"confetti","payload":{"color":"red","amount":3}}""",
            """{"type":"confetti"}""",
            """{"type":"confetti","payload":null}""",
            """{"type":"confetti","payload":[1,2]}""",
            """{"type":"confetti","payload":"text"}""",
            """{"type":"","payload":{"milestones":[]}}"""
        ).forEach(service::handleMessageForTest)
        service.handleMessageForTest(knownMessage)
        awaitKnown(IncomingMessage.FriendRemoved("u1"))

        val others = received - IncomingMessage.FriendRemoved("u1")
        assertTrue(others.all { it is IncomingMessage.Raw })
        assertUntouched()
    }

    @Test
    fun `text that is no message at all is ignored too`() = runBlocking {
        connect()

        listOf("", "{", "[]", "42", """{"payload":{}}""", """{"type":null}""").forEach(service::handleMessageForTest)
        service.handleMessageForTest(knownMessage)
        awaitKnown(IncomingMessage.FriendRemoved("u1"))

        assertUntouched()
    }

    @Test
    fun `a known type with more in it than the app knows is read as usual`() = runBlocking {
        connect()

        service.handleMessageForTest("""{"type":"friend_removed","trace":"a","payload":{"user_id":"u1","reason":{"code":9},"at":[1]}}""")
        awaitKnown(IncomingMessage.FriendRemoved("u1"))

        assertEquals(1, received.size)
        assertUntouched()
    }

    @Test
    fun `a milestone message without a payload is dropped`() = runBlocking {
        connect()

        listOf("""{"type":"milestones"}""", """{"type":"milestones_reached","payload":"none"}""").forEach(service::handleMessageForTest)
        service.handleMessageForTest(knownMessage)
        awaitKnown(IncomingMessage.FriendRemoved("u1"))

        assertEquals(1, received.size)
        assertUntouched()
    }
}
