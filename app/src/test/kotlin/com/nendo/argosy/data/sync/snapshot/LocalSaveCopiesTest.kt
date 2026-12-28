package com.nendo.argosy.data.sync.snapshot

import com.nendo.argosy.data.local.dao.GameDao
import com.nendo.argosy.data.local.entity.GameEntity
import com.nendo.argosy.data.local.entity.SaveCacheEntity
import com.nendo.argosy.data.repository.ActiveSaveRepository
import com.nendo.argosy.data.repository.LinkSaveDoubts
import com.nendo.argosy.data.repository.SaveCacheManager
import com.nendo.argosy.data.sync.SaveBytes
import com.nendo.argosy.data.sync.fixtures.getCachesForGameOnce
import com.nendo.argosy.data.sync.fixtures.missingFrom
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.time.Instant

class LocalSaveCopiesTest {

    @get:Rule
    val temp = TemporaryFolder()

    private val cache = mockk<SaveCacheManager>()
    private val active = mockk<ActiveSaveRepository>()
    private val gameDao = mockk<GameDao>()
    private val engine = mockk<SnapshotSyncEngine>()
    private val stamper = mockk<SnapshotEmulatorStamper>()
    private val linkDoubts = mockk<LinkSaveDoubts> { coEvery { partners() } returns mapOf("trade" to "Ana") }
    private val copies = LocalSaveCopies({ cache }, active, gameDao, engine, stamper, linkDoubts)
    private val server = ServerSaveKeys(ids = listOf(70L), hashes = listOf("on-server"))

    @Before
    fun setUp() {
        coEvery { active.activeOwnerId() } returns OWNER
        every { cache.getCacheFile(any()) } answers { File(temp.root, firstArg<SaveCacheEntity>().cachePath) }
    }

    private fun row(id: Long, hash: String?, serverId: Long? = null, isActive: Boolean = false, isRollback: Boolean = false): SaveCacheEntity {
        File(temp.root, "$id.srm").writeBytes(byteArrayOf(1))
        return SaveCacheEntity(
            id = id, gameId = GAME, emulatorId = "builtin", cachedAt = Instant.ofEpochSecond(id), saveSize = 1L, cachePath = "$id.srm",
            contentHash = hash, rommSaveId = serverId, isActive = isActive, isRollback = isRollback
        )
    }

    private fun listed(vararg rows: SaveCacheEntity): List<Long> = runBlocking {
        coEvery { cache.getCachesForGameOnce(GAME, OWNER) } returns rows.toList()
        copies.missingFrom(server, GAME).map { it.cacheId }
    }

    @Test
    fun `a save a friend may not have names them`() = runBlocking {
        coEvery { cache.getCachesForGameOnce(GAME, OWNER) } returns listOf(row(2, "own"), row(3, "trade", isRollback = true), row(4, null))
        assertEquals(mapOf(4L to null, 3L to "Ana", 2L to null), copies.missingFrom(server, GAME).associate { it.cacheId to it.uncertainWith })
    }

    @Test
    fun `a replaced save the server never had is listed, newest first`() {
        assertEquals(listOf(5L, 2L), listed(row(2, "older", isRollback = true), row(5, "replaced", isRollback = true)))
    }

    @Test
    fun `saves the server has, by content or by id, are left out`() {
        assertEquals(listOf(3L), listed(row(1, "on-server"), row(2, "repacked", serverId = 70), row(3, "pruned-there", serverId = 71)))
    }

    @Test
    fun `the save in play and its twins are left out, and equal copies are listed once`() {
        assertEquals(
            listOf(4L),
            listed(row(1, "in-play", isActive = true), row(2, "in-play"), row(3, "same"), row(4, "same"))
        )
    }

    @Test
    fun `rows without a hash are not taken for one another, and one whose file is gone is left out`() {
        val gone = row(3, "gone").also { File(temp.root, it.cachePath).delete() }

        assertEquals(listOf(2L, 1L), listed(row(1, null), row(2, null), gone, row(4, null, isActive = true)))
    }

    @Test
    fun `a sent copy names its own bytes and emulator`() = runBlocking {
        val row = row(5, "replaced").copy(emulatorId = "retroarch")
        val game = mockk<GameEntity>()
        coEvery { cache.getCacheById(5L) } returns row
        coEvery { gameDao.getById(GAME) } returns game
        val unit = SnapshotUnit(SaveBytes.Stored(File(temp.root, "5.srm")), "5.srm", "replaced", "replaced", "SINGLE", "native")
        coEvery { engine.unitFromHistory(row) } returns unit
        coEvery { stamper.stampFor(game, "retroarch") } returns SnapshotEmulatorStamp("retroarch", null, null, null)
        val manifest = JSONObject()

        val result = copies.withUnit(5L, manifest) {
            assertEquals(unit, it)
            SnapshotActionResult.Done
        }

        assertEquals(SnapshotActionResult.Done, result)
        assertEquals("replaced", manifest.getJSONObject("save").getString("hash"))
        assertEquals("native", manifest.getJSONObject("save").getString("format"))
        assertEquals("retroarch", manifest.getString("emulator"))
    }

    @Test
    fun `a copy that is gone sends nothing`() = runBlocking {
        coEvery { cache.getCacheById(5L) } returns null

        assertNull(copies.withUnit(5L, JSONObject()) { error("must not push") })
    }

    private companion object {
        const val GAME = 3L
        const val OWNER = 1L
    }
}
