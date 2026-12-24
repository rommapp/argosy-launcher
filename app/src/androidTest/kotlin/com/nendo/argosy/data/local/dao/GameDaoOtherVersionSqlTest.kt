package com.nendo.argosy.data.local.dao

import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.nendo.argosy.data.local.ALauncherDatabase
import com.nendo.argosy.data.local.DatabaseCallbacks
import com.nendo.argosy.data.local.entity.GameEntity
import com.nendo.argosy.data.local.entity.GameFileEntity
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
class GameDaoOtherVersionSqlTest {

    private lateinit var db: ALauncherDatabase
    private lateinit var gameDao: GameDao
    private lateinit var gameFileDao: GameFileDao
    private lateinit var changeDao: GameChangeDao

    private fun game(id: Long) = GameEntity(
        id = id,
        platformId = PLATFORM,
        platformSlug = "snes",
        title = "Game $id",
        sortTitle = "game $id",
        localPath = null,
        rommId = id,
        rommFileName = "Game $id (USA).sfc",
        igdbId = null,
        source = GameSource.ROMM_REMOTE
    )

    private fun file(gameId: Long, name: String, category: String = "game", localPath: String? = "/roms/$name") = GameFileEntity(
        gameId = gameId, rommFileId = null, fileName = name, filePath = "p", category = category, fileSize = 1L,
        localPath = localPath, isLaunchTarget = true
    )

    @Before
    fun setup() = runBlocking {
        db = Room.inMemoryDatabaseBuilder(
            InstrumentationRegistry.getInstrumentation().targetContext,
            ALauncherDatabase::class.java
        ).addCallback(DatabaseCallbacks).allowMainThreadQueries().build()
        gameDao = db.gameDao()
        gameFileDao = db.gameFileDao()
        changeDao = db.gameChangeDao()
        db.platformDao().insert(
            PlatformEntity(
                id = PLATFORM, slug = "snes", name = "SNES", shortName = "SNES", romExtensions = "sfc", isVisible = true, syncEnabled = true
            )
        )
        listOf(PLAYED_FROM_JAPAN, NOT_DOWNLOADED, ONLY_A_MANUAL, MAIN_ROW, ONE_FILE).forEach { gameDao.insert(game(it)) }
        gameFileDao.insert(file(PLAYED_FROM_JAPAN, "Game 10 (Japan).sfc"))
        gameFileDao.insert(file(PLAYED_FROM_JAPAN, "Game 10 (USA).sfc", localPath = null))
        gameFileDao.insert(file(ONE_FILE, "Game 14 (Japan).sfc"))
        gameFileDao.insert(file(NOT_DOWNLOADED, "Game 11 (Japan).sfc", localPath = null))
        gameFileDao.insert(file(ONLY_A_MANUAL, "Game 12.pdf", category = "manual"))
        gameFileDao.insert(file(MAIN_ROW, "Game 13 (USA).sfc"))
        Unit
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun only_a_downloaded_version_that_is_not_the_main_file_makes_a_game_playable() = runBlocking {
        assertEquals(listOf(PLAYED_FROM_JAPAN), gameDao.observeOtherVersionGameIds().first())
        assertEquals(listOf(PLAYED_FROM_JAPAN), gameDao.observePlayableList(null).first().map { it.id })
        assertTrue(gameDao.observePlayableList(null).first().single().hasOtherVersion)
        assertEquals(PLAYED_FROM_JAPAN, gameDao.getPlatformLeadOrdered(PLATFORM, null, 1).single().id)
    }

    @Test
    fun marking_a_game_changed_brings_its_files_into_the_changed_rows() = runBlocking {
        val before = changeDao.maxChangeSeq()
        val file = gameFileDao.getFilesForGame(PLAYED_FROM_JAPAN).single { it.localPath != null }
        gameFileDao.clearLocalPath(file.id)
        gameDao.markChanged(PLAYED_FROM_JAPAN)

        val changes = changeDao.playableListChanges(before, null)

        assertEquals(listOf(PLAYED_FROM_JAPAN), changes.rows.map { it.item.id })
        assertTrue(changes.rows.none { it.inScope || it.item.hasOtherVersion })
    }

    private companion object {
        const val PLATFORM = 1L
        const val PLAYED_FROM_JAPAN = 10L
        const val NOT_DOWNLOADED = 11L
        const val ONLY_A_MANUAL = 12L
        const val MAIN_ROW = 13L
        const val ONE_FILE = 14L
    }
}
