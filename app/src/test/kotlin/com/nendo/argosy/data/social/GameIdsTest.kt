package com.nendo.argosy.data.social

import com.nendo.argosy.data.local.entity.GameEntity
import com.nendo.argosy.data.model.GameSource
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Test

class GameIdsTest {

    private fun game(platform: String, source: GameSource) = GameEntity(
        platformId = 1L,
        platformSlug = platform,
        title = "Game",
        sortTitle = "game",
        localPath = null,
        rommId = null,
        igdbId = null,
        source = source
    )

    @Test
    fun `an Android game goes by its package name`() {
        val app = game("android", GameSource.ANDROID_APP).copy(packageName = "com.mojang.minecraftpe")
        val fromRomM = game("android", GameSource.ROMM_SYNCED).copy(packageName = "com.mojang.minecraftpe")

        assertEquals(mapOf("android_package" to "com.mojang.minecraftpe"), GameIds.of(app).toWire())
        assertEquals(mapOf("android_package" to "com.mojang.minecraftpe"), GameIds.of(fromRomM).toWire())
    }

    @Test
    fun `a package name stored on a game for another platform is not sent`() {
        val rom = game("snes", GameSource.ROMM_SYNCED).copy(packageName = "com.retroarch")

        assertEquals(emptyMap<String, Any>(), GameIds.of(rom).toWire())
    }

    @Test
    fun `a Steam game goes by its app id`() {
        val steam = game("steam", GameSource.STEAM).copy(steamAppId = 620L)

        assertEquals(mapOf("steam_app_id" to 620L), GameIds.of(steam).toWire())
    }

    @Test
    fun `the RetroAchievements game found from the file wins over the one RomM names`() {
        val rom = game("snes", GameSource.ROMM_SYNCED).copy(raId = 1L)

        assertEquals(mapOf("ra_game_id" to 1L), GameIds.of(rom).toWire())
        assertEquals(
            mapOf("ra_game_id" to 228L),
            GameIds.of(rom.copy(verifiedRaId = 228L, raIdVerified = true)).toWire()
        )
    }

    @Test
    fun `an unsupported ROM version goes by the id of its game`() {
        val rom = game("snes", GameSource.ROMM_SYNCED)

        listOf(1_000_000_228L, 1_100_000_228L, 1_200_000_228L).forEach { id ->
            assertEquals(
                mapOf("ra_game_id" to 228L),
                GameIds.of(rom.copy(verifiedRaId = id, raIdVerified = true)).toWire()
            )
        }
    }

    @Test
    fun `ids come back unchanged from a queued message`() {
        val all = GameIds(androidPackage = "com.example", steamAppId = 620L, raGameId = 228L)

        assertEquals(all, GameIds.fromWire(JSONObject(JSONObject(all.toWire()).toString())))
        assertEquals(GameIds.NONE, GameIds.fromWire(JSONObject("""{"igdb_id":null}""")))
    }
}
