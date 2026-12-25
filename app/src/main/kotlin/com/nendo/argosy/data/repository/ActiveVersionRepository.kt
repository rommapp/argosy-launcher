package com.nendo.argosy.data.repository

import com.nendo.argosy.data.emulator.VariantResolver
import com.nendo.argosy.data.local.dao.GameDao
import com.nendo.argosy.data.local.entity.GameEntity
import com.nendo.argosy.data.sync.SaveVersion
import com.nendo.argosy.data.sync.SaveVersionKeys
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * The version of a game that Play starts, as the key of its saves.
 */
@Singleton
class ActiveVersionRepository @Inject constructor(
    private val gameDao: GameDao,
    private val variantResolver: VariantResolver,
    private val saveVersionKeys: SaveVersionKeys
) {
    suspend fun of(gameId: Long): SaveVersion = ofKnownGame(gameId) ?: SaveVersionKeys.mainOf(gameId)

    /**
     * The same answer as [of], or null when the library has no such game.
     */
    suspend fun ofKnownGame(gameId: Long): SaveVersion? = withContext(Dispatchers.IO) {
        gameDao.getById(gameId)?.let { of(it) }
    }

    fun observe(gameId: Long): Flow<SaveVersion> =
        gameDao.observeById(gameId).filterNotNull().map { of(it) }.distinctUntilChanged().flowOn(Dispatchers.IO)

    /**
     * Makes the `game_files` row [variantFileId] the version Play starts, null being the main file.
     */
    suspend fun makeActive(gameId: Long, variantFileId: Long?) = withContext(Dispatchers.IO) {
        gameDao.updateLastPlayedFileId(gameId, variantFileId)
    }

    private suspend fun of(game: GameEntity): SaveVersion =
        saveVersionKeys.versionOfSession(game.id, variantResolver.resolveVariant(game)?.id)
}
