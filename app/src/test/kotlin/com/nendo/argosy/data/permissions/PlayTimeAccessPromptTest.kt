package com.nendo.argosy.data.permissions

import com.nendo.argosy.data.emulator.ActiveSession
import com.nendo.argosy.data.emulator.LaunchProgressTracker
import com.nendo.argosy.data.emulator.PlaySessionTracker
import com.nendo.argosy.data.preferences.AppPreferencesRepository
import com.nendo.argosy.domain.model.ArgosyPermission
import com.nendo.argosy.domain.model.PermissionAvailability
import com.nendo.argosy.domain.model.PermissionSheetKind
import com.nendo.argosy.domain.model.PermissionSheetRequest
import com.nendo.argosy.domain.model.PermissionSnapshot
import com.nendo.argosy.domain.model.SetupFacts
import com.nendo.argosy.domain.model.SetupItem
import com.nendo.argosy.domain.model.SetupState
import com.nendo.argosy.domain.setup.SetupRouter
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class PlayTimeAccessPromptTest {

    private var told = false
    private var setupFacts = SetupFacts(
        libraryLocal = true, allFilesAccess = true, usageAccess = false, usageAccessGrantable = true,
        usageAccessDeclined = true, notifications = true, romFolderPresent = true, romFolderConfirmed = true, flowFinished = true
    )
    private var access = PermissionAvailability.MISSING
    private val launching = MutableStateFlow(false)
    private val playing = MutableStateFlow<ActiveSession?>(null)

    private val registry: PermissionRegistry = mockk {
        every { availabilityOf(ArgosyPermission.USAGE_ACCESS) } answers { access }
        every { snapshot(any()) } returns PermissionSnapshot()
    }
    private val sheets = PermissionSheetController(registry)
    private val prompt = PlayTimeAccessPrompt(
        registry = registry,
        sheets = sheets,
        appPreferences = mockk<AppPreferencesRepository> {
            coEvery { wasPlayTimeAccessTold() } answers { told }
            coEvery { markPlayTimeAccessTold() } answers { told = true }
        },
        setupState = { mockk { every { needsSetup } answers { flowOf(SetupRouter.needsSetup(setupFacts)) } } },
        tracker = mockk<PlaySessionTracker> {
            every { activeSession } returns playing
            every { sessionEnding } returns MutableStateFlow(false)
            every { pendingSessionConflict } returns MutableStateFlow(null)
        },
        launchProgress = mockk<LaunchProgressTracker> { every { launchLive } returns launching }
    )

    private suspend fun shownSheet(): PermissionSheetRequest = withContext(Dispatchers.Default) {
        withTimeout(5_000) { sheets.request.first { it != null }!! }
    }

    @Test
    fun `the sheet offers usage access once and never again`() = runTest {
        sheets.attachHost()
        val offer = launch { prompt.offerOnce() }
        advanceTimeBy(2_000)

        assertEquals(PermissionSheetRequest(PermissionSheetKind.PLAY_TIME, listOf(ArgosyPermission.USAGE_ACCESS)), shownSheet())
        sheets.answer(false)
        offer.join()

        assertTrue(told)
        prompt.offerOnce()
        assertNull(sheets.request.value)
    }

    @Test
    fun `nothing is offered where Android has no screen for it, or once it's allowed`() = runTest {
        sheets.attachHost()
        for (state in listOf(PermissionAvailability.UNAVAILABLE, PermissionAvailability.GRANTED)) {
            access = state
            prompt.offerOnce()
        }

        assertNull(sheets.request.value)
        assertFalse(told)
    }

    @Test
    fun `somebody who set Argosy up long ago and never chose hears of it, from setup or from the sheet`() = runTest {
        sheets.attachHost()
        setupFacts = setupFacts.copy(usageAccessDeclined = false)
        assertTrue(SetupRouter.needsSetup(setupFacts))
        assertEquals(SetupState.Incomplete(SetupItem.USAGE_ACCESS), SetupRouter.derive(setupFacts))
        prompt.offerOnce()
        assertNull(sheets.request.value)
        assertFalse(told)

        setupFacts = setupFacts.copy(usageAccess = true)
        val offer = launch { prompt.offerOnce() }
        advanceTimeBy(2_000)
        assertEquals(PermissionSheetKind.PLAY_TIME, shownSheet().kind)
        sheets.answer(false)
        offer.join()
    }

    @Test
    fun `the sheet waits for Argosy to be in front with no game starting`() = runTest {
        launching.value = true
        val offer = launch { prompt.offerOnce() }
        advanceTimeBy(60_000)
        assertNull(sheets.request.value)

        sheets.attachHost()
        advanceTimeBy(60_000)
        assertNull(sheets.request.value)
        assertFalse(told)

        launching.value = false
        advanceTimeBy(2_000)
        assertEquals(PermissionSheetKind.PLAY_TIME, shownSheet().kind)
        sheets.answer(true)
        offer.join()
    }

    @Test
    fun `a sheet that is already up is left alone`() = runTest {
        sheets.attachHost()
        val launchSheet = PermissionSheetRequest(PermissionSheetKind.BEFORE_LAUNCH, listOf(ArgosyPermission.USAGE_ACCESS))
        val launchAnswer = launch { assertTrue(sheets.show(launchSheet)) }
        testScheduler.runCurrent()
        assertEquals(launchSheet, shownSheet())

        assertFalse(sheets.showIfFree(PermissionSheetRequest(PermissionSheetKind.PLAY_TIME, emptyList())) { told = true })

        assertEquals(launchSheet, sheets.request.value)
        assertFalse(told)
        sheets.answer(true)
        launchAnswer.join()
    }
}
