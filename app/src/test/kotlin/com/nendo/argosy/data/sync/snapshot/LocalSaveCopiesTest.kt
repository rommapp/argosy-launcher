package com.nendo.argosy.data.sync.snapshot

import com.nendo.argosy.data.local.dao.GameDao
import com.nendo.argosy.data.local.entity.GameEntity
import com.nendo.argosy.data.local.entity.SaveCacheEntity
import com.nendo.argosy.data.repository.ActiveSaveRepository
import com.nendo.argosy.data.repository.LinkSaveDoubts
import com.nendo.argosy.data.repository.SaveCacheManager
import com.nendo.argosy.data.sync.SaveBytes
import com.nendo.argosy.data.sync.SaveVersionKeys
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

    private fun all(vararg rows: SaveCacheEntity, inPlay: String? = null, server: ServerSaveKeys? = this.server): List<CachedSave> = runBlocking {
        coEvery { cache.getCachesForGameOnce(GAME, OWNER) } returns rows.toList()
        coEvery { active.getActiveChannel(any()) } returns inPlay
        copies.allOf(SaveVersionKeys.mainOf(GAME), server)
    }

    @Test
    fun `the whole history is listed under its channels, sent or not`() {
        val saves = all(
            row(1, "on-server").copy(channelName = "autosave"),
            row(2, "mine", isActive = true).copy(channelName = null),
            row(3, "run").copy(channelName = "Speedrun")
        )

        assertEquals(listOf(3L to "Speedrun", 2L to "default", 1L to "default"), saves.map { it.cacheId to it.channelLabel })
        assertEquals(listOf(false, false, true), saves.map { it.isOnServer })
        assertEquals(2L, saves.single { it.isActive }.cacheId)
    }

    @Test
    fun `a copy kept from a replaced save counts to the channel in play, unless its save is listed already`() {
        val saves = all(
            row(1, "lost", isRollback = true), row(2, "run", isRollback = true), row(3, "run").copy(channelName = "Speedrun"),
            inPlay = "Speedrun"
        )

        assertEquals(listOf(3L to "Speedrun", 1L to "Speedrun"), saves.map { it.cacheId to it.channelLabel })
    }

    @Test
    fun `without the server a save counts as sent when it has an id there or was sent once`() {
        val saves = all(row(1, "a"), row(2, "b", serverId = 9), row(3, "c").copy(lastSyncedAt = Instant.now()), server = null)

        assertEquals(mapOf(3L to true, 2L to true, 1L to false), saves.associate { it.cacheId to it.isOnServer })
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
