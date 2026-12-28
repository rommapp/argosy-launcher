package com.nendo.argosy.data.sync

import com.nendo.argosy.data.local.dao.PendingSocialSyncDao
import com.nendo.argosy.data.local.entity.PendingSocialSyncEntity
import com.nendo.argosy.data.local.entity.SocialSyncType
import com.nendo.argosy.data.preferences.SyncPreferencesRepository
import com.nendo.argosy.data.social.ArgosSocialService
import com.nendo.argosy.data.social.ArgosSocialService.PlaySessionPayload
import com.nendo.argosy.data.social.AndroidEntryFacts
import com.nendo.argosy.data.social.GameIds
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.slot
import io.mockk.verify
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.ZoneId

class SocialSyncCoordinatorIdsTest {

    private val results = MutableSharedFlow<List<ArgosSocialService.SessionSyncResult>>(extraBufferCapacity = 1)
    private val sent = slot<List<ArgosSocialService.PlaySessionPayload>>()
    private val service = mockk<ArgosSocialService>(relaxed = true) {
        every { isConnected() } returns true
        every { playSessionSyncResult } returns results
        every { syncPlaySessions(capture(sent)) } answers {
            results.tryEmit(listOf(ArgosSocialService.SessionSyncResult(START, "accepted", null)))
        }
    }
    private val dao = mockk<PendingSocialSyncDao>(relaxed = true)
    private val coordinator = SocialSyncCoordinator(
        dao,
        mockk<SyncPreferencesRepository> { coEvery { getRommUserId() } returns OWNER },
        { service }
    )

    private fun drain(type: SocialSyncType, payload: String) {
        SocialSyncType.entries.forEach { coEvery { dao.getPendingByType(it, OWNER, any()) } returns emptyList() }
        coEvery { dao.getPendingByType(type, OWNER, any()) } returns
            listOf(PendingSocialSyncEntity(id = 1, syncType = type, payloadJson = payload, occurredAt = Instant.EPOCH))
        runBlocking { coordinator.processQueue() }
    }

    private fun session(ids: String) = """
        {"user_id":"me","device_id":"d","device_manufacturer":"m","device_model":"x","igdb_id":null,$ids
        "game_title":"Game","platform_slug":"android","start_time":"$START","end_time":"$START"}
    """

    @Test
    fun `a queued play session keeps its ids`() {
        drain(SocialSyncType.PLAY_SESSION, session("\"android_package\":\"com.example\","))

        assertEquals("com.example", sent.captured.single().toMap()["android_package"])
    }

    @Test
    fun `a play session queued by an older version goes out without ids`() {
        drain(SocialSyncType.PLAY_SESSION, session(""))

        val wire = sent.captured.single().toMap()
        assertFalse(listOf("android_package", "steam_app_id", "ra_game_id").any(wire::containsKey))
    }

    @Test
    fun `a queued play session keeps the time zone it was played in, also west of and at UTC`() {
        for (offset in listOf(540, 0, -300)) {
            drain(SocialSyncType.PLAY_SESSION, session("\"utc_offset_minutes\":$offset,"))
            assertEquals(offset, sent.captured.single().toMap()["utc_offset_minutes"])
        }
        drain(SocialSyncType.PLAY_SESSION, session(""))
        assertFalse(sent.captured.single().toMap().containsKey("utc_offset_minutes"))
    }

    @Test
    fun `the offset is the one that applied when the session began`() {
        val berlin = ZoneId.of("Europe/Berlin")

        assertEquals(60, PlaySessionPayload.utcOffsetAt(Instant.parse("2026-12-26T06:00:00Z"), berlin))
        assertEquals(120, PlaySessionPayload.utcOffsetAt(Instant.parse("2026-07-26T06:00:00Z"), berlin))
        assertEquals(330, PlaySessionPayload.utcOffsetAt(Instant.EPOCH, ZoneId.of("Asia/Kolkata")))
    }

    @Test
    fun `a queued play session keeps whether its time was measured, and an older one counts as not`() {
        drain(SocialSyncType.PLAY_SESSION, session("\"play_time_measured\":true,"))
        assertEquals(true, sent.captured.single().toMap()["play_time_measured"])

        drain(SocialSyncType.PLAY_SESSION, session(""))
        assertEquals(false, sent.captured.single().toMap()["play_time_measured"])
    }

    @Test
    fun `a queued post keeps its ids`() {
        drain(
            SocialSyncType.FEED_EVENT,
            """{"event_type":"started_playing","igdb_id":null,"steam_app_id":620,"game_title":"Game","data":{}}"""
        )

        verify {
            service.createFeedEvent(
                "started_playing", null, "Game", emptyMap(), GameIds(steamAppId = 620L), any(), AndroidEntryFacts.NONE
            )
        }
    }

    @Test
    fun `what is known of an Android entry survives the queue, on a session and on a post`() {
        val fields = "\"android_package\":\"com.android.chrome\",\"android_category\":\"communication\",\"has_image\":false,"
        drain(SocialSyncType.PLAY_SESSION, session(fields))

        val wire = sent.captured.single().toMap()
        assertEquals("com.android.chrome", wire["android_package"])
        assertEquals("communication", wire["android_category"])
        assertEquals(false, wire["has_image"])

        drain(SocialSyncType.FEED_EVENT, """{"event_type":"started_playing","igdb_id":null,$fields"game_title":"Game","data":{}}""")
        verify {
            service.createFeedEvent(
                "started_playing", null, "Game", emptyMap(), GameIds(androidPackage = "com.android.chrome"), any(),
                AndroidEntryFacts("communication", hasImage = false)
            )
        }
    }

    @Test
    fun `a post is done once sent, whatever the server makes of it`() = runBlocking {
        val answers = listOf(
            """{"event_id":"","deduped":false}""",
            """{"event_id":"e1","deduped":true}""",
            """{"event_id":"e2","deduped":false}"""
        )
        for (answer in answers) {
            val messages = mutableListOf<String>()
            val live = ArgosSocialService(mockk(relaxed = true), mockk { every { apkSigningCertHash } returns "" })
            live.carryThrough { messages += it }
            live.onCarrierConnected(true)
            val queue = mutableListOf(
                PendingSocialSyncEntity(
                    id = 1, syncType = SocialSyncType.FEED_EVENT, occurredAt = Instant.EPOCH,
                    payloadJson = """{"event_type":"started_playing","igdb_id":null,"game_title":"Chrome","data":{}}"""
                )
            )
            val rows = mockk<PendingSocialSyncDao>(relaxed = true) {
                coEvery { getPendingByType(any(), any(), any()) } returns emptyList()
                coEvery { getPendingByType(SocialSyncType.FEED_EVENT, OWNER, any()) } answers { queue.toList() }
                coEvery { deleteById(any()) } answers { queue.removeAll { it.id == firstArg<Long>() } }
            }
            val syncer = SocialSyncCoordinator(
                rows, mockk<SyncPreferencesRepository> { coEvery { getRommUserId() } returns OWNER }, { live }
            )

            syncer.processQueue()
            live.onCarried("""{"type":"create_feed_event","payload":$answer}""")
            val shown = withTimeout(5_000) { live.incomingMessages.first() }
            syncer.processQueue()

            assertEquals(1, messages.count { "create_feed_event" in it })
            assertEquals(emptyList<PendingSocialSyncEntity>(), queue)
            coVerify(exactly = 0) { rows.markFailed(any(), any()) }
            assertTrue("$shown", shown is ArgosSocialService.IncomingMessage.Raw)
        }
    }

    @Test
    fun `a session queued by an older version sends neither Android field`() {
        drain(SocialSyncType.PLAY_SESSION, session("\"android_package\":\"com.example\","))

        val wire = sent.captured.single().toMap()
        assertFalse("android_category" in wire)
        assertFalse("has_image" in wire)
    }

    private companion object {
        const val OWNER = 3L
        const val START = "2026-12-26T06:00:00Z"
    }
}
