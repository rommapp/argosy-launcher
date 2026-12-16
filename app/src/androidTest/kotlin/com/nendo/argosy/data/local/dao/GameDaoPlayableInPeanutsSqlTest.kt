package com.nendo.argosy.data.local.dao

import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.nendo.argosy.data.local.ALauncherDatabase
import com.nendo.argosy.data.local.DatabaseCallbacks
import com.nendo.argosy.data.local.entity.GameEntity
import com.nendo.argosy.data.local.entity.PlatformEntity
import com.nendo.argosy.data.model.GameSource
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class GameDaoPlayableInPeanutsSqlTest {

    private lateinit var db: ALauncherDatabase
    private lateinit var gameDao: GameDao
    private lateinit var changeDao: GameChangeDao

    private val switchPlatform = 1L
    private val built = 10L
    private val remote = 11L

    private fun game(id: Long, playableInPeanuts: Boolean) = GameEntity(
        id = id,
        platformId = switchPlatform,
        platformSlug = "switch",
        title = "Game $id",
        sortTitle = "game $id",
        localPath = null,
        rommId = id,
        igdbId = null,
        source = GameSource.ROMM_REMOTE,
        playableInPeanuts = playableInPeanuts
    )

    @Before
    fun setup() = runBlocking {
        db = Room.inMemoryDatabaseBuilder(
            InstrumentationRegistry.getInstrumentation().targetContext,
            ALauncherDatabase::class.java
        ).addCallback(DatabaseCallbacks).allowMainThreadQueries().build()
        gameDao = db.gameDao()
        changeDao = db.gameChangeDao()
        db.platformDao().insert(
            PlatformEntity(
                id = switchPlatform,
                slug = "switch",
                name = "Switch",
                shortName = "Switch",
                romExtensions = "nsp",
                isVisible = true,
                syncEnabled = true
            )
        )
        gameDao.insert(game(built, playableInPeanuts = true))
        gameDao.insert(game(remote, playableInPeanuts = false))
        Unit
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun playable_lists_admit_a_flagged_remote_row() = runBlocking {
        assertEquals(listOf(built), gameDao.observePlayableList(null).first().map { it.id })
        assertEquals(listOf(built), gameDao.observePlayableByPlatformList(switchPlatform, null).first().map { it.id })
        assertTrue(gameDao.observePlayableList(null).first().single().playableInPeanuts)
    }

    @Test
    fun playable_change_scope_and_tally_admit_a_flagged_remote_row() = runBlocking {
        val changes = changeDao.playableListChanges(0, null)

        assertEquals(setOf(built), changes.rows.filter { it.inScope }.map { it.item.id }.toSet())
        assertEquals(1, changes.tally.rowCount)
        assertEquals(1, changeDao.platformPlayableListChanges(0, switchPlatform, null).tally.rowCount)
    }

    @Test
    fun clearing_the_flag_restamps_the_row_and_drops_it_from_playable() = runBlocking {
        val before = changeDao.maxChangeSeq()

        gameDao.setPlayableInPeanuts(listOf(built), false)

        val changes = changeDao.playableListChanges(before, null)
        assertEquals(listOf(built), changes.rows.map { it.item.id })
        assertTrue(changes.rows.none { it.inScope })
        assertEquals(emptyList<Long>(), gameDao.getPlayableInPeanutsIds())
    }

    @Test
    fun save_sweeps_take_downloaded_and_flagged_rows_that_have_a_server_id() = runBlocking {
        gameDao.insert(game(12L, playableInPeanuts = false).copy(localPath = "/roms/12.nsp"))
        gameDao.insert(game(13L, playableInPeanuts = true).copy(rommId = null))

        assertEquals(setOf(built, 12L), gameDao.getDownloadedRommGameIds().toSet())
    }

    @Test
    fun a_flagged_row_leads_the_ownership_order() = runBlocking {
        gameDao.setPlayableInPeanuts(listOf(built), false)
        gameDao.setPlayableInPeanuts(listOf(remote), true)

        assertEquals(remote, gameDao.getPlatformLeadOrdered(switchPlatform, null, 1).single().id)
        assertEquals(remote, gameDao.getByPlatformTitleOrdered(switchPlatform, null, 1, 0).single().id)
    }
}
