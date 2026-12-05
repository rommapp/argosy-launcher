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
import org.junit.Test
import retrofit2.Response

class RomMSteamLibrarySyncTest {

    private val api = mockk<RomMApi>()
    private val apiClient = mockk<RomMApiClient>().also { client ->
        every { client.buildSteamRecordsQueryParams(any(), any()) } answers { callOriginal() }
        every {
            client.buildRomsQueryParams(any(), any(), any(), any(), any(), any(), any(), any())
        } answers { callOriginal() }
    }
    private val stored = linkedMapOf<Long, RommSteamGameEntity>()
    private val steamGameDao = mockk<RommSteamGameDao>().also { dao ->
        coEvery { dao.getAll() } answers { stored.values.toList() }
        coEvery { dao.put(any()) } answers {
            val game = firstArg<RommSteamGameEntity>()
            stored.values.removeAll { it.steamAppId == game.steamAppId }
            stored[game.rommId] = game
        }
        coEvery { dao.deleteByRommIds(any()) } answers { firstArg<Collection<Long>>().forEach { stored.remove(it) } }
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

    private fun serves(vararg roms: RomMRom) {
        coEvery { api.getRoms(any()) } returns Response.success(RomMRomPage(items = roms.toList(), total = roms.size))
    }

    @Test
    fun `the pass asks only for physical games matched to steam`() = runTest {
        val params = slot<Map<String, String>>()
        coEvery { api.getRoms(capture(params)) } returns Response.success(RomMRomPage(items = emptyList(), total = 0))

        sync.pull(api)

        assertEquals("true", params.captured["physical"])
        assertEquals("steam", params.captured["metadata_providers"])
        assertNull(params.captured["platform_ids"])
    }

    @Test
    fun `listed records are stored and ones the server dropped are removed`() = runTest {
        stored[3L] = RommSteamGameEntity(rommId = 3L, steamAppId = 400L, name = "Old", rommPlatformId = 9L)
        serves(rom(id = 1L, steamId = 620L), rom(id = 2L, steamId = 730L))

        val listed = sync.pull(api)

        assertEquals(setOf(1L, 2L), listed)
        assertEquals(setOf(1L, 2L), stored.keys)
        assertEquals(620L, stored.getValue(1L).steamAppId)
        assertEquals(9L, stored.getValue(1L).rommPlatformId)
    }

    @Test
    fun `a record keeps its last backup change number across passes`() = runTest {
        stored[1L] = RommSteamGameEntity(1L, 620L, "Game 1", 9L, lastBackupChangeNumber = 77L)
        serves(rom(id = 1L, steamId = 620L))

        sync.pull(api)

        assertEquals(77L, stored.getValue(1L).lastBackupChangeNumber)
    }

    @Test
    fun `a record whose steam app id changed starts without a change number`() = runTest {
        stored[1L] = RommSteamGameEntity(1L, 620L, "Game 1", 9L, lastBackupChangeNumber = 77L)
        serves(rom(id = 1L, steamId = 730L))

        sync.pull(api)

        assertNull(stored.getValue(1L).lastBackupChangeNumber)
    }

    @Test
    fun `physical games without a steam id and non-physical games never become records`() = runTest {
        serves(rom(id = 1L, steamId = null), rom(id = 2L, steamId = 620L, physical = false))

        val listed = sync.pull(api)

        assertEquals(setOf(1L), listed)
        assertEquals(emptySet<Long>(), stored.keys)
    }

    @Test
    fun `a failed listing withholds every change`() = runTest {
        stored[3L] = RommSteamGameEntity(rommId = 3L, steamAppId = 400L, name = "Old", rommPlatformId = 9L)
        coEvery { api.getRoms(any()) } returns Response.error(500, "".toResponseBody())

        val listed = sync.pull(api)

        assertNull(listed)
        assertEquals(setOf(3L), stored.keys)
        coVerify(exactly = 0) { steamGameDao.deleteByRommIds(any()) }
        coVerify(exactly = 0) { steamGameDao.put(any()) }
    }

    @Test
    fun `a failure on a later page withholds every change`() = runTest {
        stored[3L] = RommSteamGameEntity(rommId = 3L, steamAppId = 400L, name = "Old", rommPlatformId = 9L)
        val firstPage = (1L..100L).map { rom(id = it, steamId = 1000L + it) }
        coEvery { api.getRoms(any()) } returnsMany listOf(
            Response.success(RomMRomPage(items = firstPage, total = 150)),
            Response.error(502, "".toResponseBody())
        )

        assertNull(sync.pull(api))
        assertEquals(setOf(3L), stored.keys)
    }
}
