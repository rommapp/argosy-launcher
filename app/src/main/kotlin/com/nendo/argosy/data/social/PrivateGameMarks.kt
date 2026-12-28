package com.nendo.argosy.data.social

import com.nendo.argosy.data.local.entity.GameEntity
import com.nendo.argosy.data.remote.ra.RAGameVersion
import org.json.JSONArray
import org.json.JSONObject

/**
 * The games the player made Private for friends, by every kind of id the server lists them under.
 * [coversAllIds] is false for a server that knows IGDB ids only.
 */
data class PrivateGameMarks(
    val igdbIds: Set<Int> = emptySet(),
    val steamAppIds: Set<Long> = emptySet(),
    val androidPackages: Set<String> = emptySet(),
    val raGameIds: Set<Long> = emptySet(),
    val coversAllIds: Boolean = false
) {
    fun isPrivate(game: SocialGameKey): Boolean =
        game.igdbId in igdbIds ||
            game.otherIds.steamAppId in steamAppIds ||
            game.otherIds.androidPackage in androidPackages ||
            game.otherIds.raGameId in raGameIds

    fun isPrivate(game: GameEntity): Boolean = isPrivate(SocialGameKey.of(game))

    fun canMark(game: SocialGameKey): Boolean =
        game.igdbId != null || (coversAllIds && game.otherIds != GameIds.NONE)

    fun lacksAnIdOf(game: SocialGameKey): Boolean = with(game) != this

    fun with(game: SocialGameKey): PrivateGameMarks {
        val marked = copy(igdbIds = igdbIds + setOfNotNull(game.igdbId))
        if (!coversAllIds) return marked
        return marked.copy(
            steamAppIds = steamAppIds + setOfNotNull(game.otherIds.steamAppId),
            androidPackages = androidPackages + setOfNotNull(game.otherIds.androidPackage),
            raGameIds = raGameIds + setOfNotNull(game.otherIds.raGameId)
        )
    }

    fun without(game: SocialGameKey): PrivateGameMarks = copy(
        igdbIds = igdbIds - setOfNotNull(game.igdbId),
        steamAppIds = steamAppIds - setOfNotNull(game.otherIds.steamAppId),
        androidPackages = androidPackages - setOfNotNull(game.otherIds.androidPackage),
        raGameIds = raGameIds - setOfNotNull(game.otherIds.raGameId)
    )

    fun storedIgdbIds(): String? = igdbIds.takeIf { it.isNotEmpty() }?.joinToString(",")

    fun storedOtherIds(): String? {
        if (!coversAllIds) return null
        return JSONObject()
            .put(STEAM_APP_IDS, JSONArray(steamAppIds))
            .put(ANDROID_PACKAGES, JSONArray(androidPackages))
            .put(RA_GAME_IDS, JSONArray(raGameIds))
            .toString()
    }

    companion object {
        private const val IGDB_GAME_IDS = "igdb_game_ids"
        private const val STEAM_APP_IDS = "steam_app_ids"
        private const val ANDROID_PACKAGES = "android_packages"
        private const val RA_GAME_IDS = "ra_game_ids"

        fun fromWire(payload: JSONObject?): PrivateGameMarks {
            val igdbIds = payload?.optJSONArray(IGDB_GAME_IDS)?.toSetOf { getInt(it) }.orEmpty()
            return withOtherIds(igdbIds, payload)
        }

        fun fromStored(igdbIds: String?, otherIds: String?): PrivateGameMarks {
            val igdb = igdbIds?.split(",")?.mapNotNull { it.toIntOrNull() }?.toSet().orEmpty()
            val others = otherIds?.let { runCatching { withOtherIds(igdb, JSONObject(it)) }.getOrNull() }
            return others ?: PrivateGameMarks(igdbIds = igdb)
        }

        private fun withOtherIds(igdbIds: Set<Int>, lists: JSONObject?): PrivateGameMarks {
            val steam = lists?.optJSONArray(STEAM_APP_IDS)
            val android = lists?.optJSONArray(ANDROID_PACKAGES)
            val ra = lists?.optJSONArray(RA_GAME_IDS)
            if (steam == null || android == null || ra == null) return PrivateGameMarks(igdbIds = igdbIds)
            return PrivateGameMarks(
                igdbIds = igdbIds,
                steamAppIds = steam.toSetOf { getLong(it) },
                androidPackages = android.toSetOf { getString(it) },
                raGameIds = ra.toSetOf { RAGameVersion.gameIdOf(getLong(it)) },
                coversAllIds = true
            )
        }

        private fun <T> JSONArray.toSetOf(read: JSONArray.(Int) -> T): Set<T> =
            (0 until length()).mapTo(mutableSetOf()) { read(it) }
    }
}
