package com.nendo.argosy.ui.screens.gamedetail.delegates

import com.nendo.argosy.data.local.dao.RommSteamGameDao
import com.nendo.argosy.data.local.entity.GameEntity
import com.nendo.argosy.data.local.entity.RommSteamGameEntity
import com.nendo.argosy.data.local.entity.SaveCacheEntity
import com.nendo.argosy.data.local.entity.SteamAccountEntity
import com.nendo.argosy.data.model.GameSource
import com.nendo.argosy.data.platform.LocalPlatformIds
import com.nendo.argosy.data.preferences.SyncPreferences
import com.nendo.argosy.data.preferences.SyncPreferencesRepository
import com.nendo.argosy.data.remote.romm.RomMSteamBinding
import com.nendo.argosy.data.remote.romm.SteamBindingGap
import com.nendo.argosy.data.repository.GameRepository
import com.nendo.argosy.data.repository.SaveCacheManager
import com.nendo.argosy.data.steam.SteamAuthManager
import com.nendo.argosy.data.steam.SteamConnectionManager
import com.nendo.argosy.data.sync.steam.SteamBackupOutcome
import com.nendo.argosy.data.sync.steam.SteamBackupTrigger
import com.nendo.argosy.data.sync.steam.SteamSaveBackupService
import com.nendo.argosy.data.sync.steam.SteamSaveBackupUploader
import com.nendo.argosy.ui.screens.gamedetail.MoreOptionAction
import com.nendo.argosy.ui.screens.gamedetail.MoreOptionsContext
import com.nendo.argosy.ui.screens.gamedetail.buildMoreOptions
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

class SteamBackupsDelegateTest {

    private val records = MutableStateFlow<List<RommSteamGameEntity>>(emptyList())
    private val signedIn = MutableStateFlow(true)
    private val account = mockk<SteamAccountEntity>()
    private val games = mutableMapOf<Long, GameEntity>()
    private val caches = MutableStateFlow<List<SaveCacheEntity>>(emptyList())

    private val steamGameDao = mockk<RommSteamGameDao>().also { dao ->
        coEvery { dao.getBySteamAppId(OWNER, any()) } answers {
            records.value.firstOrNull { it.steamAppId == secondArg<Long>() }
        }
        every { dao.observeBySteamAppId(OWNER, any()) } answers {
            val appId = secondArg<Long>()
            records.map { all -> all.firstOrNull { it.steamAppId == appId } }
        }
    }
    private val syncPreferences = mockk<SyncPreferencesRepository>().also { prefs ->
        coEvery { prefs.getRommUserId() } returns OWNER
        every { prefs.preferences } returns flowOf(SyncPreferences(rommUserId = OWNER))
    }
    private val auth = mockk<SteamAuthManager>().also { manager ->
        coEvery { manager.getActiveAccount() } answers { account.takeIf { signedIn.value } }
        every { manager.observeActiveAccount() } returns signedIn.map { if (it) account else null }
    }
    private val gameRepository = mockk<GameRepository>().also { repo ->
        coEvery { repo.getById(any()) } answers { games[firstArg()] }
    }
    private val saveCacheManager = mockk<SaveCacheManager>(relaxed = true).also { manager ->
        every { manager.getCachesForGame(any()) } returns caches
    }
    private val backupService = mockk<SteamSaveBackupService>()
    private val steamConnection = mockk<SteamConnectionManager>().also { connection ->
        every { connection.warm() } returns Unit
    }

    private val delegate = SteamBackupsDelegate(
        gameRepository = gameRepository,
        binding = RomMSteamBinding(steamGameDao, auth, syncPreferences),
        saveCacheManager = saveCacheManager,
        backupService = backupService,
        steamConnection = steamConnection,
        notificationManager = mockk(relaxed = true),
        soundManager = mockk(relaxed = true)
    )

    private fun game(id: Long, source: GameSource, appId: Long = APP_ID) = GameEntity(
        id = id,
        platformId = LocalPlatformIds.STEAM,
        platformSlug = "steam",
        title = "Game $id",
        sortTitle = "game $id",
        localPath = null,
        rommId = null,
        igdbId = null,
        steamAppId = appId,
        source = source
    ).also { games[id] = it }

    private fun record(appId: Long = APP_ID) {
        records.value = records.value + RommSteamGameEntity(
            ownerUserId = OWNER,
            rommId = 50L,
            steamAppId = appId,
            name = "Portal",
            rommPlatformId = 9L
        )
    }

    private fun cache(id: Long, cachedAt: Long, emulatorId: String = STEAM_CLOUD, size: Long = 1024L) = SaveCacheEntity(
        id = id,
        gameId = STEAM_GAME_ID,
        emulatorId = emulatorId,
        cachedAt = Instant.ofEpochMilli(cachedAt),
        saveSize = size,
        cachePath = "cache/$id.zip"
    )

    private fun TestScope.bound(gameId: Long) {
        delegate.bind(backgroundScope, gameId)
        runCurrent()
    }

    @Test
    fun `a steam row with a record offers its backups`() = runTest {
        game(STEAM_GAME_ID, GameSource.STEAM)
        record()

        bound(STEAM_GAME_ID)

        assertTrue(delegate.state.value.isAvailable)
    }

    @Test
    fun `a steam row without a record offers nothing`() = runTest {
        game(STEAM_GAME_ID, GameSource.STEAM)
        record(appId = OTHER_APP_ID)

        bound(STEAM_GAME_ID)

        assertFalse(delegate.state.value.isAvailable)
    }

    @Test
    fun `a gog row reusing the app id offers nothing`() = runTest {
        game(GOG_GAME_ID, GameSource.GAMENATIVE)
        record()

        bound(GOG_GAME_ID)

        assertFalse(delegate.state.value.isAvailable)
    }

    @Test
    fun `signing out of steam hides the entry and closes an open list`() = runTest {
        game(STEAM_GAME_ID, GameSource.STEAM)
        record()
        bound(STEAM_GAME_ID)
        delegate.open()
        runCurrent()
        assertTrue(delegate.state.value.visible)

        signedIn.value = false
        runCurrent()

        assertFalse(delegate.state.value.isAvailable)
        assertFalse(delegate.state.value.visible)
    }

    @Test
    fun `the entry is in more options only while the game resolves`() {
        assertTrue(buildMoreOptions(MoreOptionsContext(isSteamGame = true, hasSteamBackups = true)).contains(MoreOptionAction.SteamBackups))
        assertFalse(buildMoreOptions(MoreOptionsContext(isSteamGame = true, hasSteamBackups = false)).contains(MoreOptionAction.SteamBackups))
    }

    @Test
    fun `opening is refused while the game does not resolve`() = runTest {
        game(STEAM_GAME_ID, GameSource.STEAM)
        bound(STEAM_GAME_ID)

        delegate.open()
        runCurrent()

        assertFalse(delegate.state.value.visible)
        verify(exactly = 0) { steamConnection.warm() }
    }

    @Test
    fun `opening the list warms the steam connection`() = runTest {
        game(STEAM_GAME_ID, GameSource.STEAM)
        record()
        bound(STEAM_GAME_ID)
        verify(exactly = 0) { steamConnection.warm() }

        delegate.open()
        runCurrent()

        assertTrue(delegate.state.value.visible)
        verify(exactly = 1) { steamConnection.warm() }
    }

    @Test
    fun `rows are steam cloud backups only, newest first`() {
        val rows = steamBackupRows(
            listOf(
                cache(id = 1, cachedAt = 1_000),
                cache(id = 2, cachedAt = 3_000),
                cache(id = 3, cachedAt = 5_000, emulatorId = "retroarch"),
                cache(id = 4, cachedAt = 2_000),
                cache(id = 5, cachedAt = 3_000)
            )
        )

        assertEquals(listOf(5L, 2L, 4L, 1L), rows.map { it.cacheId })
    }

    @Test
    fun `the list shows the cached backups with their time and size`() = runTest {
        game(STEAM_GAME_ID, GameSource.STEAM)
        record()
        caches.value = listOf(cache(id = 7, cachedAt = 9_000, size = 4096))
        bound(STEAM_GAME_ID)

        delegate.open()
        runCurrent()

        val state = delegate.state.value
        assertFalse(state.isLoading)
        assertEquals(listOf(SteamBackupRowUi(cacheId = 7, cachedAtMillis = 9_000, sizeBytes = 4096)), state.backups)
    }

    @Test
    fun `deleting asks first, then removes only the chosen cached backup`() = runTest {
        game(STEAM_GAME_ID, GameSource.STEAM)
        record()
        caches.value = listOf(cache(id = 1, cachedAt = 1_000), cache(id = 2, cachedAt = 2_000))
        bound(STEAM_GAME_ID)
        delegate.open()
        runCurrent()

        delegate.moveFocus(2)
        assertTrue(delegate.requestDeleteFocused())
        runCurrent()
        assertEquals(1L, delegate.state.value.pendingDelete?.cacheId)
        coVerify(exactly = 0) { saveCacheManager.deleteCachedSave(any()) }

        delegate.confirmFocused()
        runCurrent()

        assertNull(delegate.state.value.pendingDelete)
        coVerify(exactly = 1) { saveCacheManager.deleteCachedSave(1L) }
        coVerify(exactly = 0) { saveCacheManager.deleteCachedSave(2L) }
        coVerify(exactly = 0) { backupService.backup(any(), any()) }
    }

    @Test
    fun `confirming a backup row only focuses it and never starts a delete`() = runTest {
        game(STEAM_GAME_ID, GameSource.STEAM)
        record()
        caches.value = listOf(cache(id = 1, cachedAt = 1_000), cache(id = 2, cachedAt = 2_000))
        bound(STEAM_GAME_ID)
        delegate.open()
        runCurrent()

        delegate.confirmAt(2)
        assertFalse(delegate.confirmFocused())
        runCurrent()

        assertEquals(2, delegate.state.value.focusIndex)
        assertNull(delegate.state.value.pendingDelete)
        coVerify(exactly = 0) { saveCacheManager.deleteCachedSave(any()) }
        coVerify(exactly = 0) { backupService.backup(any(), any()) }
    }

    @Test
    fun `the row delete affordance asks about that row`() = runTest {
        game(STEAM_GAME_ID, GameSource.STEAM)
        record()
        caches.value = listOf(cache(id = 1, cachedAt = 1_000), cache(id = 2, cachedAt = 2_000))
        bound(STEAM_GAME_ID)
        delegate.open()
        runCurrent()

        delegate.requestDeleteAt(1)

        assertEquals(1, delegate.state.value.focusIndex)
        assertEquals(2L, delegate.state.value.pendingDelete?.cacheId)
        coVerify(exactly = 0) { saveCacheManager.deleteCachedSave(any()) }
    }

    @Test
    fun `delete is refused on the back up now row`() = runTest {
        game(STEAM_GAME_ID, GameSource.STEAM)
        record()
        caches.value = listOf(cache(id = 1, cachedAt = 1_000))
        bound(STEAM_GAME_ID)
        delegate.open()
        runCurrent()

        assertFalse(delegate.requestDeleteFocused())
        assertNull(delegate.state.value.pendingDelete)
    }

    @Test
    fun `backing out of the confirmation deletes nothing and keeps the list open`() = runTest {
        game(STEAM_GAME_ID, GameSource.STEAM)
        record()
        caches.value = listOf(cache(id = 1, cachedAt = 1_000))
        bound(STEAM_GAME_ID)
        delegate.open()
        runCurrent()
        delegate.requestDeleteAt(1)

        delegate.dismiss()
        runCurrent()

        assertNull(delegate.state.value.pendingDelete)
        assertTrue(delegate.state.value.visible)
        coVerify(exactly = 0) { saveCacheManager.deleteCachedSave(any()) }
    }

    @Test
    fun `back up now runs a manual backup and shows its result`() = runTest {
        game(STEAM_GAME_ID, GameSource.STEAM)
        record()
        coEvery { backupService.backup(STEAM_GAME_ID, SteamBackupTrigger.MANUAL) } returns SteamBackupOutcome.UNCHANGED
        bound(STEAM_GAME_ID)
        delegate.open()
        runCurrent()

        delegate.confirmAt(SteamBackupsState.BACK_UP_NOW_INDEX)
        assertTrue(delegate.state.value.isBackingUp)
        runCurrent()

        assertFalse(delegate.state.value.isBackingUp)
        assertEquals(SteamBackupResult.ALREADY_CURRENT, delegate.state.value.lastResult)
        coVerify(exactly = 1) { backupService.backup(STEAM_GAME_ID, SteamBackupTrigger.MANUAL) }
    }

    @Test
    fun `a backup that throws reads as failed`() = runTest {
        game(STEAM_GAME_ID, GameSource.STEAM)
        record()
        coEvery { backupService.backup(any(), any()) } throws IllegalStateException("boom")
        bound(STEAM_GAME_ID)
        delegate.open()
        runCurrent()

        delegate.backUpNow()
        runCurrent()

        assertEquals(SteamBackupResult.FAILED, delegate.state.value.lastResult)
        assertFalse(delegate.state.value.isBackingUp)
    }

    @Test
    fun `a backup that finds no binding names what is missing`() = runTest {
        game(STEAM_GAME_ID, GameSource.STEAM)
        record()
        coEvery { backupService.backup(STEAM_GAME_ID, SteamBackupTrigger.MANUAL) } returns SteamBackupOutcome.NOT_BOUND
        bound(STEAM_GAME_ID)
        delegate.open()
        runCurrent()

        records.value = emptyList()
        runCurrent()
        delegate.backUpNow()
        runCurrent()
        assertEquals(SteamBackupResult.NOT_ON_SERVER, delegate.state.value.lastResult)

        signedIn.value = false
        delegate.backUpNow()
        runCurrent()
        assertEquals(SteamBackupResult.STEAM_NOT_CONNECTED, delegate.state.value.lastResult)
    }

    @Test
    fun `every binding gap maps to a result with its own next step`() {
        val expected = mapOf(
            SteamBindingGap.STEAM_SIGNED_OUT to SteamBackupResult.STEAM_NOT_CONNECTED,
            SteamBindingGap.ROMM_SIGNED_OUT to SteamBackupResult.ROMM_SIGNED_OUT,
            SteamBindingGap.NO_SERVER_RECORD to SteamBackupResult.NOT_ON_SERVER,
            SteamBindingGap.NOT_A_STEAM_GAME to SteamBackupResult.STEAM_NOT_CONNECTED
        )

        assertEquals(SteamBindingGap.entries.toSet(), expected.keys)
        expected.forEach { (gap, result) -> assertEquals(gap.name, result, gap.toResult()) }
        assertEquals(SteamBackupResult.STEAM_NOT_CONNECTED, (null as SteamBindingGap?).toResult())
    }

    @Test
    fun `every backup outcome maps to the result the user reads`() {
        val expected = mapOf(
            SteamBackupOutcome.BACKED_UP to SteamBackupResult.BACKED_UP,
            SteamBackupOutcome.UNCHANGED to SteamBackupResult.ALREADY_CURRENT,
            SteamBackupOutcome.NOTHING_TO_BACK_UP to SteamBackupResult.NO_CLOUD_FILES,
            SteamBackupOutcome.BUSY to SteamBackupResult.IN_PROGRESS,
            SteamBackupOutcome.NOT_BOUND to SteamBackupResult.STEAM_NOT_CONNECTED,
            SteamBackupOutcome.CLOUD_READ_FAILED to SteamBackupResult.CLOUD_READ_FAILED,
            SteamBackupOutcome.CACHE_FAILED to SteamBackupResult.CACHE_FAILED,
            SteamBackupOutcome.UPLOAD_FAILED to SteamBackupResult.UPLOAD_FAILED
        )

        assertEquals(SteamBackupOutcome.entries.toSet(), expected.keys)
        expected.forEach { (outcome, result) -> assertEquals(outcome.name, result, outcome.toResult()) }
    }

    private companion object {
        const val STEAM_GAME_ID = 1L
        const val GOG_GAME_ID = 2L
        const val APP_ID = 620L
        const val OTHER_APP_ID = 730L
        const val OWNER = 5L
        const val STEAM_CLOUD = SteamSaveBackupUploader.STEAM_CLOUD_EMULATOR
    }
}
