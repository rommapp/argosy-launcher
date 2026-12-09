package com.nendo.argosy.data.remote.romm

import com.nendo.argosy.data.local.dao.RommSteamGameDao
import com.nendo.argosy.data.local.entity.GameEntity
import com.nendo.argosy.data.local.entity.RommSteamGameEntity
import com.nendo.argosy.data.local.entity.SteamAccountEntity
import com.nendo.argosy.data.model.GameSource
import com.nendo.argosy.data.platform.LocalPlatformIds
import com.nendo.argosy.data.preferences.SyncPreferences
import com.nendo.argosy.data.preferences.SyncPreferencesRepository
import com.nendo.argosy.data.steam.SteamAuthManager
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class RomMSteamBindingTest {

    private val records = MutableStateFlow<List<RommSteamGameEntity>>(emptyList())
    private val account = mockk<SteamAccountEntity>()
    private val signedIn = MutableStateFlow(true)
    private val rommOwner = MutableStateFlow<Long?>(OWNER)

    private val steamGameDao = mockk<RommSteamGameDao>().also { dao ->
        coEvery { dao.getBySteamAppId(any(), any()) } answers {
            records.value.firstOrNull { it.ownerUserId == firstArg<Long>() && it.steamAppId == secondArg<Long>() }
        }
        every { dao.observeBySteamAppId(any(), any()) } answers {
            val owner = firstArg<Long>()
            val appId = secondArg<Long>()
            records.map { all -> all.firstOrNull { it.ownerUserId == owner && it.steamAppId == appId } }
        }
    }
    private val auth = mockk<SteamAuthManager>().also { manager ->
        coEvery { manager.getActiveAccount() } answers { account.takeIf { signedIn.value } }
        every { manager.observeActiveAccount() } returns signedIn.map { if (it) account else null }
    }
    private val syncPreferences = mockk<SyncPreferencesRepository>().also { prefs ->
        coEvery { prefs.getRommUserId() } answers { rommOwner.value }
        every { prefs.preferences } returns rommOwner.map { SyncPreferences(rommUserId = it) }
    }
    private val binding = RomMSteamBinding(steamGameDao, auth, syncPreferences)

    private fun game(appId: Long?, source: GameSource) = GameEntity(
        id = 1L,
        platformId = LocalPlatformIds.STEAM,
        platformSlug = "steam",
        title = "Game $appId",
        sortTitle = "game $appId",
        localPath = null,
        rommId = null,
        igdbId = null,
        steamAppId = appId,
        source = source
    )

    private fun record(rommId: Long, appId: Long, owner: Long = OWNER) =
        RommSteamGameEntity(
            ownerUserId = owner,
            rommId = rommId,
            steamAppId = appId,
            name = "Game $appId",
            rommPlatformId = 9L
        ).also { records.value = records.value + it }

    @Test
    fun `a steam row resolves to the record with its app id`() = runTest {
        val stored = record(rommId = 50, appId = 620)

        assertEquals(stored, binding.recordFor(game(appId = 620, source = GameSource.STEAM)))
    }

    @Test
    fun `a gog or droiddeck row reusing the app id never resolves`() = runTest {
        record(rommId = 50, appId = 620)

        assertNull(binding.recordFor(game(appId = 620, source = GameSource.GAMENATIVE)))
        assertNull(binding.recordFor(game(appId = 620, source = GameSource.DROIDDECK)))
        assertNull(binding.observeRecordFor(game(appId = 620, source = GameSource.GAMENATIVE)).first())
    }

    @Test
    fun `a steam row resolves to nothing while steam is signed out`() = runTest {
        record(rommId = 50, appId = 620)
        signedIn.value = false

        assertNull(binding.recordFor(game(appId = 620, source = GameSource.STEAM)))
        assertNull(binding.observeRecordFor(game(appId = 620, source = GameSource.STEAM)).first())
    }

    @Test
    fun `a steam row without a record resolves to nothing`() = runTest {
        record(rommId = 50, appId = 730)

        assertNull(binding.recordFor(game(appId = 620, source = GameSource.STEAM)))
    }

    @Test
    fun `the flow follows the record and the sign in`() = runTest {
        val steamRow = game(appId = 620, source = GameSource.STEAM)
        val flow = binding.observeRecordFor(steamRow)
        assertNull(flow.first())

        val stored = record(rommId = 50, appId = 620)
        assertEquals(stored, flow.first())

        signedIn.value = false
        assertNull(flow.first())
    }

    @Test
    fun `after an account switch only the incoming account's record resolves`() = runTest {
        val steamRow = game(appId = 620, source = GameSource.STEAM)
        val outgoing = record(rommId = 50, appId = 620, owner = OWNER)
        val incoming = record(rommId = 90, appId = 620, owner = OTHER_OWNER)
        val emitted = mutableListOf<RommSteamGameEntity?>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            binding.observeRecordFor(steamRow).toList(emitted)
        }
        assertEquals(listOf(outgoing), emitted)

        rommOwner.value = OTHER_OWNER
        runCurrent()

        assertEquals(listOf(outgoing, incoming), emitted)
        assertEquals(incoming, binding.recordFor(steamRow))

        rommOwner.value = null
        runCurrent()

        assertEquals(listOf(outgoing, incoming, null), emitted)
    }

    @Test
    fun `another account's record never resolves for the signed-in account`() = runTest {
        val steamRow = game(appId = 620, source = GameSource.STEAM)
        record(rommId = 50, appId = 620, owner = OTHER_OWNER)

        assertNull(binding.recordFor(steamRow))
        assertNull(binding.observeRecordFor(steamRow).first())
    }

    @Test
    fun `nothing resolves without a signed-in romm account`() = runTest {
        val steamRow = game(appId = 620, source = GameSource.STEAM)
        record(rommId = 50, appId = 620)
        rommOwner.value = null

        assertNull(binding.recordFor(steamRow))
        assertNull(binding.observeRecordFor(steamRow).first())
    }

    @Test
    fun `the gap names the first missing piece in the binding`() = runTest {
        val steamRow = game(appId = 620, source = GameSource.STEAM)

        assertEquals(SteamBindingGap.NO_SERVER_RECORD, binding.gapFor(steamRow))
        record(rommId = 50, appId = 620)
        assertNull(binding.gapFor(steamRow))
        rommOwner.value = null
        assertEquals(SteamBindingGap.ROMM_SIGNED_OUT, binding.gapFor(steamRow))
        signedIn.value = false
        assertEquals(SteamBindingGap.STEAM_SIGNED_OUT, binding.gapFor(steamRow))
        assertEquals(SteamBindingGap.NOT_A_STEAM_GAME, binding.gapFor(game(appId = 620, source = GameSource.GAMENATIVE)))
    }

    private companion object {
        const val OWNER = 5L
        const val OTHER_OWNER = 6L
    }
}
