package com.nendo.argosy.libretro.linkplay

import android.content.Intent
import com.nendo.argosy.R
import com.nendo.argosy.core.notification.NotificationManager
import com.nendo.argosy.core.notification.NotificationText
import com.nendo.argosy.data.emulator.ActiveSession
import com.nendo.argosy.data.emulator.EmulatorRegistry
import com.nendo.argosy.data.emulator.EmulatorResolver
import com.nendo.argosy.data.emulator.LaunchProgressTracker
import com.nendo.argosy.data.emulator.LaunchResult
import com.nendo.argosy.data.emulator.PlaySessionTracker
import com.nendo.argosy.data.emulator.SessionEndResult
import com.nendo.argosy.data.emulator.background.BackgroundGame
import com.nendo.argosy.data.emulator.background.BackgroundGames
import com.nendo.argosy.data.emulator.background.RunningApp
import com.nendo.argosy.data.local.dao.GameDao
import com.nendo.argosy.data.local.entity.GameEntity
import com.nendo.argosy.data.model.GameSource
import com.nendo.argosy.data.netplay.CoreResolveResult
import com.nendo.argosy.data.netplay.GameVerifyResult
import com.nendo.argosy.data.netplay.NetplayJoinService
import com.nendo.argosy.data.netplay.NetplayJoinState
import com.nendo.argosy.data.netplay.NetplayPreflightChecker
import com.nendo.argosy.data.preferences.SyncPreferences
import com.nendo.argosy.data.preferences.SyncPreferencesRepository
import com.nendo.argosy.data.repository.HardcoreResolutionChoice
import com.nendo.argosy.data.social.Friend
import com.nendo.argosy.data.social.NetplayRoomEntry
import com.nendo.argosy.data.social.NetplaySession
import com.nendo.argosy.data.sync.SaveVersionKeys
import com.nendo.argosy.domain.model.LaunchPromptOption
import com.nendo.argosy.domain.model.LaunchStep
import com.nendo.argosy.domain.model.SnapshotConflictChoice
import com.nendo.argosy.domain.model.SyncProgress
import com.nendo.argosy.domain.usecase.game.LaunchGameUseCase
import com.nendo.argosy.domain.usecase.game.LaunchSaveAnswer
import com.nendo.argosy.domain.usecase.game.LaunchWithSyncUseCase
import com.nendo.argosy.domain.usecase.game.ResolveLaunchSaveConflictUseCase
import com.nendo.argosy.ui.screens.common.BackgroundGameLaunch
import com.nendo.argosy.ui.screens.common.LaunchSaveStep
import com.nendo.argosy.ui.screens.common.LaunchVersions
import com.nendo.argosy.ui.screens.common.RunningSessionEnd
import com.nendo.argosy.ui.screens.common.SessionEndCoordinator
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkObject
import io.mockk.spyk
import io.mockk.unmockkObject
import io.mockk.verify
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.time.Instant
import java.util.concurrent.CopyOnWriteArrayList

@OptIn(ExperimentalCoroutinesApi::class)
class LinkPlayStartTest {

    @get:Rule
    val temp = TemporaryFolder()

    private val dispatcher = StandardTestDispatcher()
    private val steps = CopyOnWriteArrayList<String>()
    private val open = CopyOnWriteArrayList<RunningApp>()
    private val session = MutableStateFlow<ActiveSession?>(null)
    private val answered = CopyOnWriteArrayList<LaunchSaveAnswer>()
    private var syncProgress: List<SyncProgress> = emptyList()

    private val gameDao: GameDao = mockk()
    private val notifications: NotificationManager = mockk(relaxed = true)
    private val screens = LinkPlayScreens()
    private val intent: Intent = mockk()

    private val playSessions: PlaySessionTracker = mockk {
        every { activeSession } returns session
        every { sessionEnding } returns MutableStateFlow(false)
        every { pendingSessionConflict } returns MutableStateFlow(null)
        coEvery { endSession(any(), any()) } coAnswers {
            steps += "end session"
            session.value = null
            SessionEndResult.Success
        }
    }
    private val backgroundGames: BackgroundGames = mockk {
        coEvery { keepsAlive(any()) } returns true
        coEvery { remember(any()) } returns Unit
        every { builtInApps() } answers { open.toList() }
        every { isOwnProcessPlaying() } answers { open.any { it.slotIndex == 0 } }
        every { hasRoomFor(any()) } returns true
        coEvery { close(any()) } coAnswers {
            val app = firstArg<RunningApp>()
            steps += "close slot ${app.slotIndex}"
            open -= app
        }
    }
    private val resolver: EmulatorResolver = mockk(relaxed = true) {
        coEvery { getEmulatorPackageForGame(any(), any(), any()) } returns EmulatorRegistry.BUILTIN_PACKAGE
        every { resolveEmulatorId(any()) } returns EmulatorRegistry.BUILTIN_ID
    }
    private val sync: LaunchWithSyncUseCase = mockk {
        every { invokeWithProgress(any(), any(), any()) } returns flow {
            steps += "sync"
            syncProgress.forEach { emit(it) }
        }
    }
    private val resolveConflict: ResolveLaunchSaveConflictUseCase = mockk {
        coEvery { this@mockk.invoke(any(), any(), any()) } coAnswers {
            steps += "answer"
            answered += thirdArg<LaunchSaveAnswer>()
            mockk(relaxed = true)
        }
    }
    private val launchGame: LaunchGameUseCase = mockk {
        coEvery { this@mockk.invoke(any(), any(), any(), any(), any(), any(), any(), any(), any(), any(), any()) } coAnswers {
            steps += "launch"
            LaunchResult.Success(intent)
        }
    }
    private val syncPreferences: SyncPreferencesRepository = mockk {
        every { preferences } returns flowOf(SyncPreferences(saveSyncEnabled = true))
        coEvery { getRommUserId() } returns null
    }

    private lateinit var progress: LaunchProgressTracker
    private lateinit var background: BackgroundGameLaunch
    private lateinit var launcher: LinkPlayLauncher

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
        mockkObject(LinkPlayIntents)
        every { LinkPlayIntents.from(any(), any(), any()) } returns intent
        val rom = temp.newFile("emerald.gba")
        coEvery { gameDao.getById(GAME) } returns GameEntity(
            id = GAME, platformId = 1L, platformSlug = "gba", title = "Emerald", sortTitle = "emerald", localPath = rom.path,
            rommId = 5L, igdbId = 1517L, source = GameSource.ROMM_SYNCED
        )
    }

    @After
    fun tearDown() {
        unmockkObject(LinkPlayIntents)
        Dispatchers.resetMain()
    }

    private fun TestScope.prepareLauncher() {
        progress = LaunchProgressTracker(backgroundScope) { 0L }
        background = spyk(
            BackgroundGameLaunch(
                backgroundGames, resolver, playSessions, progress, mockk(relaxed = true), mockk(relaxed = true),
                mockk(relaxed = true), mockk(relaxed = true)
            )
        )
        val coordinator: SessionEndCoordinator = mockk {
            every { syncOverlayState } returns MutableStateFlow(null)
            every { sessionEndRunning } returns MutableStateFlow(false)
        }
        val preparation = LinkPlayPreparation(
            progress = progress,
            permissionWatch = mockk { coEvery { clearForLaunch() } returns true },
            playSessions = playSessions,
            sessionEnd = RunningSessionEnd(coordinator, playSessions, progress, background, mockk(relaxed = true)),
            openGames = background,
            openMatches = screens,
            versions = LaunchVersions(
                mockk { coEvery { resolveVariant(any()) } returns null }, mockk(), mockk(),
                SaveVersionKeys(mockk(), mockk { coEvery { getById(any()) } returns null })
            ),
            saveStep = LaunchSaveStep(
                resolver,
                mockk { coEvery { missing(any(), any(), any(), any(), any()) } returns null },
                mockk { coEvery { find(any(), any(), any()) } returns null },
                sync,
                resolveConflict
            ),
            syncPreferences = syncPreferences,
            launchGame = launchGame,
            notifications = notifications
        )
        launcher = LinkPlayLauncher(
            mockk(), preparation, gameDao, mockk { coEvery { getAllPlatforms() } returns emptyList() }, resolver, syncPreferences
        )
    }

    private fun startTest(body: suspend TestScope.() -> Unit) = runTest(dispatcher) {
        prepareLauncher()
        body()
    }

    private fun TestScope.until(what: String, isTrue: () -> Boolean) {
        repeat(600) {
            if (isTrue()) return
            advanceTimeBy(100)
            Thread.sleep(5)
        }
        throw AssertionError("not $what: $steps")
    }

    private fun inSlot(slot: Int, gameId: Long = GAME) = RunningApp(
        taskId = 100 + slot, packageName = EmulatorRegistry.BUILTIN_PACKAGE, displayId = 0, rssKb = null,
        game = BackgroundGame(EmulatorRegistry.BUILTIN_PACKAGE, gameId, null, pid = 1, endedAtMillis = 0L),
        runStartedAtMillis = 0L, hardcore = false, slotIndex = slot
    )

    private fun play(gameId: Long) {
        session.value = ActiveSession(gameId, Instant.EPOCH, EmulatorRegistry.BUILTIN_PACKAGE)
    }

    private suspend fun TestScope.prepare(): LinkPlayLauncher.Prepared {
        val prepared = async { launcher.prepare(GAME) }
        until("prepared") { prepared.isCompleted }
        return prepared.await()
    }

    private fun shown(reason: Int) = verify(exactly = 1) {
        notifications.show(any(), NotificationText.Res(reason), any(), any(), any(), any(), any(), any(), any())
    }

    private fun joinService() = NetplayJoinService(
        context = mockk(),
        preflight = mockk<NetplayPreflightChecker> {
            coEvery { resolveCoreStep(any()) } returns CoreResolveResult.Ready("/cores/gpsp.so")
            coEvery { findCandidatesStep(any()) } coAnswers { listOf(gameDao.getById(GAME)!!) }
            coEvery { verifyGameStep(any(), any()) } returns GameVerifyResult.Matched(GAME, "/games/emerald.gba")
        },
        gameDao = gameDao,
        gameFileDao = mockk(),
        platformDao = mockk(),
        coreManager = mockk(),
        downloadManager = mockk(),
        launchGameUseCase = launchGame,
        gameArtDao = mockk(),
        socialService = mockk(),
        linkPlay = launcher
    )

    private fun NetplayJoinService.join() {
        val room: NetplaySession = mockk(relaxed = true) {
            every { entry } returns NetplayRoomEntry(joinAs = null, needsConfirmation = false, isLink = true)
            every { sessionId } returns "room-1"
            every { romHashPrefix } returns "aa"
            every { coreHash } returns "core"
        }
        start(room, Friend("ana", "ana", "Ana", "#ffffff", "accepted"))
    }

    @Test
    fun `a match ends the running session and closes the game's own copy before its save is synced and read`() = startTest {
        play(GAME)
        open += inSlot(2)
        assertTrue(prepare() is LinkPlayLauncher.Prepared.Ready)
        assertEquals(listOf("end session", "close slot 2", "sync", "launch"), steps.toList())
    }

    @Test
    fun `joining a friend's room takes the same steps`() = startTest {
        play(GAME)
        open += inSlot(2)
        val service = joinService()
        service.join()
        until("ready to launch") { service.state.value is NetplayJoinState.LaunchReady }
        assertEquals(listOf("end session", "close slot 2", "sync", "launch"), steps.toList())
    }

    @Test
    fun `another game stays open in its slot, but not in Argosy's own process`() = startTest {
        play(OTHER)
        open += listOf(inSlot(0, OTHER), inSlot(1, OTHER + 1))
        assertTrue(prepare() is LinkPlayLauncher.Prepared.Ready)
        assertEquals(listOf("end session", "close slot 0", "sync", "launch"), steps.toList())
        assertEquals(listOf(1), open.map { it.slotIndex })
    }

    @Test
    fun `nothing starts while the running copy won't close`() = startTest {
        coEvery { background.closeSlotHolding(GAME, null) } returns false
        assertEquals(LinkPlayLauncher.Prepared.Cancelled, prepare())
        assertEquals(emptyList<String>(), steps.toList())
        shown(R.string.notif_gamelaunch_running_copy_not_closed)
    }

    @Test
    fun `nothing starts while Argosy's own process still plays a game`() = startTest {
        open += inSlot(0, OTHER)
        coEvery { backgroundGames.close(any()) } returns Unit
        assertEquals(LinkPlayLauncher.Prepared.Cancelled, prepare())
        assertEquals(emptyList<String>(), steps.toList())
        shown(R.string.notif_gamelaunch_running_copy_not_closed)
    }

    @Test
    fun `a match left open is settled before the next one reads a save`() = startTest {
        screens.opened("old match") {
            steps += "leave match"
            screens.settled("old match")
        }
        assertTrue(prepare() is LinkPlayLauncher.Prepared.Ready)
        assertEquals(listOf("leave match", "sync", "launch"), steps.toList())
    }

    @Test
    fun `a save conflict is asked before a joined room opens, with the join window out of the way`() = startTest {
        syncProgress = listOf(SyncProgress.LocalModified(GAME, "/saves/emerald.srm", null, snapshotConflict = true))
        val service = joinService()
        service.join()
        until("asking") { progress.progress.value?.step is LaunchStep.Prompt }
        assertFalse(service.state.value.showsJoinWindow)
        progress.answer(LaunchPromptOption.TAKE_THEIRS)
        until("ready to launch") { service.state.value is NetplayJoinState.LaunchReady }
        assertEquals(SnapshotConflictChoice.THEIRS, (answered.single() as LaunchSaveAnswer.Snapshot).choice)
        assertEquals(listOf("sync", "answer", "launch"), steps.toList())
    }

    @Test
    fun `cancelling a save question joins nothing`() = startTest {
        syncProgress = listOf(SyncProgress.LocalModified(GAME, "/saves/emerald.srm", null))
        val service = joinService()
        service.join()
        until("asking") { progress.progress.value?.step is LaunchStep.Prompt }
        progress.cancel()
        until("idle") { service.state.value == NetplayJoinState.Idle }
        assertEquals(listOf("sync"), steps.toList())
    }

    @Test
    fun `a hardcore save on the server is asked about like in a normal launch`() = startTest {
        syncProgress = listOf(SyncProgress.HardcoreConflict(GAME, "Emerald", "/tmp/s", null, "builtin", "/saves/s", false, null))
        val prepared = async { launcher.prepare(GAME) }
        until("asking") { progress.progress.value?.step is LaunchStep.Prompt }
        progress.answer(LaunchPromptOption.SKIP_HARDCORE_SAVE)
        until("prepared") { prepared.isCompleted }
        assertEquals(HardcoreResolutionChoice.KEEP_LOCAL, (answered.single() as LaunchSaveAnswer.Hardcore).choice)
        assertTrue(prepared.await() is LinkPlayLauncher.Prepared.Ready)
    }

    @Test
    fun `a server that can't be reached doesn't stop a match`() = startTest {
        syncProgress = listOf(SyncProgress.PreLaunch.Connecting(null, success = false), SyncProgress.Skipped)
        assertTrue(prepare() is LinkPlayLauncher.Prepared.Ready)
        assertEquals(listOf("sync", "launch"), steps.toList())
        assertTrue(answered.isEmpty())
    }

    @Test
    fun `a match doesn't start over another launch`() = startTest {
        progress.begin(OTHER, "Other")
        assertEquals(LinkPlayLauncher.Prepared.Cancelled, prepare())
        assertEquals(emptyList<String>(), steps.toList())
        shown(R.string.notif_gamelaunch_busy_launching)
    }

    private companion object {
        const val GAME = 11L
        const val OTHER = 20L
    }
}
