package com.nendo.argosy.data.remote.romm

import com.nendo.argosy.data.local.dao.RommSteamGameDao
import com.nendo.argosy.data.local.entity.RommSteamGameEntity
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.slot
import kotlinx.coroutines.test.runTest
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import retrofit2.Response

class RomMSteamLibrarySyncTest {

    private val api = mockk<RomMApi>()
    private var serverVersion = "5.3.0"
    private val apiClient = mockk<RomMApiClient>().also { client ->
        every { client.getCapabilities() } answers { RomMCapabilities.from(serverVersion) }
        every { client.buildSteamRecordsQueryParams(any(), any()) } answers { callOriginal() }
        every {
            client.buildRomsQueryParams(any(), any(), any(), any(), any(), any(), any(), any())
        } answers { callOriginal() }
    }
    private val stored = linkedMapOf<Long, RommSteamGameEntity>()
    private val steamGameDao = mockk<RommSteamGameDao>().also { dao ->
        coEvery { dao.getAll(OWNER) } answers { stored.values.toList() }
        coEvery { dao.put(any()) } answers {
            val game = firstArg<RommSteamGameEntity>()
            stored.values.removeAll { it.steamAppId == game.steamAppId }
            stored[game.rommId] = game
        }
        coEvery { dao.deleteByRommIds(OWNER, any()) } answers {
            secondArg<Collection<Long>>().forEach { stored.remove(it) }
        }
        coEvery { dao.deleteByOwner(OWNER) } answers { stored.clear() }
    }
    private val sync = RomMSteamLibrarySync(apiClient, steamGameDao)

    private fun rom(id: Long, steamId: Long?, physical: Boolean = true) = RomMRom(
        id = id,
        platformId = 9L,
        platformSlug = "win",
        name = "Game $id",
        steamId = steamId,
        isPhysical = physical
    )

    private fun record(rommId: Long, appId: Long, name: String = "Old", changeNumber: Long? = null) =
        RommSteamGameEntity(
            ownerUserId = OWNER,
            rommId = rommId,
            steamAppId = appId,
            name = name,
            rommPlatformId = 9L,
            lastBackupChangeNumber = changeNumber
        )

    private fun serves(vararg roms: RomMRom) {
        coEvery { api.getRoms(any()) } returns Response.success(RomMRomPage(items = roms.toList(), total = roms.size))
    }

    @Test
    fun `the pass asks for every game matched to steam`() = runTest {
        val params = slot<Map<String, String>>()
        coEvery { api.getRoms(capture(params)) } returns Response.success(RomMRomPage(items = emptyList(), total = 0))

        sync.pull(api, OWNER)

        assertNull(params.captured["physical"])
        assertEquals("steam", params.captured["metadata_providers"])
        assertNull(params.captured["platform_ids"])
    }

    @Test
    fun `listed records are stored for the owner and ones the server dropped are removed`() = runTest {
        stored[3L] = record(rommId = 3L, appId = 400L)
        serves(rom(id = 1L, steamId = 620L), rom(id = 2L, steamId = 730L))

        val listed = sync.pull(api, OWNER)

        assertEquals(listOf(1L, 2L), listed?.map { it.id })
        assertEquals(setOf(1L, 2L), stored.keys)
        assertEquals(620L, stored.getValue(1L).steamAppId)
        assertEquals(9L, stored.getValue(1L).rommPlatformId)
        assertTrue(stored.values.all { it.ownerUserId == OWNER })
    }

    @Test
    fun `a record keeps its last backup change number across passes`() = runTest {
        stored[1L] = record(rommId = 1L, appId = 620L, name = "Game 1", changeNumber = 77L)
        serves(rom(id = 1L, steamId = 620L))

        sync.pull(api, OWNER)

        assertEquals(77L, stored.getValue(1L).lastBackupChangeNumber)
    }

    @Test
    fun `a record whose steam app id changed starts without a change number`() = runTest {
        stored[1L] = record(rommId = 1L, appId = 620L, name = "Game 1", changeNumber = 77L)
        serves(rom(id = 1L, steamId = 730L))

        sync.pull(api, OWNER)

        assertNull(stored.getValue(1L).lastBackupChangeNumber)
    }

    @Test
    fun `physical games without a steam id and non-physical games never become records`() = runTest {
        serves(rom(id = 1L, steamId = null), rom(id = 2L, steamId = 620L, physical = false))

        val listed = sync.pull(api, OWNER)

        assertEquals(listOf(1L), listed?.map { it.id })
        assertEquals(emptySet<Long>(), stored.keys)
    }

    @Test
    fun `a metadata-only game keeps its record and its backup change number`() = runTest {
        stored[2L] = record(rommId = 2L, appId = 620L, name = "Game 2", changeNumber = 77L)
        serves(rom(id = 2L, steamId = 620L, physical = false).copy(isMetadataOnly = true))

        sync.pull(api, OWNER)

        assertEquals(77L, stored.getValue(2L).lastBackupChangeNumber)
    }

    @Test
    fun `a physical game keeps the record when a metadata-only one has the same steam id`() = runTest {
        stored[2L] = record(rommId = 2L, appId = 620L, name = "Game 2", changeNumber = 77L)
        serves(
            rom(id = 1L, steamId = 620L, physical = false).copy(isMetadataOnly = true),
            rom(id = 2L, steamId = 620L)
        )

        sync.pull(api, OWNER)

        assertEquals(setOf(2L), stored.keys)
        assertEquals(77L, stored.getValue(2L).lastBackupChangeNumber)
    }

    @Test
    fun `a failed listing withholds every change`() = runTest {
        stored[3L] = record(rommId = 3L, appId = 400L)
        coEvery { api.getRoms(any()) } returns Response.error(500, "".toResponseBody())

        val listed = sync.pull(api, OWNER)

        assertNull(listed)
        assertEquals(setOf(3L), stored.keys)
        coVerify(exactly = 0) { steamGameDao.deleteByRommIds(any(), any()) }
        coVerify(exactly = 0) { steamGameDao.deleteByOwner(any()) }
        coVerify(exactly = 0) { steamGameDao.put(any()) }
    }

    @Test
    fun `a server without physical games is never listed and keeps every record`() = runTest {
        serverVersion = "5.2.0"
        stored[3L] = record(rommId = 3L, appId = 400L)

        assertNull(sync.pull(api, OWNER))

        coVerify(exactly = 0) { api.getRoms(any()) }
        coVerify(exactly = 0) { steamGameDao.deleteByOwner(any()) }
        assertEquals(setOf(3L), stored.keys)
    }

    @Test
    fun `a failure on a later page withholds every change`() = runTest {
        stored[3L] = record(rommId = 3L, appId = 400L)
        val firstPage = (1L..100L).map { rom(id = it, steamId = 1000L + it) }
        coEvery { api.getRoms(any()) } returnsMany listOf(
            Response.success(RomMRomPage(items = firstPage, total = 150)),
            Response.error(502, "".toResponseBody())
        )

        assertNull(sync.pull(api, OWNER))
        assertEquals(setOf(3L), stored.keys)
    }

    private companion object {
        const val OWNER = 5L
    }
}
