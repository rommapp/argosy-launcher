package com.nendo.argosy.data.emulator.background

import com.nendo.argosy.data.emulator.ActiveSession
import com.nendo.argosy.data.emulator.EmulatorRegistry
import com.nendo.argosy.data.streaming.StreamSessionManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

class GamesByPackageTest {

    private val emulator = "org.citra.emu"

    private val staleRecord = BackgroundGame(
        emulatorPackage = emulator,
        gameId = 1L,
        variantFileId = null,
        pid = 500,
        endedAtMillis = 10L
    )

    private fun session(emulatorPackage: String, gameId: Long = 2L, variantFileId: Long? = 9L) = ActiveSession(
        gameId = gameId,
        startTime = Instant.EPOCH,
        emulatorPackage = emulatorPackage,
        variantFileId = variantFileId
    )

    private fun processes(vararg packages: Pair<String, Int>) =
        packages.associate { (name, pid) -> name to ProcessStat(pid = pid, rssKb = 0L, elapsedMs = 0L) }

    @Test
    fun `the live session overrides a stale record for the same package`() {
        val games = gamesByPackage(
            liveRecords = mapOf(emulator to staleRecord),
            session = session(emulator),
            processes = processes(emulator to 600)
        )

        assertEquals(
            BackgroundGame(emulatorPackage = emulator, gameId = 2L, variantFileId = 9L, pid = 600, endedAtMillis = 0L),
            games[emulator]
        )
        assertEquals(1, games.size)
    }

    @Test
    fun `a built-in session adds no entry`() {
        val games = gamesByPackage(
            liveRecords = emptyMap(),
            session = session(EmulatorRegistry.BUILTIN_PACKAGE),
            processes = processes(EmulatorRegistry.BUILTIN_PACKAGE to 700)
        )

        assertTrue(games.isEmpty())
    }

    @Test
    fun `a stream session adds no entry`() {
        val games = gamesByPackage(
            liveRecords = emptyMap(),
            session = session(StreamSessionManager.STREAM_PACKAGE),
            processes = processes(StreamSessionManager.STREAM_PACKAGE to 800)
        )

        assertTrue(games.isEmpty())
    }

    @Test
    fun `a session whose emulator has no process adds no entry`() {
        val games = gamesByPackage(
            liveRecords = emptyMap(),
            session = session(emulator),
            processes = processes("org.ppsspp.ppsspp" to 900)
        )

        assertTrue(games.isEmpty())
    }

    @Test
    fun `records stand when no session is active`() {
        val records = mapOf(emulator to staleRecord)

        assertEquals(records, gamesByPackage(records, session = null, processes = processes(emulator to 500)))
    }
}
