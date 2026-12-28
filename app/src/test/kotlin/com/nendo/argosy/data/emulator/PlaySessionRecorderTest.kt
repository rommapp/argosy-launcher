package com.nendo.argosy.data.emulator

import android.provider.Settings
import com.nendo.argosy.data.local.dao.PlaySessionDao
import com.nendo.argosy.data.local.entity.GameRunEntity
import com.nendo.argosy.data.local.entity.PlaySessionEntity
import com.nendo.argosy.data.preferences.SyncPreferences
import com.nendo.argosy.data.repository.GameUserOverlayWriter
import com.nendo.argosy.data.social.SocialRepository
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkStatic
import io.mockk.unmockkStatic
import io.mockk.verify
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import java.io.IOException
import java.time.Instant

class PlaySessionRecorderTest {

    private val rows = mutableListOf<PlaySessionEntity>()
    private val runs = mutableListOf<GameRunEntity>()
    private val dao: PlaySessionDao = mockk {
        coEvery { existsByGameAndStart(any(), any()) } answers { rows.any { it.gameId == firstArg<Long>() && it.startTime == secondArg() } }
        coEvery { insert(any()) } answers { rows += firstArg<PlaySessionEntity>(); rows.size.toLong() }
        coEvery { insertRun(any()) } answers { runs += firstArg<GameRunEntity>() }
    }
    private val overlay: GameUserOverlayWriter = mockk(relaxed = true)
    private val social: SocialRepository = mockk(relaxed = true)
    private val recapFacts: SessionRecapFactsRecorder = mockk(relaxed = true) {
        every { factsFor(any(), any(), any(), any()) } returns SessionRecapFacts(null, null, null)
    }

    private val recorder = PlaySessionRecorder(
        application = mockk(relaxed = true),
        gameDao = mockk { coEvery { getById(any()) } returns null },
        playSessionDao = dao,
        overlayWriter = overlay,
        gameUpdateBus = mockk(relaxed = true),
        syncPreferencesRepository = mockk { every { preferences } returns flowOf(SyncPreferences(rommUserId = OWNER)) },
        recapFactsRecorder = recapFacts,
        socialRepository = { social }
    )

    private val start = Instant.parse("2026-12-27T10:00:00Z")
    private val closed = Instant.parse("2026-12-27T20:00:00Z")
    private val session = FinishedSession(GAME_ID, "test.emulator", start, closed)
    private val wholeTime = PlayTime(totalMs = 36_000_000, activeMs = 3_600_000, measured = true)

    @Before
    fun setup() {
        mockkStatic(Settings.Secure::class)
        every { Settings.Secure.getString(any(), Settings.Secure.ANDROID_ID) } returns "device"
    }

    @After
    fun tearDown() = unmockkStatic(Settings.Secure::class)

    @Test
    fun `a measured session is stored with its time and sent on`() = runTest {
        assertEquals(SessionRecord.RECORDED, recorder.record(session, wholeTime))

        val row = rows.single()
        assertEquals(closed, row.endTime)
        assertEquals(3_600_000L, row.activePlayMs)
        assertEquals(32_400_000L, row.standbyMs)
        assertEquals(true, row.playTimeMeasured)
        assertEquals(emptyList<GameRunEntity>(), runs)
        coVerify(exactly = 1) { social.syncPlaySessions() }
    }

    @Test
    fun `a session without achievements is stored and sent on, and asks RetroAchievements nothing`() = runTest {
        recorder.record(session.copy(asksForAchievements = false), wholeTime)

        assertEquals(3_600_000L, rows.single().activePlayMs)
        coVerify(exactly = 1) { social.syncPlaySessions() }
        verify(exactly = 0) { recapFacts.onSessionRecorded(any(), any(), any(), any(), any(), any(), any()) }

        recorder.record(session.copy(gameId = GAME_ID + 1), wholeTime)
        verify(exactly = 1) { recapFacts.onSessionRecorded(any(), any(), any(), any(), any(), any(), any()) }
    }

    @Test
    fun `a session with no play time leaves no history and sends nothing, only that the game was open`() = runTest {
        assertEquals(SessionRecord.NOT_MEASURED, recorder.record(session, null))

        assertEquals(emptyList<PlaySessionEntity>(), rows)
        assertEquals(listOf(GameRunEntity(GAME_ID, start, closed, OWNER, "device", null, "unknown")), runs)
        coVerify(exactly = 0) { social.syncPlaySessions() }
    }

    @Test
    fun `a recovered session ends where its play did, and the game counts as open until it was closed`() = runTest {
        recorder.record(session, PlayTime(totalMs = 1_800_000, activeMs = 1_800_000, measured = false))

        assertEquals(start.plusSeconds(1_800), rows.single().endTime)
        assertEquals(false, rows.single().playTimeMeasured)
        assertEquals(closed, runs.single().endTime)
    }

    @Test
    fun `a session already stored isn't stored again`() = runTest {
        recorder.record(session, wholeTime)

        assertEquals(SessionRecord.ALREADY_RECORDED, recorder.record(session, null))
        assertEquals(1, rows.size)
        assertEquals(emptyList<GameRunEntity>(), runs)
    }

    @Test
    fun `a database that fails doesn't stop the session end`() = runTest {
        coEvery { dao.insert(any()) } throws IOException("disk full")

        assertEquals(SessionRecord.FAILED, recorder.record(session, wholeTime))
    }

    @Test
    fun `play time adds up in whole minutes`() = runTest {
        recorder.addPlayTime(GAME_ID, 29_999)
        coVerify(exactly = 0) { overlay.addPlayTime(any(), any()) }

        recorder.addPlayTime(GAME_ID, 90_000)
        coVerify(exactly = 1) { overlay.addPlayTime(GAME_ID, 2) }
    }

    private companion object {
        const val GAME_ID = 7L
        const val OWNER = 3L
    }
}
