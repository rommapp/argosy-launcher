package com.nendo.argosy.data.social

import com.nendo.argosy.R
import com.nendo.argosy.core.notification.NotificationManager
import com.nendo.argosy.core.notification.NotificationText
import com.nendo.argosy.data.local.dao.GameDao
import com.nendo.argosy.data.local.entity.GameEntity
import com.nendo.argosy.data.model.GameSource
import com.nendo.argosy.data.preferences.SyncPreferencesRepository
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.CopyOnWriteArrayList

class PrivateGamesTest {

    private val android = GameEntity(
        id = 1L,
        platformId = 1L,
        platformSlug = "android",
        title = "Android Game",
        sortTitle = "android game",
        localPath = null,
        rommId = null,
        igdbId = null,
        packageName = PACKAGE,
        source = GameSource.ANDROID_APP
    )
    private val matched = android.copy(
        id = 2L,
        platformSlug = "snes",
        title = "Matched Game",
        packageName = null,
        igdbId = 1070L,
        raId = 228L,
        source = GameSource.ROMM_SYNCED
    )
    private val steam = matched.copy(id = 3L, title = "Steam Game", steamAppId = 620L)

    private val library = CopyOnWriteArrayList<GameEntity>()
    private val stored = MutableStateFlow(PrivateGameMarks())
    private val sent = CopyOnWriteArrayList<JSONObject>()

    private val service = ArgosSocialService(mockk(relaxed = true), mockk(relaxed = true)).apply {
        carryThrough { sent += JSONObject(it) }
    }
    private val preferences = mockk<SyncPreferencesRepository> {
        every { privateGameMarks() } returns stored
        coEvery { setPrivateGameMarks(any()) } answers { stored.value = firstArg() }
    }
    private val gameDao = mockk<GameDao> {
        coEvery { getWithAnyId(any(), any(), any(), any()) } answers { library.toList() }
    }
    private val notices = mockk<NotificationManager>(relaxed = true)
    private val games = PrivateGames(service, preferences, PrivateGameFinder(gameDao, preferences), notices)

    private fun start(marks: PrivateGameMarks = PrivateGameMarks()) {
        stored.value = marks
        games.start()
        settle()
        assertEquals(marks, games.marks.value)
        signIn()
    }

    private fun signIn() = service.handleMessageForTest("""{"type":"auth_success"}""")

    private fun oldServerLists(igdb: String = "") =
        service.handleMessageForTest("""{"type":"hidden_games","payload":{"igdb_game_ids":[$igdb]}}""")

    private fun serverLists(igdb: String = "", steam: String = "", packages: String = "", ra: String = "") =
        service.handleMessageForTest(
            """{"type":"hidden_games","payload":{"igdb_game_ids":[$igdb],"steam_app_ids":[$steam],
                "android_packages":[$packages],"ra_game_ids":[$ra]}}"""
        )

    private fun serverRefuses(request: String, ids: String) = service.handleMessageForTest(
        """{"type":"error","payload":{"code":"db_error","message":"no","request":"$request",$ids}}"""
    )

    private fun toggle(game: GameEntity) = games.toggle(SocialGameKey.of(game), game.title)

    private fun changes(type: String) = sent.filter { it.getString("type") == type }.map { it.getJSONObject("payload") }

    private fun JSONObject.fields(): Set<String> = keys().asSequence().toSet()

    private fun eventually(isMet: () -> Boolean) {
        val deadline = System.currentTimeMillis() + TIMEOUT_MS
        while (!isMet() && System.currentTimeMillis() < deadline) Thread.sleep(POLL_MS)
        assertTrue(isMet())
    }

    private fun settle() = Thread.sleep(SETTLE_MS)

    private fun verifyTold(message: Int, times: Int = 1) = verify(timeout = TIMEOUT_MS, exactly = times) {
        notices.show(
            any(), NotificationText.Res(message), any(), any(), any(), any(), any(), any(), any(), any()
        )
    }

    private fun verifyNothingTold() = verify(exactly = 0) {
        notices.show(any(), any(), any(), any(), any(), any(), any(), any(), any(), any())
    }

    @Test
    fun `an old server gets the ids it knows and the game is Private at once`() {
        start()
        oldServerLists()

        assertTrue(toggle(steam))

        assertTrue(games.marks.value.isPrivate(steam))
        assertEquals(setOf("igdb_game_id", "steam_app_id"), changes("hide_game").single().fields())
        assertTrue(toggle(steam))
        assertFalse(games.marks.value.isPrivate(steam))
        assertEquals(setOf("igdb_game_id", "steam_app_id"), changes("unhide_game").single().fields())
    }

    @Test
    fun `an old server is never asked about a game without an IGDB id, or asked again about any`() {
        library += listOf(android, matched)
        start()
        oldServerLists("1070")
        eventually { games.marks.value.isPrivate(matched) }
        settle()

        assertFalse(toggle(android))
        assertTrue(changes("hide_game").isEmpty())
        verifyNothingTold()
    }

    @Test
    fun `a game without an IGDB id is Private once the server lists it`() {
        start()
        serverLists()
        eventually { games.marks.value.coversAllIds }

        assertTrue(toggle(android))

        val request = changes("hide_game").single()
        assertEquals(setOf("android_package", "game_title"), request.fields())
        assertEquals(PACKAGE, request.getString("android_package"))
        assertFalse(games.marks.value.isPrivate(android))

        serverLists(packages = "\"$PACKAGE\"")
        eventually { games.marks.value.isPrivate(android) }
        eventually { stored.value.isPrivate(android) }
    }

    @Test
    fun `a new server gets every id of a game with an IGDB id, which is Private at once`() {
        start()
        serverLists()
        eventually { games.marks.value.coversAllIds }

        assertTrue(toggle(steam))

        assertTrue(games.marks.value.isPrivate(steam))
        assertEquals(
            setOf("igdb_game_id", "steam_app_id", "ra_game_id", "game_title"),
            changes("hide_game").single().fields()
        )
    }

    @Test
    fun `a refusal leaves the game visible and tells the player`() {
        start()
        serverLists()
        eventually { games.marks.value.coversAllIds }

        toggle(android)
        serverRefuses("hide_game", """"android_package":"$PACKAGE"""")

        verifyTold(R.string.notif_private_game_error_hide)
        assertFalse(games.marks.value.isPrivate(android))
    }

    @Test
    fun `a refusal takes back a change that was shown at once`() {
        start()
        serverLists(igdb = "1070", ra = "228")
        eventually { games.marks.value.isPrivate(matched) }

        toggle(matched)
        assertFalse(games.marks.value.isPrivate(matched))
        serverRefuses("unhide_game", """"igdb_game_id":1070,"ra_game_id":228""")

        verifyTold(R.string.notif_private_game_error_show)
        assertTrue(games.marks.value.isPrivate(matched))
        eventually { stored.value.isPrivate(matched) }
    }

    @Test
    fun `a change that can't be sent tells the player and changes nothing`() {
        start(PrivateGameMarks(coversAllIds = true))
        service.onCarrierConnected(false)

        assertFalse(toggle(matched))

        assertFalse(games.marks.value.isPrivate(matched))
        verifyTold(R.string.notif_private_game_error_hide)
    }

    @Test
    fun `a connection lost before the server answers tells the player`() {
        start(PrivateGameMarks(coversAllIds = true))
        settle()
        toggle(android)

        service.onCarrierConnected(false)

        verifyTold(R.string.notif_private_game_error_hide)
        assertFalse(games.marks.value.isPrivate(android))
    }

    @Test
    fun `a Private game missing an id is sent again once per connection`() {
        library += matched
        start(PrivateGameMarks(igdbIds = setOf(1070), coversAllIds = true))
        settle()
        assertTrue(changes("hide_game").isEmpty())

        serverLists(igdb = "1070")
        eventually { changes("hide_game").size == 1 }
        assertEquals(setOf("igdb_game_id", "ra_game_id", "game_title"), changes("hide_game").single().fields())

        serverLists(igdb = "1070")
        settle()
        assertEquals(1, changes("hide_game").size)

        signIn()
        settle()
        assertEquals(1, changes("hide_game").size)
        serverLists(igdb = "1070")
        eventually { changes("hide_game").size == 2 }
    }

    @Test
    fun `a game made visible on another device is not hidden again`() {
        library += matched
        start(PrivateGameMarks(igdbIds = setOf(1070), coversAllIds = true))

        serverLists()
        eventually { !games.marks.value.isPrivate(matched) }
        settle()

        assertTrue(changes("hide_game").isEmpty())
    }

    @Test
    fun `a game just made visible here is not hidden again by an older answer`() {
        library += matched
        start(PrivateGameMarks(igdbIds = setOf(1070), coversAllIds = true))

        toggle(matched)
        serverLists(igdb = "1070")
        settle()

        assertEquals(1, changes("unhide_game").size)
        assertTrue(changes("hide_game").isEmpty())
        assertFalse(games.marks.value.isPrivate(matched))
    }

    @Test
    fun `a repeat that would hide a visible game with the same id is not sent`() {
        val visible = matched.copy(id = 9L, title = "Other Version", raId = 5L)
        library += listOf(matched, visible)
        start()

        serverLists(ra = "228")
        eventually { games.marks.value.isPrivate(matched) }
        settle()

        assertTrue(changes("hide_game").isEmpty())
    }

    @Test
    fun `a refused repeat keeps the game Private and says nothing`() {
        library += matched
        start()
        serverLists(igdb = "1070")
        eventually { changes("hide_game").size == 1 }

        serverRefuses("hide_game", """"igdb_game_id":1070,"ra_game_id":228""")
        settle()

        assertTrue(games.marks.value.isPrivate(matched))
        verifyNothingTold()
    }

    @Test
    fun `another account's marks replace the ones shown`() {
        start(PrivateGameMarks(igdbIds = setOf(1070)))
        stored.value = PrivateGameMarks(igdbIds = setOf(5))

        runBlocking { games.load() }

        assertFalse(games.marks.value.isPrivate(matched))
    }

    @Test
    fun `a refusal about a Private game is no error for anyone else`() {
        serverRefuses("hide_game", """"igdb_game_id":1070""")

        val received = runBlocking { withTimeout(TIMEOUT_MS) { service.incomingMessages.first() } }

        assertEquals(
            ArgosSocialService.IncomingMessage.PrivateGameRefused(
                PrivateGameChange(SocialGameKey(igdbId = 1070), isHide = true)
            ),
            received
        )
    }

    private companion object {
        const val PACKAGE = "com.example.game"
        const val TIMEOUT_MS = 5_000L
        const val SETTLE_MS = 300L
        const val POLL_MS = 10L
    }
}
