package com.nendo.argosy.data.preferences

import android.content.Context
import android.content.SharedPreferences
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class StaleForegroundFlagTest {
    private val processStart = 1_000_000L

    @Test
    fun `a foreground flag beside a session older than the process is stale`() {
        assertTrue(SessionStateStore.foregroundPredatesProcess(true, true, processStart - 1, processStart))
    }

    @Test
    fun `a session started by this process keeps its foreground flag`() {
        assertFalse(SessionStateStore.foregroundPredatesProcess(true, true, processStart, processStart))
        assertFalse(SessionStateStore.foregroundPredatesProcess(true, true, processStart + 1, processStart))
    }

    @Test
    fun `no session means nothing to clear`() {
        assertFalse(SessionStateStore.foregroundPredatesProcess(false, true, processStart - 1, processStart))
    }

    @Test
    fun `a flag already off is left alone`() {
        assertFalse(SessionStateStore.foregroundPredatesProcess(true, false, processStart - 1, processStart))
    }

    @Test
    fun `the store writes the flag off when it predates the process`() {
        val editor = mockk<SharedPreferences.Editor>(relaxed = true)
        every { editor.putBoolean(any(), any()) } returns editor
        val prefs = mockk<SharedPreferences>(relaxed = true) {
            every { getBoolean("has_session", false) } returns true
            every { getBoolean("argosy_foreground", false) } returns true
            every { getLong("session_start_time", 0) } returns processStart - 60_000L
            every { edit() } returns editor
        }
        val context = mockk<Context> { every { getSharedPreferences(any(), any()) } returns prefs }

        val cleared = SessionStateStore(context).clearForegroundFromEarlierProcess(processStart)

        assertTrue(cleared)
        verify(exactly = 1) { editor.putBoolean("argosy_foreground", false) }
        verify(exactly = 1) { editor.apply() }
    }

    @Test
    fun `the store leaves the flag on for a session this process started`() {
        val editor = mockk<SharedPreferences.Editor>(relaxed = true)
        val prefs = mockk<SharedPreferences>(relaxed = true) {
            every { getBoolean("has_session", false) } returns true
            every { getBoolean("argosy_foreground", false) } returns true
            every { getLong("session_start_time", 0) } returns processStart + 1L
            every { edit() } returns editor
        }
        val context = mockk<Context> { every { getSharedPreferences(any(), any()) } returns prefs }

        val cleared = SessionStateStore(context).clearForegroundFromEarlierProcess(processStart)

        assertFalse(cleared)
        verify(exactly = 0) { editor.putBoolean("argosy_foreground", any()) }
    }
}
