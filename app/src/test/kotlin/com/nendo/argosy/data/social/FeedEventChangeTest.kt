package com.nendo.argosy.data.social

import com.nendo.argosy.data.social.milestones.MilestoneCatalog
import com.nendo.argosy.data.social.milestones.PostedMilestone
import com.nendo.argosy.data.social.milestones.postedMilestones
import com.nendo.argosy.data.social.milestones.sharedMilestone
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class FeedEventChangeTest {

    private val event = FeedEventDto(
        id = "e1",
        userId = "u",
        user = null,
        type = "completed",
        payload = mapOf("note" to "old"),
        igdbId = 5,
        fallbackTitle = "Copper Tide",
        createdAt = "2026-12-28T10:00:00Z"
    )

    private fun change(text: String) = FeedEventChange.fromWire(JSONObject(text))

    @Test
    fun `counts alone leave the post what it was`() {
        val changed = change("""{"event_id":"e1","like_count":4,"comment_count":2}""").appliedTo(event)

        assertEquals(event.copy(likeCount = 4, commentCount = 2), changed)
    }

    @Test
    fun `a post turns into another with its new payload and keeps the rest`() {
        val changed = change(
            """{"event_id":"e1","like_count":4,"comment_count":2,"type":"achievements_reached",
                "payload":{"milestones":[{"key":"finished","step":1,"amount":1}],"caption":"c"}}"""
        ).appliedTo(event)

        assertEquals(FeedEventType.ACHIEVEMENTS_REACHED, changed.eventType)
        assertEquals(listOf(PostedMilestone("finished", 1, 1)), postedMilestones(changed.payload))
        assertEquals(event.createdAt, changed.createdAt)
        assertEquals(event.igdbId, changed.igdbId)
    }

    @Test
    fun `half a change, or one for another post, changes no type`() {
        assertEquals("completed", change("""{"event_id":"e1","like_count":1,"comment_count":0,"type":"doodle"}""").appliedTo(event).type)
        assertEquals("completed", change("""{"event_id":"e1","like_count":1,"comment_count":0,"type":7,"payload":{}}""").appliedTo(event).type)
        assertSame(event, change("""{"event_id":"e2","like_count":1,"comment_count":0,"type":"doodle","payload":{}}""").appliedTo(event))
    }

    @Test
    fun `a payload is plain maps and lists all the way down`() {
        val plain = JSONObject("""{"a":[{"b":[1,null]}],"c":null}""").toPlainMap()

        assertEquals(mapOf("a" to listOf(mapOf("b" to listOf(1, null))), "c" to null), plain)
    }

    @Test
    fun `odd entries in a milestone post are left out`() {
        val payload = mapOf(
            "milestones" to listOf(
                null, "finished", mapOf("key" to "finished"), mapOf("key" to 4, "step" to 1, "amount" to 1),
                mapOf("key" to "weeks", "step" to 0, "amount" to 4), mapOf("key" to "weeks", "step" to 2, "amount" to 12),
                mapOf("key" to "weeks", "step" to 3, "amount" to 26)
            )
        )

        assertEquals(listOf(PostedMilestone("weeks", 2, 12)), postedMilestones(payload))
        assertTrue(postedMilestones(mapOf("milestones" to "none")).isEmpty())
        assertTrue(postedMilestones(null).isEmpty())
    }

    @Test
    fun `three kinds of post share a milestone and first play doesn't`() {
        assertEquals(MilestoneCatalog.FINISHED, FeedEventType.COMPLETED.sharedMilestone)
        assertEquals(MilestoneCatalog.COMPLETIONIST, FeedEventType.PERFECT_GAME.sharedMilestone)
        assertEquals(MilestoneCatalog.DEEP_DIVE, FeedEventType.MARATHON_SESSION.sharedMilestone)
        assertNull(FeedEventType.STARTED_PLAYING.sharedMilestone)
    }
}
