package com.nendo.argosy.data.social

import com.nendo.argosy.data.local.entity.GameEntity
import com.nendo.argosy.data.model.GameSource
import org.json.JSONObject

/**
 * The ids other than IGDB's that name a game for the Social server. Unknown ones are null and are
 * left out of [toWire].
 */
data class GameIds(
    val androidPackage: String? = null,
    val steamAppId: Long? = null,
    val raGameId: Long? = null
) {
    fun toWire(): Map<String, Any> = buildMap {
        androidPackage?.let { put(ANDROID_PACKAGE, it) }
        steamAppId?.let { put(STEAM_APP_ID, it) }
        raGameId?.let { put(RA_GAME_ID, it) }
    }

    companion object {
        private const val ANDROID_PACKAGE = "android_package"
        private const val STEAM_APP_ID = "steam_app_id"
        private const val RA_GAME_ID = "ra_game_id"
        private const val ANDROID_PLATFORM = "android"

        val NONE = GameIds()

        fun of(game: GameEntity): GameIds {
            val isAndroidGame = game.source == GameSource.ANDROID_APP || game.platformSlug == ANDROID_PLATFORM
            return GameIds(
                androidPackage = game.packageName?.takeIf { isAndroidGame && it.isNotBlank() },
                steamAppId = game.steamAppId?.takeIf { it > 0 },
                raGameId = (game.effectiveRaId ?: game.raId)?.takeIf { it > 0 }
            )
        }

        fun fromWire(json: JSONObject): GameIds = GameIds(
            androidPackage = if (json.isNull(ANDROID_PACKAGE)) null else json.getString(ANDROID_PACKAGE),
            steamAppId = json.idOrNull(STEAM_APP_ID),
            raGameId = json.idOrNull(RA_GAME_ID)
        )

        private fun JSONObject.idOrNull(key: String): Long? = if (isNull(key)) null else getLong(key)
    }
}
