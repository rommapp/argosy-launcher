package com.nendo.argosy.data.social

import com.nendo.argosy.data.local.entity.GameEntity
import com.nendo.argosy.data.model.GameSource
import com.nendo.argosy.data.quaypass.checkInGame
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PrivateGameMarksTest {

    private val all = PrivateGameMarks(
        igdbIds = setOf(1070),
        steamAppIds = setOf(620L),
        androidPackages = setOf("com.example.game"),
        raGameIds = setOf(228L),
        coversAllIds = true
    )

    private val unmatched = GameEntity(
        id = 1L,
        platformId = 1L,
        platformSlug = "snes",
        title = "Game",
        sortTitle = "game",
        localPath = null,
        rommId = null,
        igdbId = null,
        source = GameSource.ROMM_SYNCED
    )

    private val android = unmatched.copy(source = GameSource.ANDROID_APP, packageName = "com.example.game")

    @Test
    fun `a game is Private by any one of its ids`() {
        assertTrue(all.isPrivate(unmatched.copy(igdbId = 1070L)))
        assertTrue(all.isPrivate(unmatched.copy(steamAppId = 620L)))
        assertTrue(all.isPrivate(android))
        assertTrue(all.isPrivate(unmatched.copy(raId = 228L)))
        assertTrue(all.isPrivate(unmatched.copy(igdbId = 5L, raId = 228L)))
    }

    @Test
    fun `a game with no id or only other ids is not Private`() {
        assertFalse(all.isPrivate(unmatched))
        assertFalse(all.isPrivate(unmatched.copy(igdbId = 228L, steamAppId = 1070L, raId = 620L)))
        assertFalse(PrivateGameMarks().isPrivate(android))
    }

    @Test
    fun `an answer without all three new lists is from a server that knows IGDB ids only`() {
        val old = PrivateGameMarks.fromWire(JSONObject("""{"igdb_game_ids":[1070]}"""))

        assertEquals(PrivateGameMarks(igdbIds = setOf(1070)), old)
        assertTrue(old.canMark(SocialGameKey(igdbId = 5)))
        assertFalse(old.canMark(SocialGameKey.of(android)))
        assertEquals(old, old.with(SocialGameKey.of(android)))
        assertEquals(PrivateGameMarks(), PrivateGameMarks.fromWire(null))
    }

    @Test
    fun `an answer with empty new lists is from a server that can mark any id`() {
        val new = PrivateGameMarks.fromWire(
            JSONObject("""{"igdb_game_ids":[],"steam_app_ids":[],"android_packages":[],"ra_game_ids":[]}""")
        )

        assertTrue(new.canMark(SocialGameKey.of(android)))
        assertFalse(new.canMark(SocialGameKey.of(unmatched)))
        assertTrue(new.with(SocialGameKey.of(android)).isPrivate(android))
    }

    @Test
    fun `every list of an answer is read`() {
        val answer = """{"igdb_game_ids":[1070],"steam_app_ids":[620],
            "android_packages":["com.example.game"],"ra_game_ids":[228]}"""

        assertEquals(all, PrivateGameMarks.fromWire(JSONObject(answer)))
    }

    @Test
    fun `a game marked Private by an unsupported version's id stays Private`() {
        val stored = """{"steam_app_ids":[],"android_packages":[],"ra_game_ids":[1000000228]}"""

        val marks = PrivateGameMarks.fromStored(null, stored)

        assertTrue(marks.isPrivate(unmatched.copy(verifiedRaId = 1_000_000_228L, raIdVerified = true)))
        assertTrue(marks.isPrivate(unmatched.copy(raId = 228L)))
        assertEquals(setOf(228L), marks.raGameIds)
    }

    @Test
    fun `stored lists that can't be read leave the IGDB ids`() {
        assertEquals(PrivateGameMarks(igdbIds = setOf(1070)), PrivateGameMarks.fromStored("1070", "{broken"))
    }

    @Test
    fun `a game lacks an id only while one of its ids is unlisted`() {
        val listed = SocialGameKey(1070, GameIds("com.example.game", 620L, 228L))

        assertFalse(all.lacksAnIdOf(listed))
        assertTrue(all.lacksAnIdOf(listed.copy(otherIds = GameIds(raGameId = 9L))))
        assertTrue(all.lacksAnIdOf(listed.copy(igdbId = 5)))
    }

    @Test
    fun `Check-In leaves out a last game that is Private by any id`() {
        val matched = unmatched.copy(igdbId = 5L, raId = 9L)

        assertEquals(matched, checkInGame(matched, all))
        assertNull(checkInGame(matched.copy(raId = 228L), all))
        assertNull(checkInGame(matched.copy(igdbId = 1070L), all))
        assertNull(checkInGame(unmatched.copy(raId = 228L), all))
        assertNull(checkInGame(null, all))
    }

    @Test
    fun `a refusal names the change it is about, and other errors name none`() {
        fun refusal(request: String) = PrivateGameChange.fromRefusal(
            JSONObject("""{"code":"db_error","message":"no","request":"$request","ra_game_id":228}""")
        )
        val game = SocialGameKey(otherIds = GameIds(raGameId = 228L))

        assertEquals(PrivateGameChange(game, isHide = true), refusal("hide_game"))
        assertEquals(PrivateGameChange(game, isHide = false), refusal("unhide_game"))
        assertNull(refusal("upsert_review"))
        assertNull(PrivateGameChange.fromRefusal(JSONObject("""{"code":"db_error","ra_game_id":228}""")))
    }
}
