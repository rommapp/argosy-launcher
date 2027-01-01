package com.nendo.argosy

import com.nendo.argosy.core.event.AchievementUpdateBus
import com.nendo.argosy.data.emulator.BackgroundGrace
import com.nendo.argosy.data.media.MediaPlaybackTracker
import com.nendo.argosy.data.preferences.DisplayPreferences
import com.nendo.argosy.data.preferences.DisplayRoleOverride
import com.nendo.argosy.data.preferences.UserPreferences
import com.nendo.argosy.domain.model.DockPlacement
import com.nendo.argosy.domain.model.PresentationStat
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import io.mockk.slot
import io.mockk.verify
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class DualScreenManagerRoleSwapTest {

    private val testDispatcher = StandardTestDispatcher()
    private val testScope = TestScope(testDispatcher)

    private lateinit var sessionStateStore: com.nendo.argosy.data.preferences.SessionStateStore
    private lateinit var preferencesRepository:
        com.nendo.argosy.data.preferences.UserPreferencesRepository
    private lateinit var displayPreferencesRepository:
        com.nendo.argosy.data.preferences.DisplayPreferencesRepository
    private lateinit var syncPreferencesRepository:
        com.nendo.argosy.data.preferences.SyncPreferencesRepository
    private lateinit var appPreferencesRepository:
        com.nendo.argosy.data.preferences.AppPreferencesRepository
    private lateinit var sessionPreferencesRepository:
        com.nendo.argosy.data.preferences.SessionPreferencesRepository
    private lateinit var manager: DualScreenManager
    private lateinit var appContext: android.content.Context
    private lateinit var hostContext: android.content.Context
    private var keyguardLocked = false

    @Before
    fun setup() {
        Dispatchers.setMain(testDispatcher)
        sessionStateStore = mockk(relaxed = true)
        preferencesRepository = mockk(relaxed = true) {
            every { userPreferences } returns kotlinx.coroutines.flow.emptyFlow()
        }
        displayPreferencesRepository = mockk(relaxed = true) {
            every { preferences } returns kotlinx.coroutines.flow.emptyFlow()
        }
        syncPreferencesRepository = mockk(relaxed = true) {
            every { preferences } returns kotlinx.coroutines.flow.emptyFlow()
        }
        appPreferencesRepository = mockk(relaxed = true) {
            every { preferences } returns kotlinx.coroutines.flow.emptyFlow()
        }
        sessionPreferencesRepository = mockk(relaxed = true)
        every { sessionStateStore.hasActiveSession() } returns false
        appContext = mockk(relaxed = true) {
            every { getSystemService(android.app.KeyguardManager::class.java) } returns
                mockk {
                    every { isKeyguardLocked } answers {
                        this@DualScreenManagerRoleSwapTest.keyguardLocked
                    }
                }
            every { getSystemService(android.hardware.display.DisplayManager::class.java) } returns
                mockk(relaxed = true)
            every { getSystemService(android.os.PowerManager::class.java) } returns
                mockk(relaxed = true)
        }
        hostContext = mockk(relaxed = true) {
            every { applicationContext } returns appContext
        }
        manager = newManager(scope = testScope.backgroundScope)
    }

    @After
    fun tearDown() {
        testScope.backgroundScope.cancel()
        testScope.cancel()
        testScope.testScheduler.runCurrent()
        io.mockk.unmockkAll()
        Dispatchers.resetMain()
    }

    @Test
    fun `screen numbers keep mirrored HDMI free of independent badge windows`() {
        io.mockk.mockkConstructor(com.nendo.argosy.hardware.DisplayBadgeOverlay::class)
        val overlayNumbers = slot<Map<Int, Int>>()
        every {
            anyConstructed<com.nendo.argosy.hardware.DisplayBadgeOverlay>().show(
                capture(overlayNumbers), any()
            )
        } returns Unit
        val screens = listOf(TOP_SCREEN, LOWER_SCREEN.copy(key = "tv", builtIn = false))
        manager = newManager(attachedScreens = { screens })

        manager.showScreenNumbers()

        assertEquals(mapOf(TOP_SCREEN.displayId to 1), overlayNumbers.captured)
        assertEquals(screens.associate { it.displayId to it.number }, manager.screenNumbers.value)
    }

    @Test
    fun `screen numbers retain separate display badges in dual-screen mode`() {
        io.mockk.mockkConstructor(com.nendo.argosy.hardware.DisplayBadgeOverlay::class)
        val overlayNumbers = slot<Map<Int, Int>>()
        every {
            anyConstructed<com.nendo.argosy.hardware.DisplayBadgeOverlay>().show(
                capture(overlayNumbers), any()
            )
        } returns Unit
        val screens = listOf(TOP_SCREEN, LOWER_SCREEN.copy(key = "tv", builtIn = false))
        val helper = mockk<com.nendo.argosy.util.DisplayAffinityHelper>(relaxed = true) {
            every { hasSecondaryDisplay } returns true
        }
        manager = newManager(displayAffinityHelper = helper, attachedScreens = { screens })

        manager.showScreenNumbers(com.nendo.argosy.hardware.DisplayBadgeSize.SMALL)

        assertEquals(screens.associate { it.displayId to it.number }, overlayNumbers.captured)
    }

    @Test
    fun `screen numbers retain separate display badges in desktop mode`() {
        io.mockk.mockkConstructor(com.nendo.argosy.hardware.DisplayBadgeOverlay::class)
        val overlayNumbers = slot<Map<Int, Int>>()
        every {
            anyConstructed<com.nendo.argosy.hardware.DisplayBadgeOverlay>().show(
                capture(overlayNumbers), any()
            )
        } returns Unit
        val screens = listOf(TOP_SCREEN, LOWER_SCREEN.copy(key = "tv", builtIn = false))
        val helper = mockk<com.nendo.argosy.util.DisplayAffinityHelper>(relaxed = true) {
            every { isDesktopMode } returns true
        }
        manager = newManager(displayAffinityHelper = helper, attachedScreens = { screens })

        manager.showScreenNumbers()

        assertEquals(screens.associate { it.displayId to it.number }, overlayNumbers.captured)
    }

    @Test
    fun `screen numbers keep all built-in badges when dual-screen mode is off`() {
        io.mockk.mockkConstructor(com.nendo.argosy.hardware.DisplayBadgeOverlay::class)
        val overlayNumbers = slot<Map<Int, Int>>()
        every {
            anyConstructed<com.nendo.argosy.hardware.DisplayBadgeOverlay>().show(
                capture(overlayNumbers), any()
            )
        } returns Unit
        val screens = listOf(TOP_SCREEN, LOWER_SCREEN)
        manager = newManager(attachedScreens = { screens })

        manager.showScreenNumbers()

        assertEquals(screens.associate { it.displayId to it.number }, overlayNumbers.captured)
    }

    @Test
    fun `setup host rendered in content has no duplicate overlay while other built-in badges remain`() {
        io.mockk.mockkConstructor(com.nendo.argosy.hardware.DisplayBadgeOverlay::class)
        val overlayNumbers = slot<Map<Int, Int>>()
        every {
            anyConstructed<com.nendo.argosy.hardware.DisplayBadgeOverlay>().show(
                capture(overlayNumbers), any()
            )
        } returns Unit
        val screens = listOf(TOP_SCREEN, LOWER_SCREEN)
        manager = newManager(attachedScreens = { screens })

        manager.showScreenNumbers(inContentDisplayId = TOP_SCREEN.displayId)

        assertEquals(mapOf(LOWER_SCREEN.displayId to LOWER_SCREEN.number), overlayNumbers.captured)
        assertEquals(screens.associate { it.displayId to it.number }, manager.screenNumbers.value)
    }

    @Test
    fun `rebinding after activity destruction resumes presentation preference updates`() {
        val preferences = MutableStateFlow(UserPreferences())
        every { preferencesRepository.userPreferences } returns preferences
        manager = newManager(scope = testScope)
        testScope.testScheduler.runCurrent()
        val initial = preferences.value
        assertEquals(initial.display.presentationStyle, manager.presentationStyle.value)
        assertEquals(initial.display.presentationBackgroundBlur, manager.presentationBackgroundBlur.value)

        testScope.cancel()
        val hidden = initial.copy(
            display = initial.display.copy(
                presentationStyle = initial.display.presentationStyle.copy(hiddenStats = PresentationStat.entries.toSet()),
                presentationBackgroundBlur = 80,
                homeArtBlur = 20
            )
        )
        preferences.value = hidden
        testScope.testScheduler.runCurrent()
        assertEquals(initial.display.presentationStyle, manager.presentationStyle.value)
        assertEquals(initial.display.presentationBackgroundBlur, manager.presentationBackgroundBlur.value)

        val replacementScope = TestScope(testDispatcher)
        try {
            manager.rebind(mockk(relaxed = true), replacementScope)
            testScope.testScheduler.runCurrent()
            assertTrue(replacementScope.isActive)
            assertEquals(hidden.display.presentationStyle, manager.presentationStyle.value)
            assertEquals(80, manager.presentationBackgroundBlur.value)

            val shown = initial.copy(display = initial.display.copy(presentationBackgroundBlur = 0, homeArtBlur = 60))
            preferences.value = shown
            testScope.testScheduler.runCurrent()
            assertEquals(shown.display.presentationStyle, manager.presentationStyle.value)
            assertEquals(0, manager.presentationBackgroundBlur.value)
        } finally {
            replacementScope.cancel()
            testScope.testScheduler.runCurrent()
        }
    }

    @Test
    fun `session started while the bound activity scope is cancelled still loads the companion state`() {
        val game = mockk<com.nendo.argosy.data.local.entity.GameEntity>(relaxed = true) {
            every { title } returns "Recreated"
        }
        val gameDao = mockk<com.nendo.argosy.data.local.dao.GameDao>(relaxed = true) {
            io.mockk.coEvery { getById(GAME_ID) } returns game
        }
        val activityScope = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.SupervisorJob() + testDispatcher)
        manager = newManager(scope = activityScope, gameDao = gameDao)
        testScope.testScheduler.runCurrent()
        activityScope.cancel()

        manager.onSessionChanged(GAME_ID)
        awaitCompanionLoaded()

        assertTrue(manager.swappedCompanionState.value.isLoaded)
        assertEquals(GAME_ID, manager.swappedCompanionState.value.gameId)
        assertTrue(manager.presentationSlot.value is com.nendo.argosy.ui.dualscreen.PresentationSlot.InGame)
    }

    @Test
    fun `a session on hold shows the launcher on the companion and the game again once it returns`() {
        val away = MutableStateFlow(false)
        val tracker = mockk<com.nendo.argosy.data.emulator.PlaySessionTracker>(relaxed = true) {
            every { gameAway } returns away
        }
        manager = newManager(playSessionTracker = tracker)
        manager.onSessionChanged(GAME_ID)
        awaitCompanionLoaded()
        assertTrue(manager.presentationSlot.value is com.nendo.argosy.ui.dualscreen.PresentationSlot.InGame)

        away.value = true
        testScope.testScheduler.runCurrent()
        assertFalse(manager.presentationSlot.value is com.nendo.argosy.ui.dualscreen.PresentationSlot.InGame)

        away.value = false
        testScope.testScheduler.runCurrent()
        assertTrue(manager.presentationSlot.value is com.nendo.argosy.ui.dualscreen.PresentationSlot.InGame)
    }

    @Test
    fun `a session whose game row is missing still releases the companion hold`() {
        val gameDao = mockk<com.nendo.argosy.data.local.dao.GameDao>(relaxed = true) {
            io.mockk.coEvery { getById(GAME_ID) } returns null
        }
        manager = newManager(gameDao = gameDao)

        manager.onSessionChanged(GAME_ID)
        awaitCompanionLoaded()

        assertTrue(manager.swappedCompanionState.value.isLoaded)
        assertEquals(GAME_ID, manager.swappedCompanionState.value.gameId)
        assertEquals("", manager.swappedCompanionState.value.title)
        assertTrue(manager.presentationSlot.value is com.nendo.argosy.ui.dualscreen.PresentationSlot.InGame)
    }

    @Test
    fun `a session whose art lookup throws still releases the companion hold`() {
        val game = mockk<com.nendo.argosy.data.local.entity.GameEntity>(relaxed = true) {
            every { title } returns "Artless"
        }
        val gameDao = mockk<com.nendo.argosy.data.local.dao.GameDao>(relaxed = true) {
            io.mockk.coEvery { getById(GAME_ID) } returns game
        }
        val imageCacheManager = mockk<com.nendo.argosy.data.cache.ImageCacheManager>(relaxed = true) {
            io.mockk.coEvery { loadArt(GAME_ID) } throws IllegalStateException("art store unreadable")
        }
        manager = newManager(gameDao = gameDao, imageCacheManager = imageCacheManager)

        manager.onSessionChanged(GAME_ID)
        awaitCompanionLoaded()

        assertTrue(manager.swappedCompanionState.value.isLoaded)
        assertEquals("Artless", manager.swappedCompanionState.value.title)
        assertEquals(null, manager.swappedCompanionState.value.coverPath)
        assertTrue(manager.presentationSlot.value is com.nendo.argosy.ui.dualscreen.PresentationSlot.InGame)
    }

    @Test
    fun `a load finishing after its session ended does not publish the ended game`() {
        val release = java.util.concurrent.CountDownLatch(1)
        val game = mockk<com.nendo.argosy.data.local.entity.GameEntity>(relaxed = true) {
            every { title } returns "Ended"
        }
        val gameDao = mockk<com.nendo.argosy.data.local.dao.GameDao>(relaxed = true) {
            io.mockk.coEvery { getById(GAME_ID) } coAnswers {
                release.await(COMPANION_LOAD_WAIT_MS, java.util.concurrent.TimeUnit.MILLISECONDS)
                game
            }
        }
        manager = newManager(gameDao = gameDao)

        try {
            manager.onSessionChanged(GAME_ID)
            testScope.testScheduler.runCurrent()
            manager.onSessionChanged(0L)
            testScope.testScheduler.runCurrent()
        } finally {
            release.countDown()
        }
        Thread.sleep(LATE_LOAD_WINDOW_MS)
        testScope.testScheduler.runCurrent()

        assertEquals(com.nendo.argosy.hardware.CompanionInGameState(), manager.swappedCompanionState.value)
        assertTrue(manager.presentationSlot.value !is com.nendo.argosy.ui.dualscreen.PresentationSlot.InGame)
    }

    @Test
    fun `a swap flips the live arrangement even when the stored override disagrees`() {
        manager.setRolesSwapped(false)
        every { sessionStateStore.getDisplayRoleOverride() } returns "SWAPPED"

        manager.swapRoles()

        assertTrue(
            "swapRoles must derive the next arrangement from the live value, not the override",
            manager.isRolesSwapped.value
        )
    }

    @Test
    fun `a swap records the override that matches the arrangement it produced`() {
        manager.setRolesSwapped(false)
        every { sessionStateStore.getDisplayRoleOverride() } returns "AUTO"

        manager.swapRoles()

        val stored = slot<String>()
        verify { sessionStateStore.setDisplayRoleOverride(capture(stored)) }
        assertEquals(DisplayRoleOverride.SWAPPED.name, stored.captured)
        assertTrue(manager.isRolesSwapped.value)
    }

    @Test
    fun `a swap is refused while a session is running`() {
        manager.setRolesSwapped(false)
        every { sessionStateStore.hasActiveSession() } returns true

        manager.swapRoles()

        assertEquals(false, manager.isRolesSwapped.value)
    }

    @Test
    fun `a layout giving the top screen primary swaps the roles under an auto override`() {
        thorWithLayout(primary = TOP_SCREEN, override = DisplayRoleOverride.AUTO)

        manager.rederiveRolesFromLayout()
        testScope.testScheduler.advanceUntilIdle()

        assertTrue(manager.isRolesSwapped.value)
        verify { sessionStateStore.setRolesSwapped(true) }
        verify(exactly = 0) { sessionStateStore.setDisplayRoleOverride(any()) }
    }

    @Test
    fun `a layout giving the top screen primary swaps the roles under a standard override, which follows it`() {
        thorWithLayout(primary = TOP_SCREEN, override = DisplayRoleOverride.STANDARD)

        manager.rederiveRolesFromLayout()
        testScope.testScheduler.advanceUntilIdle()

        assertTrue(manager.isRolesSwapped.value)
        verify { sessionStateStore.setRolesSwapped(true) }
        verify { sessionStateStore.setDisplayRoleOverride(DisplayRoleOverride.SWAPPED.name) }
    }

    @Test
    fun `a layout giving the lower screen primary unswaps the roles under a swapped override, which follows it`() {
        thorWithLayout(primary = LOWER_SCREEN, override = DisplayRoleOverride.SWAPPED)
        manager.setRolesSwapped(true)

        manager.rederiveRolesFromLayout()
        testScope.testScheduler.advanceUntilIdle()

        assertEquals(false, manager.isRolesSwapped.value)
        verify { sessionStateStore.setRolesSwapped(false) }
        verify { sessionStateStore.setDisplayRoleOverride(DisplayRoleOverride.STANDARD.name) }
    }

    @Test
    fun `a layout already matching the live arrangement commits nothing`() {
        thorWithLayout(primary = TOP_SCREEN, override = DisplayRoleOverride.AUTO)
        manager.setRolesSwapped(true)

        manager.rederiveRolesFromLayout()
        testScope.testScheduler.advanceUntilIdle()

        assertTrue(manager.isRolesSwapped.value)
        verify(exactly = 0) { sessionStateStore.setRolesSwapped(any()) }
    }

    @Test
    fun `re-deriving waits while a session is active`() {
        thorWithLayout(primary = TOP_SCREEN, override = DisplayRoleOverride.AUTO)
        every { sessionStateStore.hasActiveSession() } returns true

        manager.rederiveRolesFromLayout()
        testScope.testScheduler.advanceUntilIdle()

        assertEquals(false, manager.isRolesSwapped.value)
    }

    @Test
    fun `a layout the running game could not follow applies when the session ends`() {
        thorWithLayout(primary = TOP_SCREEN, override = DisplayRoleOverride.AUTO)
        var sessionActive = true
        every { sessionStateStore.hasActiveSession() } answers { sessionActive }

        manager.setPrimaryDisplayId(TOP_SCREEN.displayId)
        testScope.testScheduler.advanceUntilIdle()
        assertEquals(false, manager.isRolesSwapped.value)

        sessionActive = false
        manager.onSessionChanged(-1L)
        testScope.testScheduler.advanceUntilIdle()

        assertTrue(manager.isRolesSwapped.value)
        verify { sessionStateStore.setRolesSwapped(true) }
    }

    @Test
    fun `the lower panel dropping out leaves the control role where it was`() {
        var screens = listOf(TOP_SCREEN, LOWER_SCREEN)
        thorWithLayout(primary = LOWER_SCREEN, override = DisplayRoleOverride.STANDARD, attached = { screens })
        manager.applyStoredScreenLayout()
        testScope.testScheduler.runCurrent()
        assertTrue(manager.hasPresentationScreen.value)

        screens = listOf(TOP_SCREEN)
        manager.applyStoredScreenLayout()
        manager.rederiveRolesFromLayout()
        testScope.testScheduler.runCurrent()

        assertFalse(manager.hasPresentationScreen.value)
        assertFalse(manager.isRolesSwapped.value)
        verify(exactly = 0) { sessionStateStore.setRolesSwapped(any()) }
        verify(exactly = 0) { sessionStateStore.setDisplayRoleOverride(any()) }
    }

    @Test
    fun `a device with one panel of its own still gives it the control role`() {
        var screens = listOf(TOP_SCREEN, EXTERNAL_SCREEN)
        thorWithLayout(primary = LOWER_SCREEN, override = DisplayRoleOverride.AUTO, attached = { screens })
        manager.applyStoredScreenLayout()
        testScope.testScheduler.advanceUntilIdle()
        manager.setRolesSwapped(false)

        screens = listOf(TOP_SCREEN)
        manager.applyStoredScreenLayout()
        testScope.testScheduler.advanceUntilIdle()

        assertTrue(manager.isRolesSwapped.value)
    }

    @Test
    fun `the companion starting after the lower panel came late puts the control role back`() {
        var screens = listOf(TOP_SCREEN)
        thorWithLayout(primary = LOWER_SCREEN, override = DisplayRoleOverride.AUTO, attached = { screens })
        manager.applyStoredScreenLayout()
        testScope.testScheduler.advanceUntilIdle()
        assertTrue(manager.isRolesSwapped.value)

        screens = listOf(TOP_SCREEN, LOWER_SCREEN)
        manager.onCompanionResumed()
        testScope.testScheduler.advanceUntilIdle()

        assertFalse(manager.isRolesSwapped.value)
        assertTrue(manager.hasPresentationScreen.value)
    }

    @Test
    fun `the companion resuming with the same screens leaves a fresh swap alone`() {
        thorWithLayout(primary = LOWER_SCREEN, override = DisplayRoleOverride.AUTO)
        manager.applyStoredScreenLayout()
        testScope.testScheduler.runCurrent()
        assertTrue(manager.hasPresentationScreen.value)

        manager.swapRoles()
        manager.onCompanionResumed()
        testScope.testScheduler.runCurrent()

        assertTrue(manager.isRolesSwapped.value)
    }

    @Test
    fun `waking before the second screen is lit never puts its dock on the control screen, and the menu follows the light`() {
        var isLit = true
        val listener = slot<android.hardware.display.DisplayManager.DisplayListener>()
        val helper = mockk<com.nendo.argosy.util.DisplayAffinityHelper>(relaxed = true) {
            every { hasSecondaryDisplay } answers { isLit }
            every { hasPhysicalSecondaryDisplay } answers { isLit }
            every { getRoleDisplayIds(any()) } answers {
                (TOP_SCREEN.displayId to LOWER_SCREEN.displayId).takeIf { isLit }
            }
            every { registerDisplayListener(capture(listener), any()) } returns Unit
        }
        thorWithLayout(primary = TOP_SCREEN, override = DisplayRoleOverride.AUTO, helper = helper, pinnedToPresentation = true)
        manager.registerReceivers()
        manager.applyStoredScreenLayout()
        manager.onCompanionResumed()
        testScope.testScheduler.runCurrent()
        assertEquals(DockPlacement.PRESENTATION, manager.dockPlacement.value)
        assertTrue(manager.navigationMenuOnPresentation.value)

        val placements = mutableListOf<DockPlacement>()
        testScope.backgroundScope.launch { manager.dockPlacement.collect { placements += it } }
        isLit = false
        manager.onCompanionStopped(LOWER_SCREEN.displayId, finishing = false, recreating = false)
        testScope.testScheduler.runCurrent()
        manager.onCompanionResumed()
        testScope.testScheduler.runCurrent()
        assertFalse(manager.navigationMenuOnPresentation.value)

        isLit = true
        listener.captured.onDisplayChanged(LOWER_SCREEN.displayId)
        testScope.testScheduler.runCurrent()

        assertEquals(listOf(DockPlacement.PRESENTATION, DockPlacement.HIDDEN, DockPlacement.PRESENTATION), placements)
        assertTrue(manager.navigationMenuOnPresentation.value)
    }

    @Test
    fun `a layout read that finishes late uses the screens attached by then`() {
        var screens = listOf(TOP_SCREEN)
        thorWithLayout(primary = LOWER_SCREEN, override = DisplayRoleOverride.AUTO, attached = { screens })
        val stored = displayPreferencesRepository.preferences
        val loaded = kotlinx.coroutines.CompletableDeferred<Unit>()
        every { displayPreferencesRepository.preferences } returns kotlinx.coroutines.flow.flow {
            loaded.await()
            stored.collect { emit(it) }
        }

        manager.applyStoredScreenLayout()
        testScope.testScheduler.runCurrent()
        screens = listOf(TOP_SCREEN, LOWER_SCREEN)
        loaded.complete(Unit)
        testScope.testScheduler.runCurrent()

        assertFalse(manager.isRolesSwapped.value)
        assertTrue(manager.hasPresentationScreen.value)
    }

    @Test
    fun `a virtual display coming and going during a session leaves roles, override and session alone`() {
        val (listener, tracker) = sessionOnLowerScreen(screens = { listOf(TOP_SCREEN, LOWER_SCREEN) })

        listener.onDisplayAdded(VIRTUAL_DISPLAY)
        listener.onDisplayChanged(VIRTUAL_DISPLAY)
        listener.onDisplayRemoved(VIRTUAL_DISPLAY)
        testScope.testScheduler.advanceUntilIdle()

        assertTrue(manager.isRolesSwapped.value)
        assertEquals(LOWER_SCREEN.displayId, manager.emulatorDisplayId)
        verify(exactly = 0) { sessionStateStore.setRolesSwapped(any()) }
        verify(exactly = 0) { sessionStateStore.setDisplayRoleOverride(any()) }
        verify(exactly = 0) { sessionStateStore.clearSession() }
        verify(exactly = 0) { tracker.endSessionInBackground(any(), any()) }
    }

    @Test
    fun `a screen removed during a session still reaches the session teardown`() {
        var screens = listOf(TOP_SCREEN, LOWER_SCREEN)
        val (listener, tracker) = sessionOnLowerScreen(screens = { screens })

        screens = listOf(TOP_SCREEN)
        listener.onDisplayRemoved(LOWER_SCREEN.displayId)
        testScope.testScheduler.advanceUntilIdle()

        verify(exactly = 1) { tracker.endSessionInBackground(any(), any()) }
    }

    @Test
    fun `a launcher focus gain while the launch is live leaves the session running`() {
        val launch = launcherFocusedDuringLaunch(liveAtStart = true)

        manager.onLauncherWindowFocused(launch.activity)
        testScope.testScheduler.runCurrent()

        verify(exactly = 0) { launch.sessionEnd.endClosedSession() }
        verify(exactly = 0) { sessionStateStore.clearSession() }
    }

    @Test
    fun `the launch clearing while the launcher still holds focus ends the session once`() {
        val launch = launcherFocusedDuringLaunch(liveAtStart = true)
        manager.onLauncherWindowFocused(launch.activity)
        testScope.testScheduler.runCurrent()
        verify(exactly = 0) { launch.sessionEnd.endClosedSession() }

        launch.live.value = false
        testScope.testScheduler.runCurrent()

        verify(exactly = 1) { launch.sessionEnd.endClosedSession() }
        verify(exactly = 1) { sessionStateStore.clearSession() }
    }

    @Test
    fun `a launcher focus gain with no launch live ends the session whose game is gone`() {
        val launch = launcherFocusedDuringLaunch(liveAtStart = false)

        manager.onLauncherWindowFocused(launch.activity)
        testScope.testScheduler.runCurrent()

        verify(exactly = 1) { launch.sessionEnd.endClosedSession() }
        verify(exactly = 1) { sessionStateStore.clearSession() }
    }

    @Test
    fun `a launcher focus over an external game ends the session after the short return wait`() {
        val launch = launcherFocusedDuringLaunch(liveAtStart = false, dualScreen = true)
        every { launch.sessionEnd.holdsWhileAway(any()) } returns true
        val onExpired = slot<suspend () -> Unit>()
        every { launch.sessionTracker.holdWhileAway(any(), capture(onExpired)) } returns Unit

        manager.onLauncherWindowFocused(launch.activity)
        testScope.testScheduler.runCurrent()

        verify(exactly = 1) {
            launch.sessionTracker.holdWhileAway(BackgroundGrace.RETURN_TO_LAUNCHER_MS, any())
        }
        verify(exactly = 0) { launch.sessionEnd.endClosedSession() }
        verify(exactly = 0) { sessionStateStore.clearSession() }

        testScope.backgroundScope.launch { onExpired.captured() }
        testScope.testScheduler.runCurrent()

        verify(exactly = 1) { launch.sessionEnd.endClosedSession() }
        verify(exactly = 1) { sessionStateStore.clearSession() }
    }

    @Test
    fun `a launcher focus over a game that does not wait ends the session at once`() {
        val launch = launcherFocusedDuringLaunch(liveAtStart = false, dualScreen = false)
        every { launch.sessionEnd.holdsWhileAway(any()) } returns false

        manager.onLauncherWindowFocused(launch.activity)
        testScope.testScheduler.runCurrent()

        verify(exactly = 0) { launch.sessionTracker.holdWhileAway(any(), any()) }
        verify(exactly = 1) { launch.sessionEnd.endClosedSession() }
        verify(exactly = 1) { sessionStateStore.clearSession() }
    }

    @Test
    fun `a launch going live while a focus check settles leaves the new session running`() {
        val launch = launcherFocusedDuringLaunch(liveAtStart = false, emulatorOnScreen = listOf(true, false))

        manager.onLauncherWindowFocused(launch.activity)
        testScope.testScheduler.runCurrent()
        launch.live.value = true
        testScope.testScheduler.advanceTimeBy(EMULATOR_SETTLE_MS)
        testScope.testScheduler.runCurrent()

        verify(exactly = 0) { launch.sessionEnd.endClosedSession() }
        verify(exactly = 0) { sessionStateStore.clearSession() }
    }

    @Test
    fun `a focus check that settles with no launch going live ends the session once`() {
        val launch = launcherFocusedDuringLaunch(liveAtStart = false, emulatorOnScreen = listOf(true, false))

        manager.onLauncherWindowFocused(launch.activity)
        testScope.testScheduler.runCurrent()
        testScope.testScheduler.advanceTimeBy(EMULATOR_SETTLE_MS)
        testScope.testScheduler.runCurrent()

        verify(exactly = 1) { launch.sessionEnd.endClosedSession() }
        verify(exactly = 1) { sessionStateStore.clearSession() }
    }

    @Test
    fun `a focus loss queued behind the launch clearing is applied before the re-check reads focus`() {
        val fixture = launcherFocusedDuringLaunch(liveAtStart = true)
        manager.onLauncherWindowFocused(fixture.activity)
        testScope.testScheduler.runCurrent()

        fixture.live.value = false
        testScope.backgroundScope.launch { fixture.focused.value = false }
        testScope.testScheduler.runCurrent()

        verify(exactly = 0) { fixture.sessionEnd.endClosedSession() }
        verify(exactly = 0) { sessionStateStore.clearSession() }
    }

    @Test
    fun `the launch clearing after the launcher lost focus leaves the session running`() {
        val launch = launcherFocusedDuringLaunch(liveAtStart = true)
        manager.onLauncherWindowFocused(launch.activity)
        testScope.testScheduler.runCurrent()
        launch.focused.value = false

        launch.live.value = false
        testScope.testScheduler.runCurrent()

        verify(exactly = 0) { launch.sessionEnd.endClosedSession() }
    }

    @Test
    fun `the launch clearing re-asks the game display's launcher after the other display took focus`() {
        val launch = launcherFocusedDuringLaunch(liveAtStart = true)
        manager.emulatorDisplayId = PRIMARY_DISPLAY
        val companion = launcherOn(PRESENTATION_DISPLAY)
        manager.onLauncherWindowFocused(launch.activity)
        manager.onLauncherWindowFocused(companion)
        testScope.testScheduler.runCurrent()

        launch.live.value = false
        testScope.testScheduler.runCurrent()

        verify(exactly = 1) { launch.sessionEnd.endClosedSession() }
        verify(exactly = 1) { sessionStateStore.clearSession() }
    }

    @Test
    fun `the launch clearing with only the other display's launcher focused leaves the session running`() {
        val launch = launcherFocusedDuringLaunch(liveAtStart = true)
        manager.emulatorDisplayId = PRIMARY_DISPLAY
        manager.onLauncherWindowFocused(launcherOn(PRESENTATION_DISPLAY))
        testScope.testScheduler.runCurrent()

        launch.live.value = false
        testScope.testScheduler.runCurrent()

        verify(exactly = 0) { launch.sessionEnd.endClosedSession() }
    }

    @Test
    fun `a rebind with no launch live does not re-run the focus rule`() {
        val launch = launcherFocusedDuringLaunch(liveAtStart = false, emulatorOnScreen = listOf(true, true, false))
        manager.onLauncherWindowFocused(launch.activity)
        testScope.testScheduler.runCurrent()
        testScope.testScheduler.advanceTimeBy(EMULATOR_SETTLE_MS)
        testScope.testScheduler.runCurrent()

        val replacementScope = TestScope(testDispatcher)
        try {
            manager.rebind(mockk(relaxed = true), replacementScope.backgroundScope)
            testScope.testScheduler.runCurrent()

            verify(exactly = 0) { launch.sessionEnd.endClosedSession() }
        } finally {
            replacementScope.cancel()
            testScope.testScheduler.runCurrent()
        }
    }

    @Test
    fun `a launch clearing after a rebind still re-asks the focused launcher`() {
        val launch = launcherFocusedDuringLaunch(liveAtStart = true)
        manager.onLauncherWindowFocused(launch.activity)
        testScope.testScheduler.runCurrent()

        val replacementScope = TestScope(testDispatcher)
        try {
            manager.rebind(mockk(relaxed = true), replacementScope.backgroundScope)
            testScope.testScheduler.runCurrent()
            launch.live.value = false
            testScope.testScheduler.runCurrent()

            verify(exactly = 1) { launch.sessionEnd.endClosedSession() }
        } finally {
            replacementScope.cancel()
            testScope.testScheduler.runCurrent()
        }
    }

    @Test
    fun `a role override chosen just before the activity is destroyed is still written to preferences`() {
        every { sessionStateStore.getDisplayRoleOverride() } returns DisplayRoleOverride.STANDARD.name
        manager = newManager(scope = testScope.backgroundScope)
        val activityScope = bindToActivityScope()

        manager.applyDisplayRoleOverride(DisplayRoleOverride.STANDARD)
        activityScope.cancel()
        testScope.testScheduler.runCurrent()

        io.mockk.coVerify(exactly = 1) {
            displayPreferencesRepository.setDisplayRoleOverride(DisplayRoleOverride.STANDARD)
        }
    }

    @Test
    fun `a role override chosen right after a swap is refused and stores nothing`() {
        manager.setRolesSwapped(false)
        manager.swapRoles()
        assertTrue(manager.isRolesSwapped.value)
        io.mockk.clearMocks(sessionStateStore, answers = false)

        assertEquals(false, manager.applyDisplayRoleOverride(DisplayRoleOverride.STANDARD))

        assertTrue(manager.isRolesSwapped.value)
        verify(exactly = 0) { sessionStateStore.setDisplayRoleOverride(any()) }
    }

    @Test
    fun `a swap right after a role override that swapped is refused`() {
        manager.setRolesSwapped(false)
        every { sessionStateStore.getDisplayRoleOverride() } returns DisplayRoleOverride.SWAPPED.name

        assertTrue(manager.applyDisplayRoleOverride(DisplayRoleOverride.SWAPPED))
        manager.swapRoles()

        assertTrue(manager.isRolesSwapped.value)
    }

    @Test
    fun `pinning an app to the companion just before the activity is destroyed still toggles the pin`() {
        val appShortcutActions = mockk<com.nendo.argosy.ui.screens.common.AppShortcutActions>(relaxed = true)
        manager = newManager(scope = testScope.backgroundScope, appShortcutActions = appShortcutActions)
        val activityScope = bindToActivityScope()

        manager.runAppMenuRow(
            APP_PACKAGE,
            com.nendo.argosy.ui.components.AppMenuRow.Action(
                com.nendo.argosy.ui.components.AppContextMenuItem.TOGGLE_SECONDARY_HOME
            ),
            onScreen = mockk()
        )
        activityScope.cancel()
        testScope.testScheduler.runCurrent()

        io.mockk.coVerify(exactly = 1) { appShortcutActions.togglePinned(APP_PACKAGE) }
    }

    @Test
    fun `opening an app on a chosen screen just before the activity is destroyed still records that screen`() {
        val appsRepository = mockk<com.nendo.argosy.data.repository.AppsRepository>(relaxed = true)
        manager = newManager(scope = testScope.backgroundScope, appsRepository = appsRepository)
        val activityScope = bindToActivityScope()

        manager.runAppMenuRow(
            APP_PACKAGE,
            com.nendo.argosy.ui.components.AppMenuRow.OpenOnScreen(
                LOWER_SCREEN.displayId,
                LOWER_SCREEN.number,
                LOWER_SCREEN.key
            ),
            onScreen = mockk()
        )
        activityScope.cancel()
        testScope.testScheduler.runCurrent()

        io.mockk.coVerify(exactly = 1) {
            appPreferencesRepository.setAppDisplayTarget(APP_PACKAGE, LOWER_SCREEN.key)
        }
    }

    @Test
    fun `a session ended just before the activity is destroyed still stops the external emulator`() {
        val endedSession = com.nendo.argosy.data.emulator.ActiveSession(
            gameId = GAME_ID,
            startTime = java.time.Instant.EPOCH,
            emulatorPackage = EXTERNAL_EMULATOR
        )
        val sessionTracker = mockk<com.nendo.argosy.data.emulator.PlaySessionTracker>(relaxed = true) {
            every { activeSession } returns MutableStateFlow(endedSession)
        }
        val sessionEnd = mockk<com.nendo.argosy.ui.screens.common.SessionEndCoordinator>(relaxed = true) {
            io.mockk.coEvery { stopsAfterLeavingScreen(EXTERNAL_EMULATOR) } returns true
        }
        every { sessionStateStore.getEmulatorPackage() } returns EXTERNAL_EMULATOR
        manager = newManager(
            scope = testScope.backgroundScope,
            playSessionTracker = sessionTracker,
            sessionEndCoordinator = sessionEnd
        )
        manager.setDualScreenDevice(true)
        val activityScope = bindToActivityScope()

        manager.endSessionAfterEmulatorLeft()
        activityScope.cancel()
        testScope.testScheduler.runCurrent()

        io.mockk.coVerify(exactly = 1) { sessionEnd.stopBackgroundEmulator(EXTERNAL_EMULATOR) }
    }

    @Test
    fun `an emulator kept alive between sessions is not stopped after leaving its screen`() {
        val sessionTracker = mockk<com.nendo.argosy.data.emulator.PlaySessionTracker>(relaxed = true) {
            every { activeSession } returns MutableStateFlow(null)
        }
        val sessionEnd = mockk<com.nendo.argosy.ui.screens.common.SessionEndCoordinator>(relaxed = true) {
            io.mockk.coEvery { stopsAfterLeavingScreen(EXTERNAL_EMULATOR) } returns false
        }
        every { sessionStateStore.getEmulatorPackage() } returns EXTERNAL_EMULATOR
        every { sessionStateStore.hasActiveSession() } returns false
        manager = newManager(
            scope = testScope.backgroundScope,
            playSessionTracker = sessionTracker,
            sessionEndCoordinator = sessionEnd
        )
        manager.setDualScreenDevice(true)
        val activityScope = bindToActivityScope()

        manager.endSessionAfterEmulatorLeft()
        testScope.testScheduler.advanceUntilIdle()
        activityScope.cancel()

        io.mockk.coVerify(exactly = 0) { sessionEnd.stopBackgroundEmulator(any()) }
    }

    private fun bindToActivityScope(): kotlinx.coroutines.CoroutineScope {
        val activityScope = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.SupervisorJob() + testDispatcher)
        manager.rebind(mockk(relaxed = true), activityScope)
        testScope.testScheduler.runCurrent()
        return activityScope
    }

    private fun launcherOn(displayId: Int): android.app.Activity =
        mockk(relaxed = true) {
            every { window.decorView.display.displayId } returns displayId
            every { hasWindowFocus() } returns true
        }

    private class LaunchFocusFixture(
        val activity: android.app.Activity,
        val focused: MutableStateFlow<Boolean>,
        val live: MutableStateFlow<Boolean>,
        val sessionEnd: com.nendo.argosy.ui.screens.common.SessionEndCoordinator,
        val sessionTracker: com.nendo.argosy.data.emulator.PlaySessionTracker
    )

    private fun launcherFocusedDuringLaunch(
        liveAtStart: Boolean,
        emulatorOnScreen: List<Boolean> = emptyList(),
        dualScreen: Boolean = true
    ): LaunchFocusFixture {
        val live = MutableStateFlow(liveAtStart)
        val permissionHelper = mockk<com.nendo.argosy.util.PermissionHelper>(relaxed = true)
        if (emulatorOnScreen.isNotEmpty()) {
            every { sessionStateStore.getEmulatorPackage() } returns EXTERNAL_EMULATOR
            every { permissionHelper.isPackageOnScreenOrRecent(any(), EXTERNAL_EMULATOR, any()) } returnsMany
                emulatorOnScreen
        } else {
            every { sessionStateStore.getEmulatorPackage() } returns null
        }
        val launchTracker = mockk<com.nendo.argosy.data.emulator.LaunchProgressTracker> {
            every { launchLive } returns live
        }
        val sessionTracker = mockk<com.nendo.argosy.data.emulator.PlaySessionTracker>(relaxed = true) {
            every { activeSession } returns MutableStateFlow(
                com.nendo.argosy.data.emulator.ActiveSession(
                    gameId = 1L,
                    startTime = java.time.Instant.EPOCH,
                    emulatorPackage = EXTERNAL_EMULATOR
                )
            )
        }
        val sessionEnd = mockk<com.nendo.argosy.ui.screens.common.SessionEndCoordinator>(relaxed = true)
        val focused = MutableStateFlow(true)
        val activity = mockk<android.app.Activity>(relaxed = true) {
            every { window.decorView.display.displayId } returns PRIMARY_DISPLAY
            every { hasWindowFocus() } answers { focused.value }
        }
        val displays = mockk<com.nendo.argosy.util.DisplayAffinityHelper>(relaxed = true) {
            every { hasSecondaryDisplay } returns dualScreen
        }
        manager = newManager(
            scope = testScope.backgroundScope,
            playSessionTracker = sessionTracker,
            sessionEndCoordinator = sessionEnd,
            launchProgressTracker = launchTracker,
            permissionHelper = permissionHelper,
            displayAffinityHelper = displays
        )
        testScope.testScheduler.runCurrent()
        return LaunchFocusFixture(activity, focused, live, sessionEnd, sessionTracker)
    }

    private fun sessionOnLowerScreen(
        screens: () -> List<com.nendo.argosy.util.AttachedScreen>
    ): Pair<android.hardware.display.DisplayManager.DisplayListener,
        com.nendo.argosy.data.emulator.PlaySessionTracker> {
        io.mockk.mockkObject(com.nendo.argosy.hardware.CompanionGuardService.Companion)
        every { com.nendo.argosy.hardware.CompanionGuardService.start(any()) } returns Unit
        every { com.nendo.argosy.hardware.CompanionGuardService.stop(any()) } returns Unit
        val listener = slot<android.hardware.display.DisplayManager.DisplayListener>()
        val helper = mockk<com.nendo.argosy.util.DisplayAffinityHelper>(relaxed = true) {
            every { getRoleDisplayIds(any()) } returns null
            every { isPhysicalDisplay(any()) } returns true
            every { isDockedDark } returns false
            every { isDesktopMode } returns false
            every { registerDisplayListener(capture(listener), any()) } returns Unit
        }
        val tracker = mockk<com.nendo.argosy.data.emulator.PlaySessionTracker>(relaxed = true)
        every { preferencesRepository.userPreferences } returns
            kotlinx.coroutines.flow.flowOf(UserPreferences())
        every { displayPreferencesRepository.preferences } returns
            kotlinx.coroutines.flow.flowOf(DisplayPreferences())
        every { syncPreferencesRepository.preferences } returns
            kotlinx.coroutines.flow.flowOf(UserPreferences().sync)
        every { sessionStateStore.hasActiveSession() } returns true
        every { sessionStateStore.getDisplayRoleOverride() } returns DisplayRoleOverride.STANDARD.name
        manager = newManager(
            scope = testScope.backgroundScope,
            displayAffinityHelper = helper,
            attachedScreens = screens,
            playSessionTracker = tracker
        )
        manager.setRolesSwapped(true)
        manager.emulatorDisplayId = LOWER_SCREEN.displayId
        manager.registerReceivers()
        testScope.testScheduler.advanceUntilIdle()
        return listener.captured to tracker
    }

    @Test
    fun `a stored layout moving the primary role leaves the override at auto`() {
        manager.setRolesSwapped(false)
        every { sessionStateStore.getDisplayRoleOverride() } returns "AUTO"

        manager.setPrimaryDisplayId(android.view.Display.DEFAULT_DISPLAY)
        testScope.testScheduler.advanceUntilIdle()

        assertTrue(manager.isRolesSwapped.value)
        verify(exactly = 0) { sessionStateStore.setDisplayRoleOverride(any()) }
        io.mockk.coVerify(exactly = 0) { displayPreferencesRepository.setDisplayRoleOverride(any()) }
    }

    @Test
    fun `a stored layout returning the primary role to the second screen leaves the override at auto`() {
        manager.setRolesSwapped(true)
        every { sessionStateStore.getDisplayRoleOverride() } returns "AUTO"

        manager.setPrimaryDisplayId(2)
        testScope.testScheduler.advanceUntilIdle()

        assertEquals(false, manager.isRolesSwapped.value)
        verify(exactly = 0) { sessionStateStore.setDisplayRoleOverride(any()) }
        io.mockk.coVerify(exactly = 0) { displayPreferencesRepository.setDisplayRoleOverride(any()) }
    }

    @Test
    fun `a live swap commits the roles once the game reaches the other display`() {
        val host = liveSwapReady(FakeGameWindowMover(arrives = true))

        manager.swapRoles()
        testScope.testScheduler.advanceUntilIdle()

        assertTrue(manager.isRolesSwapped.value)
        assertEquals(PRESENTATION_DISPLAY, manager.emulatorDisplayId)
        verify(exactly = 0) { host.displayMoveAbandoned() }
    }

    @Test
    fun `a live swap the game never completes keeps the roles and the game display`() {
        val host = liveSwapReady(FakeGameWindowMover(arrives = false))

        manager.swapRoles()
        testScope.testScheduler.advanceUntilIdle()

        assertEquals(false, manager.isRolesSwapped.value)
        assertEquals(PRIMARY_DISPLAY, manager.emulatorDisplayId)
        verify(exactly = 1) { host.displayMoveAbandoned() }
    }

    @Test
    fun `a game arriving after the move was abandoned still commits the roles`() {
        liveSwapReady(FakeGameWindowMover(arrives = false))
        manager.swapRoles()
        testScope.testScheduler.advanceUntilIdle()

        manager.onGameMovedToDisplay(PRESENTATION_DISPLAY)

        assertTrue(manager.isRolesSwapped.value)
        assertEquals(PRESENTATION_DISPLAY, manager.emulatorDisplayId)
    }

    @Test
    fun `a late arrival after the session ended changes nothing`() {
        liveSwapReady(FakeGameWindowMover(arrives = false))
        manager.swapRoles()
        testScope.testScheduler.advanceUntilIdle()
        manager.emulatorDisplayId = null

        manager.onGameMovedToDisplay(PRESENTATION_DISPLAY)

        assertEquals(false, manager.isRolesSwapped.value)
        assertEquals(null, manager.emulatorDisplayId)
    }

    @Test
    fun `locking during delayed emulator recovery prevents focus until a new unlocked recovery`() = testScope.runTest {
        io.mockk.mockkObject(com.nendo.argosy.hardware.FocusDirectorActivity.Companion)
        every {
            com.nendo.argosy.hardware.FocusDirectorActivity.launchOnDisplay(any(), any())
        } returns Unit
        every { sessionStateStore.hasActiveSession() } returns true
        manager = newManager(scope = testScope.backgroundScope)
        manager.emulatorDisplayId = PRESENTATION_DISPLAY
        manager.restoreEmulatorFocus()
        testScope.testScheduler.runCurrent()
        testScope.testScheduler.advanceTimeBy(100)
        assertEquals(false, manager.isKeyguardShowing)

        keyguardLocked = true
        testScope.testScheduler.advanceTimeBy(200)
        testScope.testScheduler.runCurrent()

        verify(exactly = 0) {
            com.nendo.argosy.hardware.FocusDirectorActivity.launchOnDisplay(any(), any())
        }
        keyguardLocked = false
        manager.restoreEmulatorFocus()
        testScope.testScheduler.advanceTimeBy(200)
        testScope.testScheduler.runCurrent()

        verify(exactly = 1) {
            com.nendo.argosy.hardware.FocusDirectorActivity.launchOnDisplay(appContext, PRESENTATION_DISPLAY)
        }
    }

    @Test
    fun `locking during delayed companion recovery suppresses launch and unlock retries it`() = testScope.runTest {
        val receiver = companionRecoveryReceiver()
        keyguardLocked = false
        manager.ensureCompanionLaunched()
        testScope.testScheduler.runCurrent()
        testScope.testScheduler.advanceTimeBy(250)
        assertEquals(false, manager.isKeyguardShowing)
        keyguardLocked = true
        testScope.testScheduler.advanceTimeBy(250)
        testScope.testScheduler.runCurrent()

        verify(exactly = 0) { hostContext.startActivity(any(), any<android.os.Bundle>()) }

        keyguardLocked = false
        receiver.onReceive(appContext, userPresentIntent())
        testScope.testScheduler.runCurrent()
        testScope.testScheduler.advanceTimeBy(500)
        testScope.testScheduler.runCurrent()

        verify(exactly = 1) { hostContext.startActivity(any(), any<android.os.Bundle>()) }
        manager.unregisterReceivers()
    }

    @Test
    fun `unlock recovery does not displace a foreign app on the second screen`() = testScope.runTest {
        val receiver = companionRecoveryReceiver()
        every { sessionStateStore.isForeignAppOnSecondary() } returns true
        keyguardLocked = false

        receiver.onReceive(appContext, userPresentIntent())
        testScope.testScheduler.advanceTimeBy(500)
        testScope.testScheduler.runCurrent()

        verify(exactly = 0) { hostContext.startActivity(any(), any<android.os.Bundle>()) }
        manager.unregisterReceivers()
    }

    @Test
    fun `unlock recovery does not displace an active session outside the launcher`() = testScope.runTest {
        val receiver = companionRecoveryReceiver()
        every { sessionStateStore.hasActiveSession() } returns true
        every { sessionStateStore.isArgosyForeground() } returns false
        keyguardLocked = false

        receiver.onReceive(appContext, userPresentIntent())
        testScope.testScheduler.advanceTimeBy(500)
        testScope.testScheduler.runCurrent()

        verify(exactly = 0) { hostContext.startActivity(any(), any<android.os.Bundle>()) }
        manager.unregisterReceivers()
    }

    private fun companionRecoveryReceiver(): android.content.BroadcastReceiver {
        io.mockk.mockkStatic(androidx.core.content.ContextCompat::class)
        val receiver = slot<android.content.BroadcastReceiver>()
        every {
            androidx.core.content.ContextCompat.registerReceiver(
                appContext, capture(receiver), any(), androidx.core.content.ContextCompat.RECEIVER_NOT_EXPORTED
            )
        } returns null
        io.mockk.mockkObject(com.nendo.argosy.hardware.CompanionGuardService.Companion)
        every { com.nendo.argosy.hardware.CompanionGuardService.start(any()) } returns Unit
        manager = newManager(
            scope = testScope.backgroundScope,
            displayAffinityHelper = mockk(relaxed = true) {
                every { isDockedDark } returns false
                every { hasSecondaryDisplay } returns true
                every { getCompanionLaunchOptions() } returns mockk(relaxed = true)
            }
        )
        keyguardLocked = true
        manager.registerReceivers()
        testScope.testScheduler.runCurrent()
        return receiver.captured
    }

    private fun userPresentIntent(): android.content.Intent = mockk {
        every { action } returns android.content.Intent.ACTION_USER_PRESENT
    }

    private fun awaitCompanionLoaded() {
        val deadline = System.currentTimeMillis() + COMPANION_LOAD_WAIT_MS
        while (!manager.swappedCompanionState.value.isLoaded && System.currentTimeMillis() < deadline) {
            testScope.testScheduler.runCurrent()
            Thread.sleep(COMPANION_LOAD_POLL_MS)
        }
        testScope.testScheduler.runCurrent()
    }

    private fun liveSwapReady(mover: FakeGameWindowMover): DualScreenManager.LiveMoveHost {
        io.mockk.mockkObject(com.nendo.argosy.hardware.FocusDirectorActivity.Companion)
        every {
            com.nendo.argosy.hardware.FocusDirectorActivity.launchOnDisplay(any(), any())
        } returns Unit
        every { sessionStateStore.hasActiveSession() } returns true
        every { sessionStateStore.getDisplayRoleOverride() } returns "AUTO"
        manager = newManager(
            displayAffinityHelper = mockk(relaxed = true) {
                every { isDockedDark } returns false
                every { getRoleDisplayIds(false) } returns (PRIMARY_DISPLAY to PRESENTATION_DISPLAY)
                every { getRoleDisplayIds(true) } returns (PRESENTATION_DISPLAY to PRIMARY_DISPLAY)
                every { appScreenDisplayId(any()) } returns null
                every { usableDisplayId(any()) } answers { firstArg() }
            },
            gameWindowMover = mover
        )
        mover.onMoved = manager::onGameMovedToDisplay
        manager.setRolesSwapped(false)
        manager.emulatorDisplayId = PRIMARY_DISPLAY
        val host = mockk<DualScreenManager.LiveMoveHost>(relaxed = true)
        manager.registerLiveMoveHost(host)
        manager.registerReceivers()
        testScope.testScheduler.advanceUntilIdle()
        return host
    }

    private class FakeGameWindowMover(
        private val arrives: Boolean
    ) : com.nendo.argosy.hardware.GameWindowMover {
        var onMoved: (Int) -> Unit = {}

        override suspend fun isAvailable(): Boolean = true

        override suspend fun moveGame(displayId: Int): Boolean {
            if (arrives) onMoved(displayId)
            return true
        }

        override suspend fun moveTask(taskId: Int, displayId: Int): Boolean = arrives
    }

    private fun thorWithLayout(
        primary: com.nendo.argosy.util.AttachedScreen,
        override: DisplayRoleOverride,
        attached: () -> List<com.nendo.argosy.util.AttachedScreen> = { listOf(TOP_SCREEN, LOWER_SCREEN) },
        helper: com.nendo.argosy.util.DisplayAffinityHelper =
            mockk(relaxed = true) { every { getRoleDisplayIds(any()) } returns null },
        pinnedToPresentation: Boolean = false
    ) {
        val screens = listOf(TOP_SCREEN, LOWER_SCREEN)
        val roles = com.nendo.argosy.domain.model.ScreenLayout(
            screens.associate {
                it.key to if (it == primary) {
                    com.nendo.argosy.domain.model.ScreenRole.PRIMARY
                } else {
                    com.nendo.argosy.domain.model.ScreenRole.PRESENTATION
                }
            }
        )
        val layout = if (pinnedToPresentation) {
            roles.copy(
                navigationMenuPin = com.nendo.argosy.domain.model.NavigationMenuPin.Presentation,
                dockPin = com.nendo.argosy.domain.model.DockPin.PRESENTATION
            )
        } else {
            roles
        }
        val layouts = com.nendo.argosy.domain.model.ScreenLayouts().with(
            com.nendo.argosy.domain.model.ScreenLayouts.setKeyOf(screens.map { it.key }),
            layout
        )
        every { preferencesRepository.userPreferences } returns
            kotlinx.coroutines.flow.flowOf(UserPreferences(display = DisplayPreferences(screenLayouts = layouts)))
        every { displayPreferencesRepository.preferences } returns
            kotlinx.coroutines.flow.flowOf(DisplayPreferences(screenLayouts = layouts))
        every { syncPreferencesRepository.preferences } returns
            kotlinx.coroutines.flow.flowOf(UserPreferences().sync)
        every { sessionStateStore.getDisplayRoleOverride() } returns override.name
        manager = newManager(
            scope = testScope.backgroundScope,
            displayAffinityHelper = helper,
            attachedScreens = attached
        )
        manager.setRolesSwapped(false)
    }

    private companion object {
        const val PRIMARY_DISPLAY = 0
        const val EXTERNAL_EMULATOR = "org.example.emulator"
        const val APP_PACKAGE = "org.example.app"
        const val EMULATOR_SETTLE_MS = 2_000L
        const val PRESENTATION_DISPLAY = 1
        const val VIRTUAL_DISPLAY = 9
        const val GAME_ID = 42L
        const val COMPANION_LOAD_WAIT_MS = 5_000L
        const val COMPANION_LOAD_POLL_MS = 10L
        const val LATE_LOAD_WINDOW_MS = 500L
        val TOP_SCREEN = com.nendo.argosy.util.AttachedScreen(
            key = "top", displayId = 0, number = 1, widthPx = 1920, heightPx = 1080, builtIn = true
        )
        val LOWER_SCREEN = com.nendo.argosy.util.AttachedScreen(
            key = "lower", displayId = 4, number = 2, widthPx = 1240, heightPx = 1080, builtIn = true
        )
        val EXTERNAL_SCREEN = com.nendo.argosy.util.AttachedScreen(
            key = "tv", displayId = 5, number = 2, widthPx = 1920, heightPx = 1080, builtIn = false
        )
    }

    private fun newManager(
        scope: kotlinx.coroutines.CoroutineScope = testScope,
        displayAffinityHelper: com.nendo.argosy.util.DisplayAffinityHelper =
            mockk(relaxed = true) { every { getRoleDisplayIds(any()) } returns null },
        gameWindowMover: com.nendo.argosy.hardware.GameWindowMover = FakeGameWindowMover(arrives = false),
        attachedScreens: () -> List<com.nendo.argosy.util.AttachedScreen> = { emptyList() },
        playSessionTracker: com.nendo.argosy.data.emulator.PlaySessionTracker = mockk(relaxed = true) {
            every { gameAway } returns MutableStateFlow(false)
            every { activeSession } returns MutableStateFlow(null)
        },
        sessionEndCoordinator: com.nendo.argosy.ui.screens.common.SessionEndCoordinator = mockk(relaxed = true),
        launchProgressTracker: com.nendo.argosy.data.emulator.LaunchProgressTracker = mockk {
            every { launchLive } returns MutableStateFlow(false)
        },
        permissionHelper: com.nendo.argosy.util.PermissionHelper = mockk(relaxed = true),
        gameDao: com.nendo.argosy.data.local.dao.GameDao = mockk(relaxed = true),
        imageCacheManager: com.nendo.argosy.data.cache.ImageCacheManager = mockk(relaxed = true),
        appsRepository: com.nendo.argosy.data.repository.AppsRepository = mockk(relaxed = true),
        appShortcutActions: com.nendo.argosy.ui.screens.common.AppShortcutActions = mockk(relaxed = true)
    ): DualScreenManager = DualScreenManager(
        context = hostContext,
        scope = scope,
        gameDao = gameDao,
        gameRepository = mockk(relaxed = true),
        platformRepository = mockk(relaxed = true),
        gameFileDao = mockk(relaxed = true),
        sessionEndCoordinator = sessionEndCoordinator,
        gameAchievements = mockk(relaxed = true),
        achievementUpdateBus = AchievementUpdateBus(),
        displayAffinityHelper = displayAffinityHelper,
        sessionStateStore = sessionStateStore,
        preferencesRepository = preferencesRepository,
        imageCacheManager = imageCacheManager,
        romMRepository = mockk(relaxed = true),
        gameDocumentLoader = mockk(relaxed = true),
        documentHighlightStore = mockk(relaxed = true),
        hapticManager = mockk(relaxed = true),
        soundManager = mockk(relaxed = true),
        syncPreferencesRepository = syncPreferencesRepository,
        displayPreferencesRepository = displayPreferencesRepository,
        appPreferencesRepository = appPreferencesRepository,
        sessionPreferencesRepository = sessionPreferencesRepository,
        appsRepository = appsRepository,
        appShortcutActions = appShortcutActions,
        notificationManager = mockk(relaxed = true),
        ambientAudioManager = mockk(relaxed = true),
        playSessionTracker = playSessionTracker,
        permissionHelper = permissionHelper,
        slotRegistry = com.nendo.argosy.libretro.slot.SlotRegistry(),
        gradientExtractionDelegate = mockk(relaxed = true),
        mediaRepository = mockk(relaxed = true),
        getRelatedMediaUseCase = mockk(relaxed = true),
        resolveMediaPlayTargetUseCase = mockk(relaxed = true),
        mediaPlaybackTracker = MediaPlaybackTracker(),
        launchProgressTracker = launchProgressTracker,
        mediaAvailabilityVerifier = mockk(relaxed = true),
        mediaSeriesDelegate = mockk(relaxed = true),
        gameWindowMover = gameWindowMover,
        attachedScreens = attachedScreens
    )
}
