package com.nendo.argosy.data.remote.romm

import com.nendo.argosy.data.local.dao.RommSteamGameDao
import com.nendo.argosy.data.local.entity.GameEntity
import com.nendo.argosy.data.local.entity.RommSteamGameEntity
import com.nendo.argosy.data.local.entity.SteamAccountEntity
import com.nendo.argosy.data.model.GameSource
import com.nendo.argosy.data.platform.LocalPlatformIds
import com.nendo.argosy.data.preferences.SyncPreferencesRepository
import com.nendo.argosy.data.steam.SteamAuthManager
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.coVerifyOrder
import io.mockk.every
import io.mockk.mockk
import io.mockk.slot
import kotlinx.coroutines.test.runTest
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.Buffer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import retrofit2.Response

class RomMSteamRecordsTest {

    private val api = mockk<RomMApi>()
    private var connected = true
    private var signedIn = true
    private var serverVersion = "5.3.0"
    private val connectionManager = mockk<RomMConnectionManager>().also { manager ->
        every { manager.getApi() } returns api
        every { manager.isConnected() } answers { connected }
        every { manager.getCapabilities() } answers { RomMCapabilities.from(serverVersion) }
    }
    private val apiClient = mockk<RomMApiClient>().also { client ->
        every { client.buildPhysicalSearchQueryParams(any(), any()) } answers {
            mapOf("platform_ids" to firstArg<Long>().toString(), "search_term" to secondArg<String>())
        }
    }
    private var rommOwner: Long? = OWNER
    private val stored = linkedMapOf<Long, RommSteamGameEntity>()
    private val steamGameDao = mockk<RommSteamGameDao>().also { dao ->
        coEvery { dao.put(any()) } answers {
            val record = firstArg<RommSteamGameEntity>()
            stored[record.steamAppId] = record
        }
        coEvery { dao.getBySteamAppId(OWNER, any()) } answers { stored[secondArg()] }
    }
    private val account = mockk<SteamAccountEntity>()
    private val auth = mockk<SteamAuthManager>().also { manager ->
        coEvery { manager.getActiveAccount() } answers { account.takeIf { signedIn } }
    }
    private val syncPreferences = mockk<SyncPreferencesRepository>().also { prefs ->
        coEvery { prefs.getRommUserId() } answers { rommOwner }
    }
    private val records = RomMSteamRecords(connectionManager, apiClient, steamGameDao, auth, syncPreferences)

    private val game = GameEntity(
        id = 1L,
        platformId = LocalPlatformIds.STEAM,
        platformSlug = "steam",
        title = "Portal",
        sortTitle = "portal",
        localPath = null,
        rommId = null,
        igdbId = null,
        steamAppId = 400L,
        source = GameSource.STEAM
    )

    private fun physical(id: Long, steamId: Long? = 400L, name: String = "Portal") = RomMRom(
        id = id,
        platformId = WIN_ID,
        platformSlug = "win",
        name = name,
        steamId = steamId,
        isPhysical = true
    )

    private fun lookupMisses() {
        coEvery { api.getRomBySteamId(400L) } returns Response.error(404, "".toResponseBody())
    }

    private fun serverHasWin() {
        coEvery { api.getPlatforms() } returns Response.success(
            listOf(
                RomMPlatform(id = 3L, slug = "snes", name = "SNES", romCount = 0),
                RomMPlatform(id = WIN_ID, slug = "win", name = "Windows", romCount = 0)
            )
        )
    }

    private fun searchFinds(vararg roms: RomMRom) {
        coEvery { api.getRoms(any()) } returns Response.success(RomMRomPage(items = roms.toList(), total = roms.size))
    }

    @Test
    fun `a lookup hit stores the existing record without creating one`() = runTest {
        coEvery { api.getRomBySteamId(400L) } returns Response.success(physical(id = 70L))

        records.ensure(listOf(game))

        coVerify(exactly = 0) { api.createPhysicalRom(any()) }
        coVerify(exactly = 0) { api.setRomSteamId(any(), any()) }
        assertEquals(listOf(70L to 400L), stored.values.map { it.rommId to it.steamAppId })
        assertEquals(listOf(OWNER), stored.values.map { it.ownerUserId })
    }

    @Test
    fun `a miss creates a physical game on win, stores it, then sets its steam id`() = runTest {
        lookupMisses()
        serverHasWin()
        searchFinds()
        val body = slot<RomMPhysicalRomCreate>()
        coEvery { api.createPhysicalRom(capture(body)) } returns Response.success(physical(id = 71L, steamId = null))
        val steamId = slot<okhttp3.RequestBody>()
        coEvery { api.setRomSteamId(71L, capture(steamId)) } returns Response.success(physical(id = 71L))

        records.ensure(listOf(game))

        assertEquals(RomMPhysicalRomCreate(WIN_ID, "Portal", listOf("steam")), body.captured)
        assertEquals("400", Buffer().also { steamId.captured.writeTo(it) }.readUtf8())
        coVerifyOrder {
            api.createPhysicalRom(any())
            steamGameDao.put(match { it.rommId == 71L })
            api.setRomSteamId(71L, any())
        }
        assertEquals(listOf(71L to 400L), stored.values.map { it.rommId to it.steamAppId })
    }

    @Test
    fun `a steam id that failed to set leaves the created game recorded and is never created twice`() = runTest {
        lookupMisses()
        serverHasWin()
        searchFinds()
        coEvery { api.createPhysicalRom(any()) } returns Response.success(physical(id = 71L, steamId = null))
        coEvery { api.setRomSteamId(71L, any()) } returns Response.error(500, "".toResponseBody())

        records.ensure(listOf(game))
        records.ensure(listOf(game))

        assertEquals(listOf(71L to 400L), stored.values.map { it.rommId to it.steamAppId })
        coVerify(exactly = 1) { api.createPhysicalRom(any()) }
        coVerify(exactly = 1) { api.getRomBySteamId(400L) }
    }

    @Test
    fun `once the library pass drops a record without a steam id the next scan sets it on the same game`() = runTest {
        lookupMisses()
        serverHasWin()
        searchFinds()
        coEvery { api.createPhysicalRom(any()) } returns Response.success(physical(id = 71L, steamId = null))
        coEvery { api.setRomSteamId(71L, any()) } returnsMany listOf(
            Response.error(500, "".toResponseBody()),
            Response.success(physical(id = 71L))
        )
        records.ensure(listOf(game))
        stored.clear()
        searchFinds(physical(id = 71L, steamId = null))

        records.ensure(listOf(game))

        coVerify(exactly = 1) { api.createPhysicalRom(any()) }
        coVerify(exactly = 2) { api.setRomSteamId(71L, any()) }
        assertEquals(listOf(71L to 400L), stored.values.map { it.rommId to it.steamAppId })
    }

    @Test
    fun `a conflict on create claims the physical game already named like it`() = runTest {
        lookupMisses()
        serverHasWin()
        coEvery { api.getRoms(any()) } returnsMany listOf(
            Response.success(RomMRomPage(items = emptyList(), total = 0)),
            Response.success(
                RomMRomPage(
                    items = listOf(physical(id = 80L, steamId = null, name = "Portal 2"), physical(id = 81L, steamId = null)),
                    total = 2
                )
            )
        )
        coEvery { api.createPhysicalRom(any()) } returns Response.error(409, "".toResponseBody())
        coEvery { api.setRomSteamId(81L, any()) } returns Response.success(physical(id = 81L))

        records.ensure(listOf(game))

        coVerify(exactly = 1) { api.setRomSteamId(81L, any()) }
        coVerify(exactly = 0) { api.setRomSteamId(80L, any()) }
        assertEquals(listOf(81L to 400L), stored.values.map { it.rommId to it.steamAppId })
    }

    @Test
    fun `a conflict on create with no physical game by that name records nothing`() = runTest {
        lookupMisses()
        serverHasWin()
        searchFinds()
        coEvery { api.createPhysicalRom(any()) } returns Response.error(409, "".toResponseBody())

        records.ensure(listOf(game))

        coVerify(exactly = 0) { api.setRomSteamId(any(), any()) }
        assertTrue(stored.isEmpty())
    }

    @Test
    fun `a game named like it that carries another steam id is never claimed`() = runTest {
        lookupMisses()
        serverHasWin()
        searchFinds(physical(id = 82L, steamId = 999L))

        records.ensure(listOf(game))

        coVerify(exactly = 0) { api.createPhysicalRom(any()) }
        coVerify(exactly = 0) { api.setRomSteamId(any(), any()) }
        assertTrue(stored.isEmpty())
    }

    @Test
    fun `a server without a win platform creates nothing`() = runTest {
        lookupMisses()
        coEvery { api.getPlatforms() } returns Response.success(
            listOf(RomMPlatform(id = 3L, slug = "snes", name = "SNES", romCount = 0))
        )

        records.ensure(listOf(game))

        coVerify(exactly = 0) { api.createPhysicalRom(any()) }
        assertTrue(stored.isEmpty())
    }

    @Test
    fun `a failed create is left for the next request and records nothing`() = runTest {
        lookupMisses()
        serverHasWin()
        searchFinds()
        coEvery { api.createPhysicalRom(any()) } returns Response.error(500, "".toResponseBody())

        records.ensure(listOf(game))

        coVerify(exactly = 0) { api.setRomSteamId(any(), any()) }
        assertTrue(stored.isEmpty())
    }

    @Test
    fun `a lookup hit on a metadata-only game is recorded`() = runTest {
        coEvery { api.getRomBySteamId(400L) } returns
            Response.success(physical(id = 72L).copy(isPhysical = false, isMetadataOnly = true))

        records.ensure(listOf(game))

        coVerify(exactly = 0) { api.createPhysicalRom(any()) }
        assertEquals(setOf(400L), stored.keys)
    }

    @Test
    fun `a lookup hit on a game with files is never recorded`() = runTest {
        coEvery { api.getRomBySteamId(400L) } returns Response.success(physical(id = 72L).copy(isPhysical = false))

        records.ensure(listOf(game))

        coVerify(exactly = 0) { api.createPhysicalRom(any()) }
        assertTrue(stored.isEmpty())
    }

    @Test
    fun `a game that already has a record asks nothing of the server`() = runTest {
        stored[400L] = RommSteamGameEntity(
            ownerUserId = OWNER,
            rommId = 70L,
            steamAppId = 400L,
            name = "Portal",
            rommPlatformId = WIN_ID
        )

        records.ensure(listOf(game))

        coVerify(exactly = 0) { api.getRomBySteamId(any()) }
    }

    @Test
    fun `a gog row reusing the app id is never sent to the server`() = runTest {
        records.ensure(listOf(game.copy(source = GameSource.GAMENATIVE)))

        coVerify(exactly = 0) { api.getRomBySteamId(any()) }
        assertNull(stored[400L])
    }

    @Test
    fun `nothing is asked of the server while steam is signed out or romm is offline`() = runTest {
        signedIn = false
        records.ensure(listOf(game))
        signedIn = true
        connected = false
        records.ensure(listOf(game))

        coVerify(exactly = 0) { api.getRomBySteamId(any()) }
    }

    @Test
    fun `nothing is asked of the server without a signed-in romm account`() = runTest {
        rommOwner = null

        records.ensure(listOf(game))

        coVerify(exactly = 0) { api.getRomBySteamId(any()) }
        assertTrue(stored.isEmpty())
    }

    @Test
    fun `nothing is asked of a server without physical games`() = runTest {
        serverVersion = "5.2.0"

        records.ensure(listOf(game))

        coVerify(exactly = 0) { api.getRomBySteamId(any()) }
        coVerify(exactly = 0) { api.createPhysicalRom(any()) }
        coVerify(exactly = 0) { api.setRomSteamId(any(), any()) }
        assertTrue(stored.isEmpty())
    }

    private companion object {
        const val WIN_ID = 12L
        const val OWNER = 5L
    }
}
