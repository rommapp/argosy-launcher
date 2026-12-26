package com.nendo.argosy.data.social

import com.nendo.argosy.data.local.entity.GameEntity
import org.json.JSONObject

/**
 * Every id a game goes by on the Social server, its IGDB id included.
 */
data class SocialGameKey(
    val igdbId: Int? = null,
    val otherIds: GameIds = GameIds.NONE
) {
    fun sharesIdWith(other: SocialGameKey): Boolean =
        (igdbId != null && igdbId == other.igdbId) ||
            (otherIds.steamAppId != null && otherIds.steamAppId == other.otherIds.steamAppId) ||
            (otherIds.androidPackage != null && otherIds.androidPackage == other.otherIds.androidPackage) ||
            (otherIds.raGameId != null && otherIds.raGameId == other.otherIds.raGameId)

    fun toWire(): Map<String, Any> = buildMap {
        igdbId?.let { put(IGDB_GAME_ID, it) }
        putAll(otherIds.toWire())
    }

    companion object {
        private const val IGDB_GAME_ID = "igdb_game_id"

        fun of(game: GameEntity): SocialGameKey = SocialGameKey(
            igdbId = game.igdbId?.takeIf { it > 0 }?.toInt(),
            otherIds = GameIds.of(game)
        )

        fun fromWire(json: JSONObject): SocialGameKey = SocialGameKey(
            igdbId = if (json.isNull(IGDB_GAME_ID)) null else json.getInt(IGDB_GAME_ID),
            otherIds = GameIds.fromWire(json)
        )
    }
}

/**
 * The player making [game] Private, or visible again when [isHide] is false.
 */
data class PrivateGameChange(val game: SocialGameKey, val isHide: Boolean) {

    fun appliedTo(marks: PrivateGameMarks): PrivateGameMarks =
        if (isHide) marks.with(game) else marks.without(game)

    companion object {

        /**
         * The change an error from the server is about, or null when it is about something else.
         */
        fun fromRefusal(payload: JSONObject): PrivateGameChange? {
            val isHide = when (payload.optString("request")) {
                MessageTypes.HIDE_GAME -> true
                MessageTypes.UNHIDE_GAME -> false
                else -> return null
            }
            return PrivateGameChange(SocialGameKey.fromWire(payload), isHide)
        }
    }
}
