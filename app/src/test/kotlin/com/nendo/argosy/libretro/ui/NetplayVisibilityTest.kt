package com.nendo.argosy.libretro.ui

import com.nendo.argosy.data.local.entity.GameEntity
import com.nendo.argosy.data.model.GameSource
import com.nendo.argosy.data.preferences.SyncPreferences
import com.nendo.argosy.data.social.PrivateGameMarks
import org.junit.Assert.assertEquals
import org.junit.Test

class NetplayVisibilityTest {

    private val game = GameEntity(
        id = 1L,
        platformId = 1L,
        platformSlug = "snes",
        title = "Game",
        sortTitle = "game",
        localPath = null,
        rommId = null,
        igdbId = GAME.toLong(),
        source = GameSource.ROMM_SYNCED
    )

    private fun visibility(
        prefs: SyncPreferences = SyncPreferences(socialShowNowPlaying = true, socialOnlineStatusEnabled = true),
        game: GameEntity? = this.game,
        privateGames: PrivateGameMarks = PrivateGameMarks(igdbIds = setOf(OTHER_GAME)),
        canHideRooms: Boolean = true
    ) = netplayVisibility(prefs, game, privateGames, canHideRooms)

    @Test
    fun `a game friends can see is shown, whatever the server can hide`() {
        assertEquals(NetplayVisibility.SHOWN, visibility(canHideRooms = true))
        assertEquals(NetplayVisibility.SHOWN, visibility(canHideRooms = false))
        assertEquals(NetplayVisibility.SHOWN, visibility(game = game.copy(igdbId = null)))
        assertEquals(NetplayVisibility.SHOWN, visibility(game = null))
    }

    @Test
    fun `a private game is hidden, or revealed when the server can't hide it`() {
        val marked = PrivateGameMarks(igdbIds = setOf(GAME))
        assertEquals(NetplayVisibility.HIDDEN, visibility(privateGames = marked))
        assertEquals(NetplayVisibility.REVEALED, visibility(privateGames = marked, canHideRooms = false))
    }

    @Test
    fun `a private game without an IGDB id is hidden too`() {
        val unmatched = game.copy(igdbId = null, raId = 228L)
        val marked = PrivateGameMarks(raGameIds = setOf(228L), coversAllIds = true)

        assertEquals(NetplayVisibility.HIDDEN, visibility(game = unmatched, privateGames = marked))
        assertEquals(
            NetplayVisibility.REVEALED,
            visibility(game = unmatched, privateGames = marked, canHideRooms = false)
        )
    }

    @Test
    fun `someone who doesn't share what they play stays hidden`() {
        val notShared = SyncPreferences(socialShowNowPlaying = false, socialOnlineStatusEnabled = true)
        assertEquals(NetplayVisibility.HIDDEN, visibility(notShared))
        assertEquals(NetplayVisibility.REVEALED, visibility(notShared, canHideRooms = false))
    }

    @Test
    fun `someone who doesn't show that they are online stays hidden`() {
        val offline = SyncPreferences(socialShowNowPlaying = true, socialOnlineStatusEnabled = false)
        assertEquals(NetplayVisibility.HIDDEN, visibility(offline))
        assertEquals(NetplayVisibility.REVEALED, visibility(offline, canHideRooms = false))
    }

    @Test
    fun `a session friends wouldn't normally see is by invite only`() {
        val size = NetplaySizeChoice(players = 2, spectators = 4, mostPlayers = 4)
        val sizeRows = listOf(ModeRow.PLAYERS, ModeRow.SPECTATORS)
        assertEquals(listOf(ModeRow.OPEN, ModeRow.PRIVATE, ModeRow.INVITE) + sizeRows, rowsFor(size))
        for (visibility in listOf(NetplayVisibility.HIDDEN, NetplayVisibility.REVEALED)) {
            assertEquals(listOf(ModeRow.INVITE) + sizeRows, rowsFor(size.copy(visibility = visibility)))
        }
    }

    @Test
    fun `the size rows show only what can be changed`() {
        assertEquals(listOf(ModeRow.OPEN, ModeRow.PRIVATE, ModeRow.INVITE), rowsFor(null))
        val solo = NetplaySizeChoice(players = 1, spectators = 1, mostPlayers = 1)
        assertEquals(listOf(ModeRow.OPEN, ModeRow.PRIVATE, ModeRow.INVITE, ModeRow.SPECTATORS), rowsFor(solo))
    }

    private companion object {
        const val GAME = 7
        const val OTHER_GAME = 8
    }
}
