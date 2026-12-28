package com.nendo.argosy.libretro.linkplay

import android.content.Context
import com.nendo.argosy.data.emulator.ActiveSession
import com.nendo.argosy.data.netplay.SaveMoment
import com.nendo.argosy.data.repository.SaveCacheManager
import com.nendo.argosy.data.social.ArgosSocialService
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.time.Instant

class LinkMatchesTest {

    @get:Rule
    val temp = TemporaryFolder()

    private val messages = MutableSharedFlow<ArgosSocialService.SessionMessage>(extraBufferCapacity = 64)
    private val sent = MutableStateFlow<List<JSONObject>>(emptyList())
    private val scope = CoroutineScope(Dispatchers.Default)
    private val cache = mockk<SaveCacheManager>()
    private val runningGame = MutableStateFlow<ActiveSession?>(null)
    private lateinit var matches: LinkMatches

    @Before
    fun startApp() {
        coEvery { cache.keepBeforeOverwrite(any(), any(), any()) } returns SaveCacheManager.CacheResult.Duplicate(1, "hash")
        val context = mockk<Context> {
            every { filesDir } returns temp.root
            every { getSharedPreferences(any(), any()) } returns mockk(relaxed = true)
        }
        val social = mockk<ArgosSocialService> {
            every { sessionMessages } returns messages
            every { sendText(any()) } answers {
                sent.value += JSONObject(firstArg<String>())
                true
            }
        }
        matches = LinkMatches(
            context = context,
            saveCacheManager = { cache },
            saveVersionKeys = mockk(relaxed = true),
            saveFinalizer = { mockk(relaxed = true) },
            recoveryGate = mockk(relaxed = true),
            playSessions = { mockk(relaxed = true) { every { activeSession } returns runningGame } },
            runningGames = { mockk(relaxed = true) { coEvery { refresh() } returns emptyList() } },
            social = { social },
            doubts = mockk(relaxed = true) { coEvery { add(any(), any(), any()) } returns true },
            notifications = mockk(relaxed = true)
        )
    }

    @After
    fun tearDown() = scope.cancel()

    private suspend fun play(isHost: Boolean, frame: Long?): LinkMatchFolder {
        val live = File(temp.root, "own.srm").apply { writeText("before") }
        val with = LinkMatchPartner("room", 1, isHost, "ana-id", "Ana")
        val folder = matches.begin(LinkMatch(with, 7, null, "gpsp", live.path, startedAtMs = 5), live.readBytes())!!
        frame?.let {
            val moment = SaveMoment(it, checksum = 1, save = "after".toByteArray())
            if (isHost) folder.saves.decide(moment) else folder.saves.prepare(moment)
        }
        matches.finish(folder)
        return folder
    }

    private suspend fun hear(type: String, payload: String) {
        messages.subscriptionCount.first { it > 0 }
        messages.emit(ArgosSocialService.SessionMessage(type, JSONObject(payload), text = ""))
    }

    private suspend fun awaitGone(folder: LinkMatchFolder) = withTimeout(5_000) {
        while (folder.folder.exists()) delay(10)
    }

    @Test
    fun `the host always names a frame, also when nothing was saved`() = runBlocking {
        play(isHost = true, frame = null)
        val report = sent.value.single()
        assertEquals("netplay_link_saves", report.getString("type"))
        val payload = report.getJSONObject("payload")
        assertTrue(payload.has("frame") && payload.isNull("frame"))
        assertEquals("ana-id", payload.getString("guest_user_id"))
    }

    @Test
    fun `the host stops reporting once it has an answer or the room takes no more`() = runBlocking {
        scope.launch { matches.follow() }
        val answers = listOf(
            "netplay_link_saves_data" to """{"session_id": "room", "match": 1, "frame": 90, "is_final": true}""",
            "netplay_link_saves_data" to """{"session_id": "room", "match": 1, "frame": 30, "is_final": true}""",
            "error" to """{"code": "not_found", "request": "netplay_link_saves", "session_id": "room", "match": 1}""",
            "error" to """{"code": "result_limit_reached", "request": "netplay_link_saves", "session_id": "room", "match": 1}"""
        )
        for ((type, payload) in answers) {
            sent.value = emptyList()
            val folder = play(isHost = true, frame = 90)
            hear(type, payload)
            awaitGone(folder)
            assertEquals("after", File(temp.root, "own.srm").readText())
            matches.settleLeftovers()
            assertEquals(1, sent.value.size)
        }
    }

    private val passingErrors = listOf("internal_error", "rate_limited", "a_code_from_the_future", "")

    private suspend fun hearError(code: String, request: String, match: Int = 1) =
        hear("error", """{"code": "$code", "request": "$request", "session_id": "room", "match": $match}""")

    @Test
    fun `any other error leaves the host reporting after the next sign-in`() = runBlocking {
        scope.launch { matches.follow() }
        val folder = play(isHost = true, frame = 90)
        passingErrors.forEach { hearError(it, "netplay_link_saves") }
        hearError("result_limit_reached", "netplay_link_saves", match = 2)
        hearError("not_found", "get_netplay_link_saves")
        delay(200)
        assertTrue(folder.folder.exists())
        assertEquals("an error alone sends nothing", 1, sent.value.size)
        hear("netplay_status", "{}")
        withTimeout(5_000) { sent.first { it.size == 2 } }
        assertEquals(sent.value[0].toString(), sent.value[1].toString())
    }

    @Test
    fun `any other error leaves the guest asking after the next sign-in, and only not_found ends it`() = runBlocking {
        scope.launch { matches.follow() }
        val folder = play(isHost = false, frame = 90)
        (passingErrors + "result_limit_reached").forEach { hearError(it, "get_netplay_link_saves") }
        hearError("result_limit_reached", "netplay_link_saves")
        hearError("not_found", "netplay_link_saves")
        delay(200)
        assertTrue(folder.folder.exists())
        assertEquals("an error alone sends nothing", 1, sent.value.size)
        hear("netplay_status", "{}")
        withTimeout(5_000) { sent.first { it.size == 2 } }
        assertEquals("get_netplay_link_saves", sent.value[1].getString("type"))
        hearError("not_found", "get_netplay_link_saves")
        awaitGone(folder)
        assertEquals("before", File(temp.root, "own.srm").readText())
    }

    private val own get() = File(temp.root, "own.srm").readText()

    private suspend fun hearAnswer(frame: Long?, isFinal: Boolean) =
        hear("netplay_link_saves_data", """{"session_id": "room", "match": 1, "frame": $frame, "guest_user_id": null, "is_final": $isFinal}""")

    @Test
    fun `an answer that isn't final changes nothing after the final one`() = runBlocking {
        for ((frame, expected) in listOf(90L to "after", null to "before")) {
            val following = scope.launch { matches.follow() }
            val folder = play(isHost = false, frame = 90)
            hearAnswer(frame, isFinal = true)
            hearAnswer(null, isFinal = false)
            awaitGone(folder)
            delay(100)
            assertEquals(expected, own)
            following.cancelAndJoin()
        }
    }

    @Test
    fun `a final answer heard while the game runs holds through a crossing one, a restart and no answer`() = runBlocking {
        val before = scope.launch { matches.follow() }
        val folder = play(isHost = false, frame = 90)
        runningGame.value = ActiveSession(gameId = 7, startTime = Instant.EPOCH, emulatorPackage = "emulator")
        hearAnswer(90, isFinal = true)
        hearAnswer(null, isFinal = false)
        withTimeout(5_000) { while (folder.hostWord == null) delay(10) }
        assertEquals("a running game keeps its save", "before", own)

        before.cancelAndJoin()
        startApp()
        scope.launch { matches.follow() }
        hearAnswer(null, isFinal = false)
        hearError("not_found", "get_netplay_link_saves")
        delay(200)
        assertEquals("before", own)
        assertEquals(90L, folder.hostWord?.frame)

        val asked = sent.value.size
        runningGame.value = null
        awaitGone(folder)
        assertEquals("after", own)
        assertEquals("nothing is left to ask", asked, sent.value.size)
    }

    @Test
    fun `a final answer heard before the match has closed here is used once it has`() = runBlocking {
        scope.launch { matches.follow() }
        val live = File(temp.root, "own.srm").apply { writeText("before") }
        val with = LinkMatchPartner("room", 1, isHost = false, "ana-id", "Ana")
        val folder = matches.begin(LinkMatch(with, 7, null, "gpsp", live.path, startedAtMs = 5), live.readBytes())!!
        folder.saves.prepare(SaveMoment(90, checksum = 1, save = "after".toByteArray()))
        hearAnswer(90, isFinal = true)
        withTimeout(5_000) { while (folder.hostWord == null) delay(10) }
        assertEquals("before", own)
        matches.finish(folder)
        matches.settleLeftovers()
        assertFalse(folder.folder.exists())
        assertEquals("after", own)
    }

    @Test
    fun `a guest in doubt gets the save the host's answer names, and no answer changes nothing`() = runBlocking {
        scope.launch { matches.follow() }
        val folder = play(isHost = false, frame = 90)
        assertEquals("get_netplay_link_saves", sent.value.single().getString("type"))
        hear("netplay_link_saves_data", """{"session_id": "room", "match": 1, "frame": null, "guest_user_id": null, "is_final": false}""")
        hear("error", """{"code": "result_limit_reached", "request": "get_netplay_link_saves", "session_id": "room", "match": 1}""")
        delay(200)
        assertTrue(folder.folder.exists())
        assertEquals("before", File(temp.root, "own.srm").readText())
        hear("netplay_link_saves_data", """{"session_id": "room", "match": 1, "frame": 90, "is_final": true}""")
        awaitGone(folder)
        assertEquals("after", File(temp.root, "own.srm").readText())
        assertFalse(sent.value.any { it.getString("type") == "netplay_link_saves" })
    }
}
