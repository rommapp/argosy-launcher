package com.nendo.argosy.ui.screens.savesync

import com.nendo.argosy.core.input.SoundType
import com.nendo.argosy.data.local.entity.GameEntity
import com.nendo.argosy.data.local.entity.PendingConflictEntity
import com.nendo.argosy.data.local.entity.SaveSyncEntity
import com.nendo.argosy.data.model.GameSource
import com.nendo.argosy.data.preferences.QuickNavigationSource
import com.nendo.argosy.data.preferences.SyncPreferences
import com.nendo.argosy.data.preferences.SyncPreferencesRepository
import com.nendo.argosy.data.remote.romm.ConnectionState
import com.nendo.argosy.data.remote.romm.RomMCapabilities
import com.nendo.argosy.data.remote.romm.RomMRepository
import com.nendo.argosy.data.repository.GameRepository
import com.nendo.argosy.data.repository.SaveSyncRepository
import com.nendo.argosy.data.sync.ConflictResolution
import com.nendo.argosy.data.sync.ConflictResolutionService
import com.nendo.argosy.data.sync.SaveVersion
import com.nendo.argosy.data.sync.SyncDirection
import com.nendo.argosy.data.sync.SyncOperation
import com.nendo.argosy.data.sync.SyncQueueManager
import com.nendo.argosy.data.sync.SyncQueueState
import com.nendo.argosy.data.sync.SyncStatus
import com.nendo.argosy.data.sync.VersionNames
import com.nendo.argosy.domain.usecase.save.GetUnifiedSavesUseCase
import com.nendo.argosy.ui.input.InputHandler
import com.nendo.argosy.ui.input.InputResult
import com.nendo.argosy.util.retireMain
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.time.Instant

@OptIn(ExperimentalCoroutinesApi::class)
class SaveSyncViewModelTest {

    private val testDispatcher = StandardTestDispatcher()

    private lateinit var syncQueueManager: SyncQueueManager
    private lateinit var gameRepository: GameRepository
    private lateinit var syncPreferencesRepository: SyncPreferencesRepository
    private lateinit var romMRepository: RomMRepository
    private lateinit var conflictResolutionService: ConflictResolutionService
    private lateinit var saveSyncRepository: SaveSyncRepository
    private lateinit var getUnifiedSaves: GetUnifiedSavesUseCase
    private lateinit var quickNavigation: QuickNavigationSource
    private val quickNavigationEnabled = MutableStateFlow(false)
    private val versionNames = mockk<VersionNames> { coEvery { nameOf(any()) } returns null }

    @Before
    fun setup() {
        Dispatchers.setMain(testDispatcher)

        syncQueueManager = mockk(relaxed = true)
        gameRepository = mockk(relaxed = true)
        syncPreferencesRepository = mockk(relaxed = true)
        romMRepository = mockk(relaxed = true)
        conflictResolutionService = mockk(relaxed = true)
        saveSyncRepository = mockk(relaxed = true)
        getUnifiedSaves = mockk(relaxed = true)
        quickNavigation = mockk(relaxed = true)

        coEvery { getUnifiedSaves(any(), any(), any()) } returns emptyList()
        every { quickNavigation.enabled } returns quickNavigationEnabled
        every { saveSyncRepository.observeSaveRows(any()) } returns flowOf(emptyList())
        every { saveSyncRepository.observeSaveCountsByDevice(any()) } returns flowOf(emptyList())
        every { conflictResolutionService.observeOpenConflicts(any()) } returns flowOf(emptyList())
        every { syncQueueManager.state } returns MutableStateFlow(SyncQueueState())
        every { syncPreferencesRepository.preferences } returns flowOf(SyncPreferences())
        every { romMRepository.connectionState } returns MutableStateFlow(
            ConnectionState.Connected("4.9.0", RomMCapabilities.from("4.9.0"))
        )
        coEvery { romMRepository.getRegisteredDevices() } returns emptyList()
        coEvery { gameRepository.getByIdsBatched(any()) } returns emptyList()
    }

    @After
    fun tearDown() = retireMain()

    @Test
    fun `combine produces device card with connected = true when rommDeviceId set`() = runTest(testDispatcher) {
        val deviceId = "abcd-1234-5678-90ef"
        every { syncPreferencesRepository.preferences } returns flowOf(SyncPreferences(rommDeviceId = deviceId))
        val vm = build()
        backgroundScope.launch { vm.uiState.collect {} }
        advanceUntilIdle()
        val state = vm.uiState.value
        assertTrue(state.deviceCard.isConnected)
        assertEquals(deviceId.takeLast(8), state.deviceCard.deviceIdShort)
    }

    @Test
    fun `device card reports connected on older RomM without a device id`() = runTest(testDispatcher) {
        every { syncPreferencesRepository.preferences } returns flowOf(SyncPreferences(rommDeviceId = null))
        every { romMRepository.connectionState } returns MutableStateFlow(
            ConnectionState.Connected("4.8.0", RomMCapabilities.from("4.8.0"))
        )
        val vm = build()
        backgroundScope.launch { vm.uiState.collect {} }
        advanceUntilIdle()
        val state = vm.uiState.value
        assertTrue(state.deviceCard.isConnected)
        assertEquals(null, state.deviceCard.deviceIdShort)
    }

    @Test
    fun `device card reports not connected when RomM is disconnected`() = runTest(testDispatcher) {
        every { syncPreferencesRepository.preferences } returns flowOf(SyncPreferences(rommDeviceId = "abc-12345678"))
        every { romMRepository.connectionState } returns MutableStateFlow(ConnectionState.Disconnected)
        val vm = build()
        backgroundScope.launch { vm.uiState.collect {} }
        advanceUntilIdle()
        val state = vm.uiState.value
        assertEquals(false, state.deviceCard.isConnected)
        assertEquals(null, state.deviceCard.deviceIdShort)
    }

    @Test
    fun `attention rows are produced from open conflicts and include game title`() = runTest(testDispatcher) {
        val game = makeGame(id = 42, title = "Persona 5")
        every { conflictResolutionService.observeOpenConflicts(any()) } returns flowOf(
            listOf(
                PendingConflictEntity(
                    id = 7,
                    gameId = 42,
                    rommSaveId = 99,
                    fileName = "save.dat",
                    slot = "Slot 1",
                    emulator = "duckstation",
                    localUpdatedAt = Instant.parse("2024-01-01T10:00:00Z"),
                    serverUpdatedAt = Instant.parse("2024-01-01T09:00:00Z"),
                    reason = "hash"
                )
            )
        )
        coEvery { gameRepository.getByIdsBatched(any()) } returns listOf(game)

        val vm = build()
        backgroundScope.launch { vm.uiState.collect {} }
        advanceUntilIdle()
        val state = vm.uiState.value
        assertEquals(1, state.attentionRows.size)
        val row = state.attentionRows.single()
        assertEquals("Persona 5", row.title)
        assertEquals("Slot 1", row.channelName)
        assertTrue(row.isLocalNewer)
    }

    @Test
    fun `game rows are produced from save_sync rows joined with games`() = runTest(testDispatcher) {
        val game = makeGame(id = 1L, title = "Tekken")
        every { saveSyncRepository.observeSaveRows(any()) } returns flowOf(
            listOf(
                SaveSyncEntity(
                    id = 100L,
                    gameId = 1L,
                    rommId = 1L,
                    emulatorId = "ppsspp",
                    channelName = null,
                    syncStatus = SaveSyncEntity.STATUS_SYNCED,
                    lastSyncedAt = Instant.now(),
                    lastSyncDeviceId = "device-A",
                    lastSyncDeviceName = "Retroid Pocket 5"
                )
            )
        )
        coEvery { gameRepository.getByIdsBatched(listOf(1L)) } returns listOf(game)

        val vm = build()
        backgroundScope.launch { vm.uiState.collect {} }
        advanceUntilIdle()
        val state = vm.uiState.value
        assertEquals(1, state.gameRows.size)
        val row = state.gameRows.single()
        assertEquals("Tekken", row.title)
        assertEquals("Retroid Pocket 5", row.slots.single().lastSyncDeviceName)
        assertTrue(row.isJustSynced)
    }

    @Test
    fun `every slot of one game lands in a single row`() = runTest(testDispatcher) {
        givenTwoSlotGame()

        val vm = build()
        backgroundScope.launch { vm.uiState.collect {} }
        advanceUntilIdle()
        val row = vm.uiState.value.gameRows.single()

        assertEquals(listOf("Slot 2", "Slot 1"), row.slots.map { it.channelDisplay })
    }

    @Test
    fun `two versions of one game keep a slot each, named after the version`() = runTest(testDispatcher) {
        val usa = SaveSyncEntity(
            id = 100L, gameId = 1L, rommId = 1L, emulatorId = "snes9x", channelName = "Slot 1",
            syncStatus = SaveSyncEntity.STATUS_SYNCED, lastSyncedAt = Instant.now(), romFileId = 11L
        )
        val japan = usa.copy(id = 101L, romFileId = 12L, lastSyncedAt = Instant.now().minusSeconds(60))
        every { saveSyncRepository.observeSaveRows(any()) } returns flowOf(listOf(usa, japan))
        coEvery { gameRepository.getByIdsBatched(listOf(1L)) } returns listOf(makeGame(1L, "Chrono Trigger"))
        coEvery { versionNames.nameOf(SaveVersion(1L, 11L)) } returns "USA"
        coEvery { versionNames.nameOf(SaveVersion(1L, 12L)) } returns "Japan"

        val vm = build()
        backgroundScope.launch { vm.uiState.collect {} }
        advanceUntilIdle()

        assertEquals(setOf("USA", "Japan"), vm.uiState.value.gameRows.single().slots.map { it.versionName }.toSet())
    }

    @Test
    fun `a slot in conflict is left to the attention section`() = runTest(testDispatcher) {
        val game = makeGame(id = 1L, title = "Chrono Trigger")
        every { saveSyncRepository.observeSaveRows(any()) } returns flowOf(
            listOf(
                SaveSyncEntity(
                    id = 100L,
                    gameId = 1L,
                    rommId = 1L,
                    emulatorId = "snes9x",
                    channelName = "Slot 1",
                    syncStatus = SaveSyncEntity.STATUS_SYNCED,
                    lastSyncedAt = Instant.now()
                ),
                SaveSyncEntity(
                    id = 101L,
                    gameId = 1L,
                    rommId = 1L,
                    emulatorId = "snes9x",
                    channelName = "Slot 2",
                    syncStatus = SaveSyncEntity.STATUS_CONFLICT,
                    lastSyncedAt = Instant.now()
                )
            )
        )
        coEvery { gameRepository.getByIdsBatched(listOf(1L)) } returns listOf(game)

        val vm = build()
        backgroundScope.launch { vm.uiState.collect {} }
        advanceUntilIdle()
        val row = vm.uiState.value.gameRows.single()

        assertEquals(listOf("Slot 1"), row.slots.map { it.channelDisplay })
    }

    @Test
    fun `in progress rows surface PENDING and IN_PROGRESS ops`() = runTest(testDispatcher) {
        val queueState = MutableStateFlow(
            SyncQueueState(
                operations = listOf(
                    SyncOperation(
                        gameId = 1, gameName = "A", coverPath = null,
                        direction = SyncDirection.UPLOAD, status = SyncStatus.IN_PROGRESS, progress = 0.5f
                    ),
                    SyncOperation(
                        gameId = 2, gameName = "B", coverPath = null,
                        direction = SyncDirection.DOWNLOAD, status = SyncStatus.COMPLETED, progress = 1f
                    )
                )
            )
        )
        every { syncQueueManager.state } returns queueState
        coEvery { gameRepository.getByIdsBatched(listOf(1L, 2L)) } returns listOf(makeGame(1, "A"), makeGame(2, "B"))

        val vm = build()
        backgroundScope.launch { vm.uiState.collect {} }
        advanceUntilIdle()
        val state = vm.uiState.value
        assertEquals(1, state.inProgressRows.size)
        assertEquals(SyncDirection.UPLOAD, state.inProgressRows.single().direction)
    }

    @Test
    fun `confirm on focused attention row dispatches SKIP by default`() = runTest(testDispatcher) {
        val conflict = PendingConflictEntity(
            id = 7, gameId = 42, rommSaveId = 99, fileName = "save.dat",
            slot = "Slot 1", emulator = "duckstation",
            localUpdatedAt = Instant.now(), serverUpdatedAt = Instant.now()
        )
        every { conflictResolutionService.observeOpenConflicts(any()) } returns flowOf(listOf(conflict))
        coEvery { gameRepository.getByIdsBatched(any()) } returns listOf(makeGame(42, "P5"))

        val vm = build()
        backgroundScope.launch { vm.uiState.collect {} }
        advanceUntilIdle()

        var navTarget: Long? = null
        val handler = vm.createInputHandler(onBack = {}, onNavigateToGame = { navTarget = it })
        handler.onConfirm()
        advanceUntilIdle()

        coVerify { conflictResolutionService.resolveById(conflict.id, ConflictResolution.SKIP) }
        assertEquals(null, navTarget)
    }

    @Test
    fun `D-pad left cycles Skip to Keep Server then Keep Local then clamps`() = runTest(testDispatcher) {
        val conflict = PendingConflictEntity(
            id = 7, gameId = 42, rommSaveId = 99, fileName = "save.dat",
            slot = "Slot 1", emulator = "duckstation",
            localUpdatedAt = Instant.now(), serverUpdatedAt = Instant.now()
        )
        every { conflictResolutionService.observeOpenConflicts(any()) } returns flowOf(listOf(conflict))
        coEvery { gameRepository.getByIdsBatched(any()) } returns listOf(makeGame(42, "P5"))

        val vm = build()
        backgroundScope.launch { vm.uiState.collect {} }
        advanceUntilIdle()

        val handler = vm.createInputHandler(onBack = {}, onNavigateToGame = {})
        assertEquals(AttentionAction.SKIP, vm.uiState.value.attentionAction)
        handler.onLeft()
        advanceUntilIdle()
        assertEquals(AttentionAction.KEEP_SERVER, vm.uiState.value.attentionAction)
        handler.onLeft()
        advanceUntilIdle()
        assertEquals(AttentionAction.KEEP_LOCAL, vm.uiState.value.attentionAction)
        // Clamped at the left edge - stays on KEEP_LOCAL
        handler.onLeft()
        advanceUntilIdle()
        assertEquals(AttentionAction.KEEP_LOCAL, vm.uiState.value.attentionAction)

        handler.onConfirm()
        advanceUntilIdle()
        coVerify { conflictResolutionService.resolveById(conflict.id, ConflictResolution.KEEP_LOCAL) }
    }

    @Test
    fun `a second tap on a conflict that is already resolved never answers the next one`() = runTest(testDispatcher) {
        fun conflict(id: Long, gameId: Long) = PendingConflictEntity(
            id = id, gameId = gameId, rommSaveId = 90 + id, fileName = "save.dat",
            slot = "Slot 1", emulator = "duckstation",
            localUpdatedAt = Instant.now(), serverUpdatedAt = Instant.now()
        )
        val first = conflict(7, 42)
        val second = conflict(8, 43)
        val open = kotlinx.coroutines.flow.MutableStateFlow(listOf(first, second))
        every { conflictResolutionService.observeOpenConflicts(any()) } returns open
        coEvery { gameRepository.getByIdsBatched(any()) } returns listOf(makeGame(42, "P5"), makeGame(43, "P4"))

        val vm = build()
        backgroundScope.launch { vm.uiState.collect {} }
        advanceUntilIdle()
        val tappedKey = vm.uiState.value.attentionRows.first { it.conflictId == 7L }.key

        vm.resolveFocusedAttention(AttentionAction.KEEP_LOCAL, tappedKey)
        advanceUntilIdle()
        open.value = listOf(second)
        advanceUntilIdle()
        vm.resolveFocusedAttention(AttentionAction.KEEP_LOCAL, tappedKey)
        advanceUntilIdle()

        coVerify(exactly = 1) { conflictResolutionService.resolveById(first.id, ConflictResolution.KEEP_LOCAL) }
        coVerify(exactly = 0) { conflictResolutionService.resolveById(second.id, any()) }
    }

    @Test
    fun `tapping a game row focuses it, again opens its saves, and again opens the game`() = runTest(testDispatcher) {
        every { saveSyncRepository.observeSaveRows(any()) } returns flowOf(
            listOf(
                SaveSyncEntity(id = 1L, gameId = 5L, rommId = 5L, emulatorId = "e", channelName = null, syncStatus = SaveSyncEntity.STATUS_SYNCED),
                SaveSyncEntity(id = 2L, gameId = 6L, rommId = 6L, emulatorId = "e", channelName = null, syncStatus = SaveSyncEntity.STATUS_SYNCED)
            )
        )
        coEvery { gameRepository.getByIdsBatched(any()) } returns listOf(makeGame(5, "X"), makeGame(6, "Y"))

        val vm = build()
        backgroundScope.launch { vm.uiState.collect {} }
        advanceUntilIdle()
        backgroundScope.launch { vm.saveDetail.collect {} }
        val target = vm.uiState.value.gameRows.first { it.gameId == 6L }
        var navTarget: Long? = null

        vm.tapGameRow(target) { navTarget = it }
        advanceUntilIdle()
        assertEquals(null, navTarget)
        assertEquals(target.key, vm.uiState.value.focusedRow?.key)

        vm.tapGameRow(target) { navTarget = it }
        advanceUntilIdle()
        assertEquals(null, navTarget)
        assertEquals(0, vm.saveDetail.value.focusedEntry)

        vm.tapGameRow(target) { navTarget = it }
        assertEquals(6L, navTarget)
    }

    @Test
    fun `confirm on a game row opens its saves and confirm there navigates to game`() = runTest(testDispatcher) {
        every { saveSyncRepository.observeSaveRows(any()) } returns flowOf(
            listOf(
                SaveSyncEntity(
                    id = 1L, gameId = 5L, rommId = 5L, emulatorId = "e", channelName = null,
                    syncStatus = SaveSyncEntity.STATUS_SYNCED
                )
            )
        )
        coEvery { gameRepository.getByIdsBatched(listOf(5L)) } returns listOf(makeGame(5, "X"))

        val vm = build()
        backgroundScope.launch { vm.uiState.collect {} }
        advanceUntilIdle()

        var navTarget: Long? = null
        val handler = vm.createInputHandler(onBack = {}, onNavigateToGame = { navTarget = it })
        handler.onConfirm()
        advanceUntilIdle()
        assertEquals(null, navTarget)

        handler.onConfirm()
        advanceUntilIdle()
        assertEquals(5L, navTarget)
    }

    @Test
    fun `other devices row starts collapsed below the first game and confirm toggles it`() = runTest(testDispatcher) {
        every { syncPreferencesRepository.preferences } returns flowOf(SyncPreferences(rommDeviceId = "this-device"))
        every { saveSyncRepository.observeSaveRows(any()) } returns flowOf(
            listOf(
                SaveSyncEntity(
                    id = 1L, gameId = 5L, rommId = 5L, emulatorId = "e", channelName = null,
                    syncStatus = SaveSyncEntity.STATUS_SYNCED
                )
            )
        )
        every { saveSyncRepository.observeSaveCountsByDevice(any()) } returns flowOf(
            listOf(com.nendo.argosy.data.local.dao.SaveCountByDevice("odin", "ayn Odin3", 4, Instant.now()))
        )
        coEvery { romMRepository.getRegisteredDevices() } returns listOf(
            com.nendo.argosy.data.remote.romm.RomMDevice("odin", "ayn Odin3", "android", "argosy", "2.3")
        )
        coEvery { gameRepository.getByIdsBatched(listOf(5L)) } returns listOf(makeGame(5, "X"))

        val vm = build()
        backgroundScope.launch { vm.uiState.collect {} }
        advanceUntilIdle()

        val state = vm.uiState.value
        assertEquals(com.nendo.argosy.domain.model.DeviceKind.HANDHELD_HORIZONTAL, state.otherDevices.single().kind)
        assertTrue(state.focusedRow is GameSaveRow)
        assertEquals(false, state.otherDevicesExpanded)

        val handler = vm.createInputHandler(onBack = {}, onNavigateToGame = {})
        handler.onUp()
        advanceUntilIdle()
        assertEquals(OtherDevicesRow, vm.uiState.value.focusedRow)

        handler.onConfirm()
        advanceUntilIdle()
        assertTrue(vm.uiState.value.otherDevicesExpanded)

        handler.onConfirm()
        advanceUntilIdle()
        assertEquals(false, vm.uiState.value.otherDevicesExpanded)
    }

    @Test
    fun `opening a two-playthrough game focuses the playthrough choice, not a save`() = runTest(testDispatcher) {
        givenTwoSlotGame()
        val vm = build()

        openedDetail(vm)

        val detail = vm.saveDetail.value
        assertEquals(1L, detail.gameId)
        assertTrue(detail.playthroughFocused)
        assertEquals(null, detail.focusedEntry)
        assertEquals(0, detail.playthroughIndex)
    }

    @Test
    fun `down from the playthrough choice lands on the first save`() = runTest(testDispatcher) {
        givenTwoSlotGame()
        val vm = build()
        val handler = openedDetail(vm)

        assertEquals(InputResult.HANDLED, handler.onDown())
        advanceUntilIdle()

        val detail = vm.saveDetail.value
        assertEquals(false, detail.playthroughFocused)
        assertEquals(0, detail.focusedEntry)
        assertEquals(InputResult.handled(SoundType.BOUNDARY), handler.onDown())
    }

    @Test
    fun `right on the playthrough choice selects the second playthrough`() = runTest(testDispatcher) {
        givenTwoSlotGame()
        val vm = build()
        val handler = openedDetail(vm)

        assertEquals(InputResult.HANDLED, handler.onRight())
        advanceUntilIdle()

        val detail = vm.saveDetail.value
        assertEquals(1, detail.playthroughIndex)
        assertTrue(detail.playthroughFocused)
        assertEquals(InputResult.handled(SoundType.BOUNDARY), handler.onRight())
    }

    @Test
    fun `confirm on the playthrough choice raises a picker request and stays on the screen`() = runTest(testDispatcher) {
        givenTwoSlotGame()
        val vm = build()
        var navTarget: Long? = null
        val handler = openedDetail(vm) { navTarget = it }
        assertEquals(0, vm.saveDetail.value.pickerRequest)

        assertEquals(InputResult.HANDLED, handler.onConfirm())
        advanceUntilIdle()

        assertEquals(1, vm.saveDetail.value.pickerRequest)
        assertEquals(null, navTarget)
    }

    @Test
    fun `shoulder buttons step playthroughs on the pane when Quick Navigation is off`() = runTest(testDispatcher) {
        givenTwoSlotGame()
        val vm = build()
        backgroundScope.launch { vm.uiState.collect {} }
        backgroundScope.launch { vm.saveDetail.collect {} }
        advanceUntilIdle()
        val handler = vm.createInputHandler(onBack = {}, onNavigateToGame = {})

        assertEquals(InputResult.HANDLED, handler.onNextSection())
        advanceUntilIdle()
        assertEquals(1, vm.saveDetail.value.playthroughIndex)

        assertEquals(InputResult.HANDLED, handler.onPrevSection())
        advanceUntilIdle()
        assertEquals(0, vm.saveDetail.value.playthroughIndex)
    }

    @Test
    fun `shoulder buttons are left to Quick Navigation while the pane shows`() = runTest(testDispatcher) {
        quickNavigationEnabled.value = true
        givenTwoSlotGame()
        val vm = build()
        backgroundScope.launch { vm.uiState.collect {} }
        backgroundScope.launch { vm.saveDetail.collect {} }
        advanceUntilIdle()
        val handler = vm.createInputHandler(onBack = {}, onNavigateToGame = {})

        assertEquals(InputResult.UNHANDLED, handler.onNextSection())
        assertEquals(InputResult.UNHANDLED, handler.onPrevSection())

        handler.onConfirm()
        advanceUntilIdle()
        assertTrue(vm.saveDetail.value.playthroughFocused)
        assertEquals(InputResult.UNHANDLED, handler.onNextSection())
        advanceUntilIdle()
        assertEquals(0, vm.saveDetail.value.playthroughIndex)
    }

    @Test
    fun `shoulder buttons step playthroughs in the drawer even under Quick Navigation`() = runTest(testDispatcher) {
        quickNavigationEnabled.value = true
        givenTwoSlotGame()
        val vm = build()
        vm.setPaneVisible(false)
        backgroundScope.launch { vm.uiState.collect {} }
        backgroundScope.launch { vm.saveDetail.collect {} }
        advanceUntilIdle()
        val handler = vm.createInputHandler(onBack = {}, onNavigateToGame = {})
        assertEquals(InputResult.UNHANDLED, handler.onNextSection())

        handler.onConfirm()
        advanceUntilIdle()
        assertTrue(vm.saveDetail.value.isFocused)

        assertEquals(InputResult.HANDLED, handler.onNextSection())
        advanceUntilIdle()
        assertEquals(1, vm.saveDetail.value.playthroughIndex)
        assertEquals(InputResult.handled(SoundType.BOUNDARY), handler.onNextSection())

        assertEquals(InputResult.HANDLED, handler.onPrevSection())
        advanceUntilIdle()
        assertEquals(0, vm.saveDetail.value.playthroughIndex)
    }

    @Test
    fun `a single-playthrough game opens on its first save`() = runTest(testDispatcher) {
        every { saveSyncRepository.observeSaveRows(any()) } returns flowOf(
            listOf(
                SaveSyncEntity(
                    id = 1L, gameId = 5L, rommId = 5L, emulatorId = "e", channelName = null,
                    syncStatus = SaveSyncEntity.STATUS_SYNCED
                )
            )
        )
        coEvery { gameRepository.getByIdsBatched(listOf(5L)) } returns listOf(makeGame(5, "X"))
        val vm = build()

        openedDetail(vm)

        val detail = vm.saveDetail.value
        assertEquals(false, detail.playthroughFocused)
        assertEquals(0, detail.focusedEntry)
    }

    private fun build(): SaveSyncViewModel = SaveSyncViewModel(
        context = mockk<android.content.Context>(relaxed = true),
        syncQueueManager = syncQueueManager,
        syncPreferencesRepository = syncPreferencesRepository,
        romMRepository = romMRepository,
        conflictResolutionService = conflictResolutionService,
        saveSyncRepository = saveSyncRepository,
        saveAccessNotices = com.nendo.argosy.data.sync.SaveAccessNotices(),
        gameActivityRepository = mockk(relaxed = true),
        syncCoordinator = mockk(relaxed = true),
        gameRepository = gameRepository,
        getUnifiedSaves = getUnifiedSaves,
        quickNavigation = quickNavigation,
        versionNames = versionNames
    )

    private fun givenTwoSlotGame() {
        every { saveSyncRepository.observeSaveRows(any()) } returns flowOf(
            listOf(
                SaveSyncEntity(
                    id = 100L,
                    gameId = 1L,
                    rommId = 1L,
                    emulatorId = "snes9x",
                    channelName = "Slot 1",
                    syncStatus = SaveSyncEntity.STATUS_SYNCED,
                    lastSyncedAt = Instant.now().minusSeconds(600)
                ),
                SaveSyncEntity(
                    id = 101L,
                    gameId = 1L,
                    rommId = 1L,
                    emulatorId = "snes9x",
                    channelName = "Slot 2",
                    syncStatus = SaveSyncEntity.STATUS_SYNCED,
                    lastSyncedAt = Instant.now()
                )
            )
        )
        coEvery { gameRepository.getByIdsBatched(listOf(1L)) } returns listOf(makeGame(1L, "Chrono Trigger"))
    }

    private fun TestScope.openedDetail(vm: SaveSyncViewModel, onNavigateToGame: (Long) -> Unit = {}): InputHandler {
        backgroundScope.launch { vm.uiState.collect {} }
        backgroundScope.launch { vm.saveDetail.collect {} }
        advanceUntilIdle()
        val handler = vm.createInputHandler(onBack = {}, onNavigateToGame = onNavigateToGame)
        handler.onConfirm()
        advanceUntilIdle()
        return handler
    }

    private fun makeGame(id: Long, title: String): GameEntity = GameEntity(
        id = id,
        platformId = 1L,
        platformSlug = "psp",
        title = title,
        sortTitle = title,
        localPath = "/tmp/$title.iso",
        rommId = id,
        igdbId = null,
        source = GameSource.ROMM_SYNCED
    )
}
