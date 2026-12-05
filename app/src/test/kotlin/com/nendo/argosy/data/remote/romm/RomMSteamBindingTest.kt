package com.nendo.argosy.data.remote.romm

import com.nendo.argosy.data.local.dao.RommSteamGameDao
import com.nendo.argosy.data.local.entity.GameEntity
import com.nendo.argosy.data.local.entity.RommSteamGameEntity
import com.nendo.argosy.data.local.entity.SteamAccountEntity
import com.nendo.argosy.data.model.GameSource
import com.nendo.argosy.data.platform.LocalPlatformIds
import com.nendo.argosy.data.steam.SteamAuthManager
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class RomMSteamBindingTest {

    private val records = MutableStateFlow<List<RommSteamGameEntity>>(emptyList())
    private val account = mockk<SteamAccountEntity>()
    private val signedIn = MutableStateFlow(true)

    private val steamGameDao = mockk<RommSteamGameDao>().also { dao ->
        coEvery { dao.getBySteamAppId(any()) } answers { records.value.firstOrNull { it.steamAppId == firstArg<Long>() } }
        every { dao.observeBySteamAppId(any()) } answers {
            val appId = firstArg<Long>()
            records.map { all -> all.firstOrNull { it.steamAppId == appId } }
        }
    }
    private val auth = mockk<SteamAuthManager>().also { manager ->
        coEvery { manager.getActiveAccount() } answers { account.takeIf { signedIn.value } }
        every { manager.observeActiveAccount() } returns signedIn.map { if (it) account else null }
    }
    private val binding = RomMSteamBinding(steamGameDao, auth)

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

    private fun record(rommId: Long, appId: Long) =
        RommSteamGameEntity(rommId = rommId, steamAppId = appId, name = "Game $appId", rommPlatformId = 9L)
            .also { records.value = records.value + it }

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
}
