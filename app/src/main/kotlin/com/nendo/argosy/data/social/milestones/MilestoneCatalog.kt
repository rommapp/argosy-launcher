package com.nendo.argosy.data.social.milestones

import com.nendo.argosy.data.social.FeedEventType

/**
 * What the app knows about a milestone without asking: the [unit] its amounts count, how many
 * steps it has, whether a post about it can name a game, and whether its days may be shown.
 */
data class KnownMilestone(
    val unit: String,
    val stepCount: Int,
    val namesGame: Boolean = false,
    val hasDates: Boolean = true
)

object MilestoneCatalog {
    const val FINISHED = "finished"
    const val COMPLETIONIST = "completionist"
    const val DEEP_DIVE = "deep_dive"

    private val known: Map<String, KnownMilestone> = mapOf(
        "game_hours" to KnownMilestone("hours", 5, namesGame = true),
        DEEP_DIVE to KnownMilestone("dives", 3, namesGame = true),
        "day_streak" to KnownMilestone("days", 4),
        "after_dark" to KnownMilestone("nights", 3),
        "weeks" to KnownMilestone("weeks", 4),
        "comebacks" to KnownMilestone("games", 3, namesGame = true),
        FINISHED to KnownMilestone("games", 3, namesGame = true),
        COMPLETIONIST to KnownMilestone("games", 3, namesGame = true),
        "collector" to KnownMilestone("games", 4),
        "decades" to KnownMilestone("decades", 3),
        "genres" to KnownMilestone("genres", 3),
        "studio" to KnownMilestone("games", 1),
        "month_platforms" to KnownMilestone("platforms", 3),
        "platforms" to KnownMilestone("platforms", 3),
        "trendsetter" to KnownMilestone("games", 3),
        "reviews" to KnownMilestone("reviews", 4),
        "track_lists" to KnownMilestone("lists", 3),
        "quaypass" to KnownMilestone("people", 4, hasDates = false),
        "netplay_hosted" to KnownMilestone("rooms", 5, hasDates = false),
        "netplay_played" to KnownMilestone("rooms", 5, hasDates = false),
        "netplay_watched" to KnownMilestone("rooms", 5, hasDates = false),
        "netplay_passed" to KnownMilestone("rooms", 5, hasDates = false),
        "years" to KnownMilestone("years", 4)
    )

    val keys: Set<String> get() = known.keys

    operator fun get(key: String): KnownMilestone? = known[key]
}

/**
 * The milestone a post of this type shares its name and drawing with.
 */
val FeedEventType.sharedMilestone: String?
    get() = when (this) {
        FeedEventType.COMPLETED -> MilestoneCatalog.FINISHED
        FeedEventType.PERFECT_GAME -> MilestoneCatalog.COMPLETIONIST
        FeedEventType.MARATHON_SESSION -> MilestoneCatalog.DEEP_DIVE
        else -> null
    }

/**
 * A step in a post about milestones.
 */
data class PostedMilestone(val key: String, val step: Int, val amount: Int) {
    val known: KnownMilestone? get() = MilestoneCatalog[key]
}

/**
 * The steps a post's payload names, without the entries that lack what a step needs.
 */
fun postedMilestones(payload: Map<String, Any?>?): List<PostedMilestone> =
    (payload?.get("milestones") as? List<*>).orEmpty().mapNotNull { entry ->
        val fields = entry as? Map<*, *> ?: return@mapNotNull null
        val key = (fields["key"] as? String)?.ifBlank { null } ?: return@mapNotNull null
        val step = (fields["step"] as? Number)?.toInt() ?: return@mapNotNull null
        val amount = (fields["amount"] as? Number)?.toInt() ?: return@mapNotNull null
        PostedMilestone(key, step, amount).takeIf { step > 0 && amount > 0 }
    }.distinctBy { it.key }
