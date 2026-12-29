package com.nendo.argosy.libretro.slot

import com.nendo.argosy.DualScreenManagerHolder
import com.nendo.argosy.data.emulator.ActiveSession
import com.nendo.argosy.data.emulator.EmulatorRegistry
import com.nendo.argosy.data.emulator.PlaySessionTracker
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Before
import org.junit.Test
import java.time.Instant

class SessionEndOwnershipTest {

    private val session = MutableStateFlow<ActiveSession?>(null)
    private val tracker = mockk<PlaySessionTracker>(relaxed = true) {
        every { activeSession } returns session
    }
    private val link = LocalGameSessionLink(
        tracker = tracker,
        tuning = mockk(relaxed = true),
        scope = mockk(relaxed = true),
        calls = ResumedGameCalls(onGuideKey = {}, onNotice = {}, onOverlay = {}),
        resumeOverlay = { mockk() },
        padSessions = { mockk() }
    )

    @Before
    fun setUp() {
        DualScreenManagerHolder.instance = null
    }

    private fun playing(variantFileId: Long?, emulatorPackage: String = EmulatorRegistry.BUILTIN_PACKAGE) {
        session.value = ActiveSession(
            gameId = GAME, startTime = Instant.EPOCH, emulatorPackage = emulatorPackage, variantFileId = variantFileId
        )
    }

    private fun verifyEnded(times: Int) = verify(exactly = times) { tracker.endSessionInBackground(any(), any()) }

    @Test
    fun `closing one version leaves the session of another alone`() {
        playing(variantFileId = null)
        link.endSessionIfOwned(GAME, FRENCH, skipSaveSync = false)
        playing(variantFileId = FRENCH)
        link.endSessionIfOwned(GAME, null, skipSaveSync = false)
        link.endSessionIfOwned(GAME, GERMAN, skipSaveSync = false)

        verifyEnded(times = 0)
    }

    @Test
    fun `closing the version being played ends its session`() {
        playing(variantFileId = FRENCH)
        link.endSessionIfOwned(GAME, FRENCH, skipSaveSync = false)
        playing(variantFileId = null)
        link.endSessionIfOwned(GAME, null, skipSaveSync = false)

        verifyEnded(times = 2)
    }

    @Test
    fun `another game or another emulator is left alone`() {
        playing(variantFileId = null)
        link.endSessionIfOwned(GAME + 1, null, skipSaveSync = false)
        playing(variantFileId = null, emulatorPackage = "com.retroarch")
        link.endSessionIfOwned(GAME, null, skipSaveSync = false)

        verifyEnded(times = 0)
    }

    @Test
    fun `a hardcore answer names the version it is for`() {
        link.updateHardcore(GAME, FRENCH, isHardcore = true)

        verify(exactly = 1) { tracker.updateSessionHardcore(GAME, FRENCH, true) }
    }

    private companion object {
        const val GAME = 5L
        const val FRENCH = 40L
        const val GERMAN = 41L
    }
}
