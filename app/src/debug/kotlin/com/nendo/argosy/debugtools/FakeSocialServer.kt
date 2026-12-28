package com.nendo.argosy.debugtools

import com.nendo.argosy.data.social.ArgosSocialService
import org.json.JSONArray
import org.json.JSONObject
import java.time.Instant
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/**
 * Answers the milestone, profile and feed messages of the Social server inside the app, for a debug
 * build that isn't signed in anywhere. Nothing it is sent leaves the device.
 */
class FakeSocialServer(private val service: ArgosSocialService) {

    /**
     * What the server is asked to be: [knowsMilestones] false answers like one without them.
     */
    var knowsMilestones = true
    private val earned = LinkedHashMap<String, Earned>()
    private var pinned = listOf<String>()
    private var refusesPins = false

    private class Earned(var step: Int, var count: Int, val unseen: MutableSet<Int> = mutableSetOf())

    private class Entry(val key: String, val name: String, val purpose: String, val unit: String, val amounts: List<Int>)

    fun connect() {
        service.carryThrough(::onMessage)
        service.onCarrierConnected(true)
        push("friends", JSONObject().put("friends", JSONArray().put(friend())))
        push("feed_data", JSONObject().put("events", feed()).put("has_more", false))
    }

    fun disconnect() = service.onCarrierConnected(false)

    fun refusePins(refuses: Boolean) {
        refusesPins = refuses
    }

    /**
     * Fills the player's list: `some` as in the drawings, `all`, `new` with every step unseen, or
     * nothing.
     */
    fun fill(state: String) {
        earned.clear()
        pinned = emptyList()
        when (state) {
            "some" -> {
                SOME.forEach { (key, step, count) -> earned[key] = Earned(step, count) }
                earned.getValue("completionist").unseen += 1
                earned.getValue("after_dark").unseen += 2
                pinned = PINS
            }
            "all", "new" -> {
                LIST.forEach { entry ->
                    val unseen = if (state == "new") entry.amounts.indices.map { it + 1 }.toMutableSet() else mutableSetOf()
                    earned[entry.key] = Earned(entry.amounts.size, entry.amounts.last() * 6 / 5, unseen)
                }
                if (state == "all") pinned = PINS
            }
        }
    }

    /**
     * Reaches the next step of each key. [isPushed] tells the app, otherwise it finds out when it
     * next asks.
     */
    fun reach(keys: List<String>, isPushed: Boolean) {
        val steps = JSONArray()
        keys.forEach { key ->
            val entry = LIST.firstOrNull { it.key == key } ?: Entry(key, "Moon Walker", "Walk on the moon", "walks", listOf(3, 9))
            val own = earned.getOrPut(key) { Earned(0, 0) }
            own.step = (own.step + 1).coerceAtMost(entry.amounts.size)
            own.count = entry.amounts[own.step - 1]
            own.unseen += own.step
            steps.put(
                JSONObject().put("key", key).put("name", entry.name).put("step", own.step)
                    .put("amount", entry.amounts[own.step - 1]).put("total_steps", entry.amounts.size)
                    .put("caption", entry.name)
            )
        }
        if (isPushed) push("milestones_reached", JSONObject().put("milestones", steps))
    }

    /**
     * Turns the finished-game post into a milestone post, as the server does.
     */
    fun changePost() = push(
        "feed_event_updated",
        JSONObject().put("event_id", "e-completed").put("like_count", 3).put("comment_count", 1)
            .put("type", "achievements_reached")
            .put("payload", posted("finished" to 1, caption = "Roll Credits: finished a game"))
    )

    private fun onMessage(text: String) {
        val message = JSONObject(text)
        val payload = message.optJSONObject("payload") ?: JSONObject()
        when (val type = message.getString("type")) {
            "get_milestones" -> if (knowsMilestones) push("milestones", list(payload.optString("user_id"))) else refuse(type)
            "mark_milestones_seen" -> push("milestones_seen", JSONObject().put("milestones", markSeen(payload)))
            "set_milestone_pins" -> if (!refusesPins) {
                pinned = payload.getJSONArray("pinned").let { keys -> List(keys.length()) { keys.getString(it) } }
                push("milestone_pins_set", JSONObject().put("pinned", JSONArray(pinned)))
            }
            "get_user_profile" -> profile(payload.optString("user_id"))
        }
    }

    private fun refuse(type: String) = fail("unknown_type", "Unknown message type: $type")

    private fun fail(code: String, message: String) =
        push("error", JSONObject().put("code", code).put("message", message))

    private fun push(type: String, payload: JSONObject) =
        service.onCarried(JSONObject().put("type", type).put("payload", payload).toString())

    private fun markSeen(payload: JSONObject): JSONArray {
        val marked = JSONArray()
        val steps = payload.optJSONArray("milestones") ?: return marked
        for (index in 0 until steps.length()) {
            val step = steps.getJSONObject(index)
            if (earned[step.getString("key")]?.unseen?.remove(step.getInt("step")) == true) marked.put(step)
        }
        return marked
    }

    private fun list(userId: String): JSONObject {
        val isFriend = userId == FRIEND_ID
        val order = if (isFriend) FRIENDS else earned.keys.toList()
        return JSONObject()
            .put("milestones", JSONArray(LIST.map { if (isFriend) friendEntry(it) else ownEntry(it) } + unknownEntries(isFriend)))
            .put("pinned", JSONArray(if (isFriend) FRIENDS.take(FRIEND_PINS) else pinned))
            .put("recent", JSONArray(order))
            .put("max_pins", MAX_PINS)
    }

    private fun unknownEntries(isFriend: Boolean): List<JSONObject> =
        if (isFriend) emptyList() else (earned.keys - LIST.map { it.key }.toSet()).map {
            ownEntry(Entry(it, "Moon Walker", "Walk on the moon", "walks", listOf(3, 9)))
        }

    private fun entry(entry: Entry, reached: Int, step: (Int, JSONObject) -> Unit): JSONObject = JSONObject()
        .put("key", entry.key).put("name", entry.name).put("purpose", entry.purpose).put("unit", entry.unit)
        .put(
            "steps",
            JSONArray(
                entry.amounts.mapIndexed { index, amount ->
                    JSONObject().put("step", index + 1).put("amount", amount).put("reached", index < reached)
                        .also { if (index < reached) step(index, it) }
                }
            )
        )

    private fun ownEntry(entry: Entry): JSONObject {
        val own = earned[entry.key]
        return entry(entry, own?.step ?: 0) { index, step ->
            step.put("reached_on", LocalDate.now().minusDays(DAYS_APART * ((own?.step ?: 0) - index)).toString())
            step.put("new", own?.unseen?.contains(index + 1) == true)
        }.put("count", own?.count ?: 0)
    }

    private fun friendEntry(entry: Entry): JSONObject {
        val place = FRIENDS.indexOf(entry.key)
        val reached = if (place < 0) 0 else 1 + (place * 2 + 1) % entry.amounts.size
        return entry(entry, reached) { _, _ -> }
    }

    private fun profile(userId: String) {
        val isFriend = userId == FRIEND_ID
        if (userId.isNotBlank() && !isFriend && userId != OWN_ID) {
            fail("not_found", "User not found")
            return
        }
        push(
            "user_profile",
            JSONObject().put("user", if (isFriend) FRIEND_USER else OWN_USER)
                .put("relationship", if (isFriend) "friend" else "self")
                .put("member_since", "2026-07-01").put("total_play_hours", 214.0).put("game_count", 37).put("friend_count", 8)
                .put("top_genre", "Adventure").put("top_platform", "PS1").put("favorite_decade", "1990s")
                .put("daily_playtime", JSONArray(List(30) { day(it) }))
                .put("most_played", JSONArray(GAMES.mapIndexed(::played)))
        )
    }

    private fun day(index: Int): JSONObject = JSONObject()
        .put("date", LocalDate.now().minusDays(29L - index).toString())
        .put("hours", if (index % 3 == 0) index / 10.0 else 0.2)

    private fun played(index: Int, title: String): JSONObject = JSONObject()
        .put("igdb_id", index + 1).put("title", title).put("total_hours", 41.0 - index * 5).put("session_count", 18 - index * 2)

    private fun friend(): JSONObject = JSONObject().put("user", FRIEND_USER).put("status", "accepted")
        .put("presence", JSONObject().put("status", "online"))

    private fun posted(vararg steps: Pair<String, Int>, caption: String): JSONObject = JSONObject()
        .put(
            "milestones",
            JSONArray(
                steps.map { (key, step) ->
                    JSONObject().put("key", key).put("step", step)
                        .put("amount", LIST.firstOrNull { it.key == key }?.amounts?.get(step - 1) ?: 3)
                }
            )
        )
        .put("caption", caption)

    private fun post(id: String, type: String, user: JSONObject, game: String?, payload: JSONObject?): JSONObject = JSONObject()
        .put("id", id).put("user_id", user.getString("id")).put("user", user).put("type", type)
        .put("payload", payload).put("fallback_title", game.orEmpty())
        .put("created_at", Instant.now().minus(2, ChronoUnit.HOURS).toString())
        .also { event -> game?.let { event.put("game", JSONObject().put("igdb_id", 1).put("title", it)) } }

    private fun feed(): JSONArray = JSONArray()
        .put(post("e-reached-game", "achievements_reached", FRIEND_USER, GAMES[0], posted("game_hours" to 3, caption = "Main Quest")))
        .put(post("e-reached", "achievements_reached", FRIEND_USER, null, posted("collector" to 2, caption = "Collector")))
        .put(
            post(
                "e-several", "achievements_reached", OWN_USER, null,
                posted("day_streak" to 2, "genres" to 1, "platforms" to 2, caption = "3 milestones")
            )
        )
        .put(post("e-unknown", "achievements_reached", FRIEND_USER, null, posted("moon_walk" to 1, caption = "Moon Walker: walked on the moon")))
        .put(post("e-odd", "achievements_reached", FRIEND_USER, null, JSONObject().put("milestones", "none").put("caption", "Reached something")))
        .put(post("e-completed", "completed", FRIEND_USER, GAMES[1], null))
        .put(post("e-perfect", "perfect_game", FRIEND_USER, GAMES[2], null))
        .put(post("e-marathon", "marathon_session", FRIEND_USER, GAMES[3], JSONObject().put("duration_mins", 312)))
        .put(post("e-started", "started_playing", FRIEND_USER, GAMES[4], null))
        .put(
            post(
                "e-review", "game_reviewed", ANONYMOUS_USER, GAMES[5],
                JSONObject().put("recommended", true).put("preview", "A quiet ferry ride I will not forget.")
            )
        )

    companion object {
        const val OWN_ID = "u-own"
        const val OWN_NAME = "marlow"
        const val FRIEND_ID = "u-friend"
        private const val MAX_PINS = 4
        private const val FRIEND_PINS = 3
        private const val DAYS_APART = 13L

        private fun user(id: String, name: String, color: String): JSONObject = JSONObject().put("id", id)
            .put("username", name.lowercase()).put("display_name", name).put("avatar_color", color)

        private val OWN_USER = user(OWN_ID, "Marlow", "#2F7D5B")
        private val FRIEND_USER = user(FRIEND_ID, "Corvo", "#8A3FA0")
        private val ANONYMOUS_USER = user("anon-1f2e", "Quiet Heron", "#46627F")
        private val PINS = listOf("finished", "day_streak", "collector", "game_hours")
        private val GAMES = listOf("Lantern Hollow", "Copper Tide", "Red Summit", "Paper Comet", "Moss Gate", "Slow Ferry")
        private val FRIENDS = listOf(
            "netplay_hosted", "weeks", "trendsetter", "finished", "day_streak", "studio", "collector",
            "genres", "reviews", "game_hours", "platforms", "comebacks", "years", "deep_dive"
        )
        private val SOME = listOf(
            Triple("completionist", 1, 1), Triple("after_dark", 2, 8), Triple("platforms", 3, 21),
            Triple("netplay_played", 1, 3), Triple("quaypass", 2, 7), Triple("finished", 1, 2),
            Triple("day_streak", 2, 9), Triple("collector", 2, 37), Triple("game_hours", 3, 41)
        )
        private val ROOMS = listOf(1, 5, 10, 25, 50)
        private val LIST = listOf(
            Entry("game_hours", "Main Quest", "Sink hours into one game", "hours", listOf(5, 10, 25, 50, 100)),
            Entry("deep_dive", "Deep Dive", "Play one game for 4 hours straight", "dives", listOf(1, 10, 50)),
            Entry("day_streak", "Hot Streak", "Play every day", "days", listOf(3, 7, 14, 30)),
            Entry("after_dark", "After Dark", "Play between midnight and 4 am", "nights", listOf(1, 5, 25)),
            Entry("weeks", "Long Haul", "Play a game this week", "weeks", listOf(4, 12, 26, 52)),
            Entry("comebacks", "Second Wind", "Return to a game after 30 days", "games", listOf(1, 3, 10)),
            Entry("finished", "Roll Credits", "Finish a game", "games", listOf(1, 3, 10)),
            Entry("completionist", "Completionist", "Unlock every achievement in a game", "games", listOf(1, 3, 10)),
            Entry("collector", "Collector", "Play a new game", "games", listOf(10, 25, 50, 100)),
            Entry("decades", "Time Traveler", "Play a game from another decade", "decades", listOf(3, 4, 5)),
            Entry("genres", "Variety Pack", "Try a new genre", "genres", listOf(5, 10, 15)),
            Entry("studio", "Superfan", "Play 5 games by one studio", "games", listOf(5)),
            Entry("month_platforms", "Juggling Act", "Play on several platforms in one month", "platforms", listOf(3, 5, 8)),
            Entry("platforms", "Gearhead", "Play on a new platform", "platforms", listOf(5, 10, 20)),
            Entry("trendsetter", "Trendsetter", "Start a game before a friend does", "games", listOf(1, 3, 10)),
            Entry("reviews", "Two Cents", "Write a review", "reviews", listOf(1, 5, 10, 25)),
            Entry("track_lists", "Sound Test", "Get a track list accepted", "lists", listOf(1, 5, 25)),
            Entry("quaypass", "Crossed Paths", "Meet someone new with QuayPass", "people", listOf(1, 5, 10, 25)),
            Entry("netplay_hosted", "Game Night", "Host a netplay room", "rooms", ROOMS),
            Entry("netplay_played", "Plus One", "Join a netplay room", "rooms", ROOMS),
            Entry("netplay_watched", "Backseat Gamer", "Watch a netplay room", "rooms", ROOMS),
            Entry("netplay_passed", "Hot Potato", "Pass the controller in netplay", "rooms", ROOMS),
            Entry("years", "Old Salt", "Spend a year on Argosy", "years", listOf(1, 2, 3, 5))
        )
    }
}
