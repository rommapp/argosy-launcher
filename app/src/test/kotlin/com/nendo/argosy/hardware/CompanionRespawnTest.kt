package com.nendo.argosy.hardware

import com.nendo.argosy.util.ProcessUptime
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class CompanionRespawnTest {
    private val inside = ProcessUptime.VERDICT_GRACE_MS - 1
    private val after = ProcessUptime.VERDICT_GRACE_MS

    @Test
    fun `a persisted session waits at create whatever usage stats would say`() {
        assertEquals(RespawnAction.WAIT, CompanionRespawn.atCreate(hasSession = true, gameOnUncoveredDisplay = false))
    }

    @Test
    fun `no session recovers at create`() {
        assertEquals(RespawnAction.RECOVER, CompanionRespawn.atCreate(hasSession = false, gameOnUncoveredDisplay = false))
    }

    @Test
    fun `a session whose game sits on a display recovery does not cover recovers at create`() {
        assertEquals(RespawnAction.RECOVER, CompanionRespawn.atCreate(hasSession = true, gameOnUncoveredDisplay = true))
    }

    @Test
    fun `a manager appearing while waiting is attached without a recovery`() = runTest {
        var probed = false
        val action = CompanionRespawn.afterPoll(
            managerExists = true,
            hasSession = true,
            gameOnUncoveredDisplay = false,
            msSinceProcessStart = after
        ) { probed = true; false }

        assertEquals(RespawnAction.ATTACH, action)
        assertFalse(probed)
    }

    @Test
    fun `a session that has ended recovers without probing`() = runTest {
        var probed = false
        val action = CompanionRespawn.afterPoll(
            managerExists = false,
            hasSession = false,
            gameOnUncoveredDisplay = false,
            msSinceProcessStart = inside
        ) { probed = true; true }

        assertEquals(RespawnAction.RECOVER, action)
        assertFalse(probed)
    }

    @Test
    fun `an emulator reported gone inside the grace keeps waiting`() = runTest {
        assertEquals(RespawnAction.WAIT, poll(onScreen = false, msSinceStart = 0L))
        assertEquals(RespawnAction.WAIT, poll(onScreen = false, msSinceStart = inside))
    }

    @Test
    fun `an emulator reported gone after the grace recovers`() = runTest {
        assertEquals(RespawnAction.RECOVER, poll(onScreen = false, msSinceStart = after))
    }

    @Test
    fun `an emulator on screen or an unanswered probe keeps waiting after the grace`() = runTest {
        assertEquals(RespawnAction.WAIT, poll(onScreen = true, msSinceStart = after))
        assertEquals(RespawnAction.WAIT, poll(onScreen = null, msSinceStart = after))
    }

    private suspend fun poll(onScreen: Boolean?, msSinceStart: Long): RespawnAction =
        CompanionRespawn.afterPoll(
            managerExists = false,
            hasSession = true,
            gameOnUncoveredDisplay = false,
            msSinceProcessStart = msSinceStart
        ) { onScreen }
}
