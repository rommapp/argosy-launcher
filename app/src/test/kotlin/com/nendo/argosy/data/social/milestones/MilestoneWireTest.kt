package com.nendo.argosy.data.social.milestones

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MilestoneWireTest {

    private val documented = """
        {"milestones":[{"key":"finished","name":"Roll Credits","purpose":"Finish a game","unit":"games","count":1,
        "steps":[{"step":1,"amount":1,"reached":true,"reached_on":"2026-06-01","new":true},{"step":2,"amount":3,"reached":false}]}],
        "pinned":["finished"],"recent":["finished"],"max_pins":4}
    """.trimIndent()

    @Test
    fun `the documented list is read whole and survives being stored`() {
        val list = checkNotNull(MilestoneWire.list(JSONObject(documented)))
        val finished = checkNotNull(list["finished"])

        assertEquals("Roll Credits", finished.name)
        assertEquals(1, finished.count)
        assertEquals("2026-06-01", finished.reached.single().reachedOn)
        assertEquals(3, finished.next?.amount)
        assertEquals(listOf(MilestoneStepKey("finished", 1)), list.unseen)
        assertEquals(4, list.maxPins)
        assertEquals(list, MilestoneWire.list(JSONObject(MilestoneWire.toJson(list).toString())))
    }

    @Test
    fun `a friend's milestone has no count, no days and nothing new`() {
        val friend = """{"milestones":[{"key":"weeks","name":"Long Haul","purpose":"p","unit":"weeks",
            "steps":[{"step":1,"amount":4,"reached":true}]}],"pinned":[],"recent":["weeks"],"max_pins":4}"""

        val weeks = checkNotNull(MilestoneWire.list(JSONObject(friend))?.get("weeks"))

        assertNull(weeks.count)
        assertNull(weeks.reached.single().reachedOn)
        assertFalse(weeks.isNew)
    }

    @Test
    fun `entries that lack what they need are left out and the rest stay`() {
        val odd = """{"milestones":[null,7,"x",{},{"key":""},{"key":"noSteps"},{"key":"badSteps","steps":"three"},
            {"key":"zero","steps":[{"step":0,"amount":0}]},
            {"key":"finished","steps":[null,{"step":1,"amount":1,"reached":true},{"step":2}]}],
            "pinned":[3,null,"finished"],"recent":"finished"}"""

        val list = checkNotNull(MilestoneWire.list(JSONObject(odd)))

        assertEquals(listOf("finished"), list.milestones.map { it.key })
        assertEquals("finished", list["finished"]?.name)
        assertEquals(1, list["finished"]?.steps?.size)
        assertEquals(0, list.maxPins)
        assertEquals(listOf("finished"), list.unpinnedEarned.map { it.key } + list.pinnedEarned.map { it.key })
    }

    @Test
    fun `a message without a list is no list, and an empty one is`() {
        assertNull(MilestoneWire.list(JSONObject("{}")))
        assertNull(MilestoneWire.list(JSONObject("""{"milestones":{"a":1}}""")))
        assertTrue(checkNotNull(MilestoneWire.list(JSONObject("""{"milestones":[]}"""))).milestones.isEmpty())
        assertNull(MilestoneWire.pins(JSONObject("{}")))
        assertEquals(emptyList<String>(), MilestoneWire.pins(JSONObject("""{"pinned":[]}""")))
    }

    @Test
    fun `a push names each milestone it can and drops the rest`() {
        val push = """{"milestones":[{"key":"finished","name":"Roll Credits","step":1,"amount":1,"total_steps":3,"caption":"c"},
            {"key":"moon","step":2,"amount":9,"total_steps":1},{"name":"nameless","step":1,"amount":1},{"key":"x","step":"one"}]}"""

        val reached = MilestoneWire.reached(JSONObject(push))

        assertEquals(listOf("finished", "moon"), reached.map { it.key })
        assertEquals(3, reached.first().totalSteps)
        assertEquals("moon", reached.last().name)
        assertEquals(2, reached.last().totalSteps)
        assertTrue(MilestoneWire.reached(JSONObject("""{"milestones":"finished"}""")).isEmpty())
    }

    @Test
    fun `pinned ones come first in their order, then the latest, then any the server forgot`() {
        fun earned(key: String, isReached: Boolean = true) =
            Milestone(key, key, "", "", 1, listOf(MilestoneStep(1, 1, isReached)))
        val list = MilestoneList(
            milestones = listOf(earned("a"), earned("b"), earned("c"), earned("d"), earned("e", isReached = false)),
            pinned = listOf("c", "e", "gone", "a"),
            recent = listOf("b", "a", "c")
        )

        assertEquals(listOf("c", "a"), list.pinnedEarned.map { it.key })
        assertEquals(listOf("b", "d"), list.unpinnedEarned.map { it.key })
        assertEquals(listOf("e"), list.notEarned.map { it.key })
        assertEquals(4, list.earnedCount)
    }
}
