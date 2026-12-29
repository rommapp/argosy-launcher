package com.nendo.argosy.libretro

import android.app.ApplicationExitInfo
import com.nendo.argosy.data.emulator.EmulatorRegistry
import com.nendo.argosy.data.preferences.PersistedSession
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.Instant

class CoreCrashDetectorTest {

    private val session = PersistedSession(7, EmulatorRegistry.BUILTIN_PACKAGE, Instant.ofEpochMilli(1_000), coreName = "mgba", isHardcore = false)
    private val crash = ProcessExit(ApplicationExitInfo.REASON_CRASH_NATIVE, status = 11, timestamp = 2_000)

    private fun killedBy(signal: Int) = ProcessExit(ApplicationExitInfo.REASON_SIGNALED, signal, timestamp = 2_000)

    @Test
    fun `a core that crashed is named`() {
        assertEquals("mgba", coreCrashIn(session, listOf(crash))?.coreId)
        assertEquals("mgba", coreCrashIn(session, listOf(killedBy(signal = 6)))?.coreId)
    }

    @Test
    fun `an app that was killed from outside isn't a core that crashed`() {
        assertNull(coreCrashIn(session, listOf(killedBy(signal = 9))))
        assertEquals(crash.timestamp, coreCrashIn(session, listOf(killedBy(signal = 9), crash))?.exitTimestamp)
    }

    @Test
    fun `a link match never blames the core the player uses alone`() =
        assertNull(coreCrashIn(session.copy(isLinkMatch = true), listOf(crash)))

    @Test
    fun `a crash from before the session doesn't count`() =
        assertNull(coreCrashIn(session.copy(startTime = Instant.ofEpochMilli(3_000)), listOf(crash)))
}
