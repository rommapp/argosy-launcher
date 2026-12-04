package com.nendo.argosy.data.remote.romm

import com.nendo.argosy.data.local.dao.CollectionDao
import com.nendo.argosy.data.local.dao.CollectionMembershipDao
import com.nendo.argosy.data.local.dao.GameDao
import com.nendo.argosy.data.local.dao.RommIdMapping
import com.nendo.argosy.data.local.entity.CollectionEntity
import com.nendo.argosy.data.local.entity.GameEntity
import com.nendo.argosy.data.repository.GameUserOverlayWriter
import com.nendo.argosy.data.sync.SyncCoordinator
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.Before
import org.junit.Test
import retrofit2.Response

class RomMCollectionSyncLocalMembersTest {

    private val collectionId = 7L
    private val remoteCollectionId = 900L
    private val serverGame = 1L
    private val serverRommId = 101L
    private val localGame = 3L

    private lateinit var api: RomMApi
    private lateinit var gameDao: GameDao
    private lateinit var collectionDao: CollectionDao
    private lateinit var service: RomMCollectionSyncService

    @Before
    fun setup() {
        api = mockk(relaxed = true)
        gameDao = mockk(relaxed = true)
        collectionDao = mockk(relaxed = true)
        val connectionManager = mockk<RomMConnectionManager>(relaxed = true)
        every { connectionManager.getApi() } returns api
        every { connectionManager.isConnected() } returns true

        coEvery { collectionDao.getAllCollections() } returns listOf(
            CollectionEntity(id = collectionId, rommId = remoteCollectionId, name = "Mine")
        )
        coEvery { collectionDao.getCollectionById(collectionId) } returns
            CollectionEntity(id = collectionId, rommId = remoteCollectionId, name = "Mine")
        coEvery { collectionDao.getGameIdsInCollection(collectionId) } returns listOf(serverGame, localGame)
        coEvery { api.getCollections(isFavorite = false) } returns Response.success(
            listOf(RomMCollection(id = remoteCollectionId, name = "Mine", romIds = listOf(serverRommId)))
        )
        coEvery { gameDao.getRommIdMappings() } returns listOf(RommIdMapping(id = serverGame, rommId = serverRommId))
        coEvery { gameDao.getById(serverGame) } returns game(serverRommId)
        coEvery { gameDao.getById(localGame) } returns game(null)

        service = RomMCollectionSyncService(
            connectionManager = connectionManager,
            userPreferencesRepository = mockk(relaxed = true),
            gameDao = gameDao,
            collectionDao = collectionDao,
            collectionMembershipDao = mockk<CollectionMembershipDao>(relaxed = true),
            overlayWriter = mockk<GameUserOverlayWriter>(relaxed = true),
            syncCoordinator = mockk<dagger.Lazy<SyncCoordinator>>(relaxed = true),
            database = inlineTransactionDatabase()
        )
    }

    @Test
    fun two_consecutive_syncs_apply_server_members_without_replacing_the_whole_set() = runTest {
        service.syncCollections()
        service.syncCollections()

        coVerify(exactly = 2) { collectionDao.setServerMembers(collectionId, setOf(serverGame)) }
        coVerify(exactly = 0) { collectionDao.setCollectionGames(any(), any()) }
    }

    @Test
    fun removing_a_local_member_stays_local() = runTest {
        service.removeGameFromCollectionWithSync(localGame, collectionId)

        coVerify { collectionDao.removeGameFromCollection(collectionId, localGame) }
        coVerify(exactly = 0) { api.updateCollection(any(), any()) }
    }

    @Test
    fun adding_a_local_member_stays_local() = runTest {
        service.addGameToCollectionWithSync(localGame, collectionId)

        coVerify(exactly = 0) { api.updateCollection(any(), any()) }
    }

    @Test
    fun removing_a_server_member_pushes_the_server_list() = runTest {
        service.removeGameFromCollectionWithSync(serverGame, collectionId)

        coVerify(exactly = 1) { api.updateCollection(remoteCollectionId, any()) }
    }

    private fun game(rommId: Long?): GameEntity = mockk(relaxed = true) {
        every { this@mockk.rommId } returns rommId
    }
}
