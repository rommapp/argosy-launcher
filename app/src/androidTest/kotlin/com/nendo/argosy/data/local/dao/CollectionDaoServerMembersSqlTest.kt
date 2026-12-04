package com.nendo.argosy.data.local.dao

import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.nendo.argosy.data.local.ALauncherDatabase
import com.nendo.argosy.data.local.entity.CollectionEntity
import com.nendo.argosy.data.local.entity.CollectionGameEntity
import com.nendo.argosy.data.local.entity.GameEntity
import com.nendo.argosy.data.local.entity.PlatformEntity
import com.nendo.argosy.data.model.GameSource
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class CollectionDaoServerMembersSqlTest {

    private lateinit var db: ALauncherDatabase
    private lateinit var dao: CollectionDao

    private val serverGameA = 1L
    private val serverGameB = 2L
    private val localGame = 3L
    private val androidApp = 4L
    private var collectionId = 0L

    @Before
    fun setup() = runBlocking {
        db = Room.inMemoryDatabaseBuilder(
            InstrumentationRegistry.getInstrumentation().targetContext,
            ALauncherDatabase::class.java
        ).allowMainThreadQueries().build()
        dao = db.collectionDao()
        db.platformDao().insert(
            PlatformEntity(id = 1L, slug = "snes", name = "SNES", shortName = "SNES", romExtensions = "sfc")
        )
        insertGame(serverGameA, rommId = 101L, source = GameSource.ROMM_SYNCED)
        insertGame(serverGameB, rommId = 102L, source = GameSource.ROMM_SYNCED)
        insertGame(localGame, rommId = null, source = GameSource.LOCAL_ONLY)
        insertGame(androidApp, rommId = null, source = GameSource.ANDROID_APP)
        collectionId = dao.insertCollection(CollectionEntity(name = "Mine", rommId = 900L))
        listOf(serverGameA, serverGameB, localGame, androidApp).forEach {
            dao.addGameToCollection(CollectionGameEntity(collectionId = collectionId, gameId = it))
        }
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun local_members_survive_two_consecutive_server_syncs() = runBlocking {
        dao.setServerMembers(collectionId, setOf(serverGameA, serverGameB))
        dao.setServerMembers(collectionId, setOf(serverGameA, serverGameB))

        assertEquals(
            setOf(serverGameA, serverGameB, localGame, androidApp),
            dao.getGameIdsInCollection(collectionId).toSet()
        )
    }

    @Test
    fun a_server_member_the_server_dropped_is_removed() = runBlocking {
        dao.setServerMembers(collectionId, setOf(serverGameA))

        assertEquals(
            setOf(serverGameA, localGame, androidApp),
            dao.getGameIdsInCollection(collectionId).toSet()
        )
    }

    @Test
    fun an_empty_server_list_keeps_only_local_members() = runBlocking {
        dao.setServerMembers(collectionId, emptySet())

        assertEquals(setOf(localGame, androidApp), dao.getGameIdsInCollection(collectionId).toSet())
    }

    @Test
    fun a_new_server_member_is_added_beside_local_members() = runBlocking {
        dao.removeGameFromCollection(collectionId, serverGameB)

        dao.setServerMembers(collectionId, setOf(serverGameA, serverGameB))

        assertEquals(
            setOf(serverGameA, serverGameB, localGame, androidApp),
            dao.getGameIdsInCollection(collectionId).toSet()
        )
    }

    @Test
    fun a_removed_local_member_stays_removed_after_a_sync() = runBlocking {
        dao.removeGameFromCollection(collectionId, localGame)

        dao.setServerMembers(collectionId, setOf(serverGameA, serverGameB))

        assertEquals(
            setOf(serverGameA, serverGameB, androidApp),
            dao.getGameIdsInCollection(collectionId).toSet()
        )
    }

    private suspend fun insertGame(id: Long, rommId: Long?, source: GameSource) {
        db.gameDao().insert(
            GameEntity(
                id = id,
                platformId = 1L,
                platformSlug = "snes",
                title = "Game $id",
                sortTitle = "game $id",
                localPath = null,
                rommId = rommId,
                igdbId = null,
                source = source
            )
        )
    }
}
